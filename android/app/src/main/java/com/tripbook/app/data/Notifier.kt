package com.tripbook.app.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tripbook.app.MainActivity
import com.tripbook.app.data.db.ItemEntity
import com.tripbook.app.i18n.Lang
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 常驻「当前行程」通知（各厂商灵动岛/实况通知统一适配层）+「锁屏常驻紧急信息」。
 *
 * 适配策略（参考 GitHub: lingion/sleepy、livebridge、HyperIsland 等）：
 *  1. 主路径 = Android 16 (API 36+) Live Updates：ProgressStyle + setRequestPromotedOngoing(true)
 *     + setShortCriticalText + POST_PROMOTED_NOTIFICATIONS 权限；ColorOS 16 / HyperOS 3+ /
 *     MagicOS 10+ / One UI 8+ / Pixel 等均识别这一套标准，不依赖厂商白名单。
 *  2. 厂商增强（API < 36 时使用，API 36+ 只保留标准通道，避免小米把通知降级为普通卡片）：
 *     - 小米 / Redmi / POCO：miui.focus.param（超级岛 / 焦点通知），filterWhenNoPermission=false 保证回退普通通知；
 *     - vivo / iQOO：notification.superx.* 原子通知 Bundle（需系统白名单，未通过时回退普通通知）；
 *     - 三星：android.ongoingActivityNoti.*（One UI 8 Now Bar）；
 *     - 荣耀/OPPO/华为：无公开三方协议（或需商务白名单/AGC 权益），使用标准 Live Updates 或普通常驻通知。
 *  3. 渠道重要性：vivo 要求 HIGH；其余 DEFAULT（无声音、无震动）。渠道 id 版本化，升级后自动重建。
 */
object Notifier {
    private const val CH_LIVE = "miles_live_v3"
    private const val CH_LIVE_OLD = "miles_live"
    private const val CH_LIVE_V2 = "miles_live_v2"
    private const val CH_LOCK = "miles_lock"
    private const val ID_LIVE = 2001
    private const val ID_LOCK = 2002
    private val PRIMARY = 0xFF0B6B8A.toInt()

    @Volatile private var previewUntilMs = 0L

    private data class LiveCard(
        val title: String,
        val body: String,
        val shortText: String,
        val head: String,
        val timeText: String,
        val detail: String,
        val progress: Int,
        val active: Boolean,
    )

    // ── 环境判断 ──
    private fun brand(): String = (Build.BRAND + " " + Build.MANUFACTURER).lowercase()

    private fun isXiaomi(): Boolean {
        val b = brand()
        return b.contains("xiaomi") || b.contains("redmi") || b.contains("poco")
    }

    private fun isVivo(): Boolean {
        val b = brand()
        return b.contains("vivo") || b.contains("iqoo")
    }

    private fun isSamsung(): Boolean = brand().contains("samsung")

    private fun isOppoFamily(): Boolean {
        val b = brand()
        return b.contains("oppo") || b.contains("oneplus") || b.contains("realme")
    }

