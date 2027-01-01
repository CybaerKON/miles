package com.tripbook.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tripbook.app.MainActivity
import com.tripbook.app.data.db.ItemEntity
import com.tripbook.app.i18n.Lang
import java.time.LocalDate
import java.time.LocalTime

/**
 * 通知：常驻「当前行程」（灵动岛/实况窗降级形态）与「锁屏常驻紧急信息」。
 * 由 AppNav 在数据/开关变化时调用 sync；无权限时静默跳过。
 */
object Notifier {
    private const val CH_LIVE = "miles_live"
    private const val CH_LOCK = "miles_lock"
    private const val ID_LIVE = 2001
    private const val ID_LOCK = 2002

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CH_LIVE) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CH_LIVE, Lang.t("notify.channel.live"), NotificationManager.IMPORTANCE_LOW)
                        .apply { setShowBadge(false); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC }
                )
            }
            if (nm.getNotificationChannel(CH_LOCK) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CH_LOCK, Lang.t("notify.channel.lock"), NotificationManager.IMPORTANCE_LOW)
                        .apply { setShowBadge(false); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC }
                )
            }
        }
    }

    private fun pending(ctx: Context, code: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun mins(hhmm: String): Int? {
        val p = hhmm.split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun sync(ctx: Context, trips: List<TripRepo.TripSummary>, items: List<ItemEntity>) {
        runCatching {
            ensureChannels(ctx)
            val nm = NotificationManagerCompat.from(ctx)
            if (!Prefs.notifyOn.value || !nm.areNotificationsEnabled()) {
                cancelAll(ctx)
                return@runCatching
            }

            // ── 当前行程（常驻） ──
            if (Prefs.livePush.value) {
                val today = LocalDate.now().toString()
                val list = items.filter { it.date == today }.sortedBy { it.timeStart }
                val nowM = LocalTime.now().let { it.hour * 60 + it.minute }
                val current = list.firstOrNull { r ->
                    val s = mins(r.timeStart) ?: return@firstOrNull false
                    val e = r.timeEnd?.let { mins(it) }
                    nowM >= s && (if (e != null) nowM <= e else nowM <= s + 90)
                }
                val next = list.firstOrNull { r -> (mins(r.timeStart) ?: 0) > nowM }
                val target = current ?: next
                if (target != null) {
                    val tripTitle = trips.firstOrNull { it.entity.id == target.tripId }?.entity?.title ?: ""
                    val timeText = if (target.timeEnd != null) "${target.timeStart}–${target.timeEnd}" else target.timeStart
                    val title = if (current != null) Lang.t("notify.live.now").replace("{place}", target.place)
                    else "${target.timeStart} · ${target.place}"
                    val text = listOf(tripTitle, timeText).filter { it.isNotBlank() }.joinToString(" · ")
                    val n = NotificationCompat.Builder(ctx, CH_LIVE)
                        .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                        .setContentTitle(title)
                        .setContentText(text)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .setSilent(true)
                        .setPriority(NotificationCompat.PRIORITY_LOW)
                        .setCategory(NotificationCompat.CATEGORY_STATUS)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setContentIntent(pending(ctx, 1))
                        .build()
                    nm.notify(ID_LIVE, n)
                } else {
                    nm.cancel(ID_LIVE)
                }
            } else {
                nm.cancel(ID_LIVE)
            }

            // ── 锁屏常驻紧急信息 ──
            if (Prefs.lockInfo.value) {
                val name = Prefs.name.value.trim().ifEmpty { Lang.t("mine.traveler") }
                val allergies = Prefs.allergies.value.trim()
                val contacts = listOf(Prefs.contact1.value, Prefs.contact2.value).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ")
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
}
