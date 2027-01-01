package com.tripbook.app.i18n

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import com.tripbook.app.data.Prefs
import org.json.JSONObject
import java.io.File

/** 多语言管理：内置 zh-CN / en（assets/lang）+ 可导入第三方语言包（specs/i18n.md）。 */
object Lang {
    private var zh: Map<String, String> = emptyMap()
    private var cur: Map<String, String> = emptyMap()
    private var ctxRef: Context? = null

    /** bump 触发全局重组 */
    val version = mutableStateOf(0)

    data class Pack(val code: String, val name: String, val builtIn: Boolean)

    private fun userDir(ctx: Context) = File(ctx.filesDir, "langs").apply { mkdirs() }

    private fun parse(text: String): Pair<Pack, Map<String, String>>? = runCatching {
        val root = JSONObject(text)
        val meta = root.getJSONObject("meta")
        if (meta.optInt("format", 1) != 1) return null
        val code = meta.getString("code")
        val name = meta.optString("name", code)
        val strings = root.getJSONObject("strings")
        val m = mutableMapOf<String, String>()
        strings.keys().forEach { k -> m[k] = strings.getString(k) }
        Pack(code, name, code == "zh-CN" || code == "en") to m
    }.getOrNull()

    fun init(ctx: Context) {
        ctxRef = ctx
        zh = loadAsset(ctx, "lang/zh-CN.json") ?: emptyMap()
        cur = zh
        set(Prefs.lang.value, persist = false)
    }

    private fun loadAsset(ctx: Context, path: String): Map<String, String>? = runCatching {
        ctx.assets.open(path).bufferedReader().use { it.readText() }.let { parse(it)?.second }
    }.getOrNull()

    private fun loadFile(f: File): Map<String, String>? = runCatching { parse(f.readText())?.second }.getOrNull()

    fun packs(ctx: Context = ctxRef!!): List<Pack> {
        val list = mutableListOf<Pack>()
        list.add(Pack("zh-CN", "简体中文", true))
        loadAsset(ctx, "lang/en.json")?.let { list.add(Pack("en", "English", true)) }
        userDir(ctx).listFiles { f -> f.name.endsWith(".json") }?.forEach { f ->
            runCatching { parse(f.readText())?.first }.getOrNull()?.let { p ->
                if (list.none { it.code == p.code }) list.add(p)
            }
        }
        return list
    }

    fun set(code: String, persist: Boolean = true) {
        val ctx = ctxRef ?: return
        cur = when (code) {
            "zh-CN" -> loadAsset(ctx, "lang/zh-CN.json") ?: zh
            "en" -> loadAsset(ctx, "lang/en.json") ?: zh
            else -> loadFile(File(userDir(ctx), "$code.json")) ?: zh
        }
        if (persist) Prefs.setLang(code)
        version.value = version.value + 1
    }

    fun t(key: String): String = cur[key] ?: zh[key] ?: key

    /** 导入语言包 JSON 文本；成功返回 code，失败返回 null */
    fun importPack(ctx: Context, uri: Uri): String? = runCatching {
        val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return null
        val (pack, _) = parse(text) ?: return null
        if (pack.code == "zh-CN" || pack.code == "en") return null
        File(userDir(ctx), "${pack.code}.json").writeText(text)
        pack.code
    }.getOrNull()

    /** 给 UI 用的便捷别名：S.t("key") */
    object S { fun t(key: String) = Lang.t(key) }
}