    /** 系统是否允许发布 Live Updates（API 36+；false = 用户未在系统设置里开启） */
    fun canPromote(ctx: Context): Boolean? {
        if (Build.VERSION.SDK_INT < 36) return null
        return runCatching {
            (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canPostPromotedNotifications()
        }.getOrNull()
    }

    private fun samsungNowBar(ctx: Context): Boolean =
        runCatching { ctx.packageManager.hasSystemFeature("com.samsung.feature.nowbar") }.getOrDefault(false)

    private fun hasNotificationPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    // ── 渠道 ──
    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // 迁移：删除旧版本创建的低重要性渠道，让新渠道以正确的重要性与设置重建
            runCatching { nm.deleteNotificationChannel(CH_LIVE_OLD) }
            runCatching { nm.deleteNotificationChannel(CH_LIVE_V2) }
            if (nm.getNotificationChannel(CH_LIVE) == null) {
                val importance = if (isVivo()) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT
                val ch = NotificationChannel(CH_LIVE, Lang.t("notify.channel.live"), importance).apply {
                    description = Lang.t("settings.livePushSub")
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                }
                nm.createNotificationChannel(ch)
            }
            if (nm.getNotificationChannel(CH_LOCK) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CH_LOCK, Lang.t("notify.channel.lock"), NotificationManager.IMPORTANCE_LOW)
                        .apply {
                            setShowBadge(false)
                            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                            setSound(null, null)
                            enableVibration(false)
                        }
                )
            }
        }
    }

    private fun pending(ctx: Context, code: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    // ── 当前行程卡片选择 ──
    private fun mins(hhmm: String): Int? {
        val p = hhmm.split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun pickCard(trips: List<TripRepo.TripSummary>, items: List<ItemEntity>): LiveCard? {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val todayStr = today.toString()
        val nowM = now.hour * 60 + now.minute
        val titles = trips.associate { it.entity.id to it.entity.title }

        fun start(r: ItemEntity) = mins(r.timeStart)
        fun end(r: ItemEntity): Int? = r.timeEnd?.let { mins(it) } ?: start(r)?.plus(90)

        val todays = items.filter { it.date == todayStr }.sortedBy { it.timeStart }

        // 1) 正在进行
        val cur = todays.firstOrNull { r ->
            val s = start(r) ?: return@firstOrNull false
            val e = end(r) ?: return@firstOrNull false
            nowM in s..e
        }
        if (cur != null) {
            val s = start(cur) ?: 0
            val e = end(cur) ?: (s + 90)
            val pct = if (e > s) (((nowM - s) * 100f) / (e - s)).toInt().coerceIn(1, 99) else 50
            val range = cur.timeStart + (cur.timeEnd?.let { "–$it" } ?: "")
            return LiveCard(
                title = Lang.t("notify.live.now").replace("{place}", cur.place),
                body = listOf(titles[cur.tripId] ?: "", range).filter { it.isNotBlank() }.joinToString(" · "),
                shortText = cur.place.take(7),
                head = Lang.t("notify.live.ongoing"),
                timeText = cur.timeStart,
                detail = cur.place,
                progress = pct,
                active = true,
            )
        }

        // 2) 今天下一项
        val nextToday = todays.firstOrNull { (start(it) ?: 0) > nowM }
        // 3) 未来最近一项
        val nextFuture = items.filter { it.date > todayStr }.sortedWith(compareBy({ it.date }, { it.timeStart })).firstOrNull()
        val next = nextToday ?: nextFuture
        if (next != null) {
            val datePart = if (next.date == todayStr) next.timeStart else "${next.date.substring(5)} ${next.timeStart}"
            val range = datePart + (next.timeEnd?.let { "–$it" } ?: "")
            return LiveCard(
                title = Lang.t("notify.live.nextPrefix").replace("{place}", next.place),
                body = listOf(titles[next.tripId] ?: "", range).filter { it.isNotBlank() }.joinToString(" · "),
                shortText = next.place.take(7),
                head = Lang.t("notify.live.next"),
                timeText = next.timeStart,
                detail = next.place,
                progress = 0,
                active = false,
            )
        }

        // 4) 今天在某个行程日期范围内（当天没有日程也显示「旅行中」）
        val inTrip = trips.firstOrNull { todayStr >= it.entity.dateStart && todayStr <= (it.entity.dateEnd ?: it.entity.dateStart) }
        if (inTrip != null) {
            val t = inTrip.entity
            val startD = runCatching { LocalDate.parse(t.dateStart) }.getOrNull() ?: today
            val endD = runCatching { LocalDate.parse(t.dateEnd ?: t.dateStart) }.getOrNull() ?: startD
            val dayN = java.time.temporal.ChronoUnit.DAYS.between(startD, today).toInt() + 1
            val total = java.time.temporal.ChronoUnit.DAYS.between(startD, endD).toInt() + 1
            val pct = ((dayN * 100f) / total.coerceAtLeast(1)).toInt().coerceIn(1, 99)
            return LiveCard(
                title = Lang.t("notify.live.trip").replace("{title}", t.title),
                body = Lang.t("notify.live.tripDay").replace("{n}", dayN.toString()).replace("{total}", total.toString()),
                shortText = t.title.take(7),
                head = Lang.t("notify.live.tripHead"),
                timeText = "D$dayN",
                detail = t.title,
                progress = pct,
                active = true,
            )
        }
        return null
    }

    // ── 厂商扩展 ──
    /** 小米超级岛 / 焦点通知 payload（param_v2 协议）。仅 API < 36 时附加，API 36+ 走标准 Live Updates。 */
    private fun xiaomiFocusJson(card: LiveCard): String {
        val root = JSONObject()
        val v2 = JSONObject()
        v2.put("protocol", 1)
        v2.put("business", "travel")
        v2.put("islandFirstFloat", true)
        v2.put("enableFloat", false)
        v2.put("updatable", true)
        v2.put("timeout", 720)
        v2.put("cancel", false)
        v2.put("reopen", "reopen")
        v2.put("filterWhenNoPermission", false)
        v2.put("sequence", System.currentTimeMillis())
        v2.put("ticker", card.shortText)
        val island = JSONObject()
        island.put("islandProperty", 1)
        island.put("islandOrder", true)
        island.put("dismissIsland", false)
        island.put("highlightColor", "#0B6B8A")
        val left = JSONObject()
        left.put("type", 1)
        left.put("picInfo", JSONObject().put("type", 1))
        left.put("textInfo", JSONObject().put("title", card.head.take(2)).put("content", card.timeText).put("showHighlightColor", false))
        val big = JSONObject()
        big.put("imageTextInfoLeft", left)
        big.put("textInfo", JSONObject().put("title", card.timeText).put("content", card.detail).put("showHighlightColor", true))
        island.put("bigIslandArea", big)
        val small = JSONObject()
        small.put("picInfo", JSONObject().put("type", 1))
        island.put("smallIslandArea", small)
        v2.put("param_island", island)
        v2.put("baseInfo", JSONObject().put("title", card.title).put("content", card.body).put("colorTitle", "#0B6B8A").put("type", 2))
        root.put("param_v2", v2)
        return root.toString()
    }

    private fun xiaomiFocusPermission(ctx: Context): Boolean = runCatching {
        val extras = Bundle().apply { putString("package", ctx.packageName) }
        ctx.contentResolver.call(
            Uri.parse("content://miui.statusbar.notification.public"),
            "canShowFocus", null, extras,
        )?.getBoolean("canShowFocus", false) ?: false
    }.getOrDefault(false)

    private var vivoSceneRegistered: Boolean? = null

    /** vivo 原子通知：尝试反射登记场景（白名单制，是否放行由系统决定；不放行时 showNotify=true 回退普通通知） */
    private fun vivoRegisterScenes(ctx: Context): Boolean {
        vivoSceneRegistered?.let { return it }
        val ok = runCatching {
            val scenes = listOf("NAVIGATION", "TRAIN", "FLIGHT", "METTING", "TIMER")
            val enabled = MutableList(scenes.size) { "true" }
            val allowed = MutableList(scenes.size) { "true" }
            val packages = MutableList(scenes.size) { ctx.packageName }
            val m = Class.forName("android.app.NotificationManager").getMethod(
                "setSuperXInfosSceneList",
                MutableList::class.java, MutableList::class.java, MutableList::class.java, MutableList::class.java,
            )
            m.invoke(ctx.getSystemService(Context.NOTIFICATION_SERVICE), scenes, enabled, packages, allowed)
            true
        }.getOrDefault(false)
        vivoSceneRegistered = ok
        return ok
    }

    private fun vivoExtras(ctx: Context, card: LiveCard, pi: PendingIntent): Bundle? {
        if (!vivoRegisterScenes(ctx)) return null
        val icon = Icon.createWithResource(ctx, android.R.drawable.ic_menu_mylocation)
        val pct = card.progress.coerceIn(0, 100)
        val shortInfos = Bundle().apply {
            putString("notification.superx.shortInfos.describeShort", card.detail.take(20))
            putString("notification.superx.shortInfos.coreInfoShort", card.timeText)
            putParcelable("notification.superx.shortInfos.image", icon)
            putParcelable("notification.superx.shortInfos.imageClickResp", pi)
        }
        val infos = Bundle().apply {
            putInt("notification.superx.infos.progress", pct)
            putParcelableArrayList("notification.superx.infos.nodeIcon", arrayListOf(icon, icon))
        }
        val capsule = Bundle().apply {
            putInt("notification.superx.capsule.state", 1)
            putParcelable("notification.superx.capsule.icon", icon)
            putString("notification.superx.capsule.content", card.shortText)
            putParcelable("notification.superx.capsule.clickResp", pi)
        }
        val island = Bundle().apply {
            putInt("island.superx.leftTemplate", 1)
            putInt("island.superx.rightTemplate", 2)
            putBoolean("island.superx.forceShow", true)
            putBoolean("island.superx.showBarWhenCard", false)
            putInt("island.superx.template", 4)
            putInt("island.superx.islandClick", 0)
            putParcelable("island.superx.clickResp", pi)
            putBundle("island.superx.baseInfos", Bundle().apply {
                putParcelable("notification.superx.baseInfos.icon", icon)
                putCharSequence("notification.superx.baseInfos.title", card.detail.take(20))
                putCharSequence("notification.superx.baseInfos.content", card.head)
                putInt("notification.superx.baseInfos.subInfo", 5)
                putInt("notification.superx.baseInfos.subProgress", pct)
                putInt("notification.superx.baseInfos.progressState", if (card.active) 0 else 1)
                putInt("notification.superx.baseInfos.subProgressColor", PRIMARY)
            })
            putBundle("island.superx.leftInfo", Bundle().apply {
                putParcelable("island.superx.leftInfo.icon", icon)
                putString("island.superx.leftInfo.content", card.timeText)
            })
            putBundle("island.superx.rightInfo", Bundle().apply {
                putInt("island.superx.rightInfo.progressValue", pct)
                putInt("island.superx.rightInfo.progressState", if (card.active) 0 else 1)
                putInt("island.superx.rightInfo.progressColor", PRIMARY)
                putString("island.superx.rightInfo.progressContent", card.head)
                putParcelable("island.superx.rightInfo.clickResp", pi)
            })
        }
        return Bundle().apply {
            putInt("notification.superx.operation", 0)
            putBoolean("notification.superx.showNotify", true)
            putInt("notification.superx.template", 2)
            putString("notification.superx.scene", "NAVIGATION")
            putInt("notification.superx.changedRecord", (System.currentTimeMillis() / 1000L).toInt())
            putInt("notification.superx.displays", 65809)
            putBoolean("notification.superx.islandNotify", true)
            putParcelable("notification.superx.clickResp", pi)
            putBundle("notification.superx.baseInfos", Bundle().apply {
                putCharSequence("notification.superx.baseInfos.title", card.detail.take(20))
                putCharSequence("notification.superx.baseInfos.content", card.title.take(30))
                putInt("notification.superx.baseInfos.progressState", if (card.active) 0 else 1)
            })
            putBundle("notification.superx.infos", infos)
            putBundle("notification.superx.shortInfos", shortInfos)
            putBundle("notification.superx.capsule", capsule)
            putBundle("notification.superx.island", island)
        }
    }

    private fun samsungExtras(card: LiveCard): Bundle = Bundle().apply {
        putInt("android.ongoingActivityNoti.style", 1)
        putString("android.ongoingActivityNoti.primaryInfo", card.title)
        putString("android.ongoingActivityNoti.secondaryInfo", card.detail)
        putString("android.ongoingActivityNoti.nowbarPrimaryInfo", card.title)
        putString("android.ongoingActivityNoti.nowbarSecondaryInfo", card.detail)
    }

    // ── 构建并发送 ──
    private fun buildNotification(ctx: Context, card: LiveCard): Notification {
        val pi = pending(ctx, 1)
        val pct = card.progress.coerceIn(0, 100)
        val builder = NotificationCompat.Builder(ctx, CH_LIVE)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setColor(PRIMARY)
            .setContentTitle(card.title)
            .setContentText(card.body)
            .setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgress(pct)
                    .setStyledByProgress(card.active && pct in 1..99)
            )
            .setProgress(100, pct, false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setAutoCancel(false)
            .setCategory(if (card.active) NotificationCompat.CATEGORY_PROGRESS else NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .setDeleteIntent(pending(ctx, 3))
            .setRequestPromotedOngoing(true)

        // Android 16+ Live Updates 状态栏条状标签短文本
        runCatching { builder.setShortCriticalText(card.shortText) }

        // 厂商增强（API < 36 时附加；API 36+ 保持通知纯净，避免厂商把通知降级）
        if (Build.VERSION.SDK_INT < 36) {
            if (isXiaomi()) {
                runCatching {
                    builder.addExtras(Bundle().apply { putString("miui.focus.param", xiaomiFocusJson(card)) })
                }
            }
            if (isVivo()) {
                runCatching { vivoExtras(ctx, card, pi)?.let { builder.addExtras(it) } }
            }
            if (isSamsung() && samsungNowBar(ctx)) {
                runCatching { builder.addExtras(samsungExtras(card)) }
            }
        }
        return builder.build()
    }

    private fun postLive(ctx: Context, card: LiveCard): Boolean = runCatching {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!hasNotificationPermission(ctx) || !nmc.areNotificationsEnabled()) return@runCatching false
        nmc.notify(ID_LIVE, buildNotification(ctx, card))
        true
    }.getOrDefault(false)

    fun postPreview(ctx: Context) {
        runCatching {
            ensureChannels(ctx)
            val now = LocalTime.now()
            val end = now.plusMinutes(40)
            val card = LiveCard(
                title = Lang.t("notify.live.now").replace("{place}", "丽江古城 · 木府"),
                body = "丽江 6 日 · ${"%02d:%02d".format(now.hour, now.minute)}–${"%02d:%02d".format(end.hour, end.minute)}",
                shortText = "丽江古城",
                head = Lang.t("notify.live.ongoing"),
                timeText = "%02d:%02d".format(now.hour, now.minute),
                detail = "丽江古城 · 木府",
                progress = 35,
                active = true,
            )
            previewUntilMs = System.currentTimeMillis() + 180_000L
            postLive(ctx, card)
        }
    }

    fun previewPosted(ctx: Context): Boolean = hasNotificationPermission(ctx) && NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    fun sync(ctx: Context, trips: List<TripRepo.TripSummary>, items: List<ItemEntity>) {
        runCatching {
            ensureChannels(ctx)
            val nm = NotificationManagerCompat.from(ctx)
            if (System.currentTimeMillis() < previewUntilMs) return@runCatching
            val notificationsOk = Prefs.notifyOn.value && nm.areNotificationsEnabled() && hasNotificationPermission(ctx)
            if (!notificationsOk) {
                nm.cancel(ID_LIVE)
                nm.cancel(ID_LOCK)
                return@runCatching
            }

            // ── 当前行程 ──
            if (Prefs.livePush.value) {
                val card = pickCard(trips, items)
                if (card != null) postLive(ctx, card) else nm.cancel(ID_LIVE)
            } else {
                nm.cancel(ID_LIVE)
            }

            // ── 锁屏常驻紧急信息 ──
            if (Prefs.lockInfo.value) {
                val name = Prefs.name.value.trim().ifEmpty { Lang.t("mine.traveler") }
                val allergies = Prefs.allergies.value.trim()
                val contacts = listOf(Prefs.contact1.value, Prefs.contact2.value).map { it.trim() }
                    .filter { it.isNotEmpty() }.joinToString(" / ")
                val body = if (allergies.isEmpty() && contacts.isEmpty()) Lang.t("notify.lock.empty")
                else Lang.t("notify.lock.body")
                    .replace("{allergies}", allergies.ifEmpty { "—" })
                    .replace("{contacts}", contacts.ifEmpty { "—" })
                val n = NotificationCompat.Builder(ctx, CH_LOCK)
                    .setSmallIcon(android.R.drawable.ic_menu_info_details)
                    .setContentTitle(Lang.t("notify.lock.title").replace("{name}", name))
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setSilent(true)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(pending(ctx, 2))
                    .build()
                nm.notify(ID_LOCK, n)
            } else {
                nm.cancel(ID_LOCK)
            }
        }
    }

    fun cancelAll(ctx: Context) {
        runCatching {
            val nm = NotificationManagerCompat.from(ctx)
            nm.cancel(ID_LIVE)
            nm.cancel(ID_LOCK)
        }
    }

    // ── 诊断（设置页 → 实况通知诊断）──
    fun diagnostics(ctx: Context): List<String> {
        val out = mutableListOf<String>()
        out.add("${Lang.t("diag.device")}: ${Build.MANUFACTURER} ${Build.MODEL}")
        out.add("${Lang.t("diag.android")}: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        out.add("${Lang.t("diag.notifyPerm")}: ${if (hasNotificationPermission(ctx)) Lang.t("diag.granted") else Lang.t("diag.denied")}")
        val enabled = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        out.add("${Lang.t("diag.notifyEnabled")}: ${if (enabled) Lang.t("diag.enabled") else Lang.t("diag.disabled")}")
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = runCatching { nm.getNotificationChannel(CH_LIVE) }.getOrNull()
        val impText = when (ch?.importance) {
            NotificationManager.IMPORTANCE_HIGH, NotificationManager.IMPORTANCE_MAX -> Lang.t("diag.importanceHigh")
            NotificationManager.IMPORTANCE_DEFAULT -> Lang.t("diag.importanceDefault")
            NotificationManager.IMPORTANCE_LOW -> Lang.t("diag.importanceLow")
            null -> "-"
            else -> ch.importance.toString()
        }
        out.add("${Lang.t("diag.channel")}: $CH_LIVE · ${Lang.t("diag.importance")}=$impText")

        if (Build.VERSION.SDK_INT >= 36) {
            val allowed = runCatching { nm.canPostPromotedNotifications() }.getOrNull()
            out.add("${Lang.t("diag.liveUpdates")}: ${Lang.t("diag.supported")}")
            out.add("${Lang.t("diag.promoAllowed")}: ${when (allowed) { true -> Lang.t("common.yes"); false -> Lang.t("diag.promoOff"); null -> "-" }}")
        } else {
            out.add("${Lang.t("diag.liveUpdates")}: ${Lang.t("diag.unsupported")} (API < 36)")
        }
        if (isOppoFamily() && Build.VERSION.SDK_INT < 36) {
            out.add(Lang.t("diag.oppoOld"))
        }
        if (isXiaomi()) {
            val proto = runCatching { Settings.System.getInt(ctx.contentResolver, "notification_focus_protocol", 0) }.getOrDefault(0)
            val can = xiaomiFocusPermission(ctx)
            out.add("${Lang.t("diag.xiaomi")}: protocol=$proto · canShowFocus=${if (can) Lang.t("common.yes") else Lang.t("common.no")}")
        }
        if (isVivo()) {
            out.add("${Lang.t("diag.vivo")}: ${if (vivoRegisterScenes(ctx)) Lang.t("common.yes") else Lang.t("common.no")}")
        }
        val attached = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 36) attached.add("Android16 LiveUpdates")
        if (Build.VERSION.SDK_INT < 36) {
            if (isXiaomi()) attached.add("Xiaomi miui.focus.param")
            if (isVivo()) attached.add("vivo notification.superx.*")
            if (isSamsung() && samsungNowBar(ctx)) attached.add("Samsung ongoingActivityNoti.*")
        }
        out.add("${Lang.t("diag.vendor")}: ${attached.joinToString(" / ").ifEmpty { Lang.t("diag.none") }}")
        out.add("${Lang.t("notify.channel.live")} → ${ch?.let { "${it.name}" } ?: "-"}")
        return out
    }
}
