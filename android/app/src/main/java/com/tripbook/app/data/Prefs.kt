package com.tripbook.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf

/** 全局偏好（SharedPreferences）+ Compose 可观察状态。 */
object Prefs {
    private lateinit var sp: SharedPreferences

    val lang = mutableStateOf("zh-CN")
    val themeMode = mutableStateOf("system")      // system | light | dark
    val notifyOn = mutableStateOf(true)
    val tripRemind = mutableStateOf(true)
    val livePush = mutableStateOf(true)
    val lockInfo = mutableStateOf(true)

    // 个人资料
    val name = mutableStateOf("")
    val age = mutableStateOf("")
    val height = mutableStateOf("")
    val weight = mutableStateOf("")
    val allergies = mutableStateOf("")
    val blood = mutableStateOf("")
    val contact1 = mutableStateOf("")
    val contact2 = mutableStateOf("")
    val accountId = mutableStateOf("")

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("tripbook_prefs", Context.MODE_PRIVATE)
        lang.value = sp.getString("lang", "zh-CN") ?: "zh-CN"
        themeMode.value = sp.getString("theme", "system") ?: "system"
        notifyOn.value = sp.getBoolean("notify", true)
        tripRemind.value = sp.getBoolean("remind", true)
        livePush.value = sp.getBoolean("live", true)
        lockInfo.value = sp.getBoolean("lockinfo", true)
        name.value = sp.getString("p_name", "") ?: ""
        age.value = sp.getString("p_age", "") ?: ""
        height.value = sp.getString("p_height", "") ?: ""
        weight.value = sp.getString("p_weight", "") ?: ""
        allergies.value = sp.getString("p_allergies", "") ?: ""
        blood.value = sp.getString("p_blood", "") ?: ""
        contact1.value = sp.getString("p_c1", "") ?: ""
        contact2.value = sp.getString("p_c2", "") ?: ""
        accountId.value = sp.getString("account_id", "") ?: ""
        if (accountId.value.isEmpty()) {
            accountId.value = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
            sp.edit().putString("account_id", accountId.value).apply()
        }
    }

    fun setLang(code: String) { lang.value = code; sp.edit().putString("lang", code).apply() }
    fun setTheme(mode: String) { themeMode.value = mode; sp.edit().putString("theme", mode).apply() }
    fun setNotify(v: Boolean) { notifyOn.value = v; sp.edit().putBoolean("notify", v).apply() }
    fun setRemind(v: Boolean) { tripRemind.value = v; sp.edit().putBoolean("remind", v).apply() }
    fun setLive(v: Boolean) { livePush.value = v; sp.edit().putBoolean("live", v).apply() }
    fun setLock(v: Boolean) { lockInfo.value = v; sp.edit().putBoolean("lockinfo", v).apply() }
    fun saveProfile(n: String, a: String, h: String, w: String, al: String, bl: String, c1: String, c2: String) {
        name.value = n; age.value = a; height.value = h; weight.value = w
        allergies.value = al; blood.value = bl; contact1.value = c1; contact2.value = c2
        sp.edit().putString("p_name", n).putString("p_age", a).putString("p_height", h)
            .putString("p_weight", w).putString("p_allergies", al).putString("p_blood", bl)
            .putString("p_c1", c1).putString("p_c2", c2).apply()
    }
}
