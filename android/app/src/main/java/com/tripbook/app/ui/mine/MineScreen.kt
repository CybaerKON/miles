package com.tripbook.app.ui.mine

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** R16-R20：我的 = 登录 / 导入导出 / 个人资料 / 设置（通知、灵动岛）/ 关于。 */
@Composable
fun MineScreen() {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        item { Text("我的", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp)) }
        item { SectionCard("账号", listOf("登录 / 本地账号（多端填同一 ID 配对）", "同步：WebDAV · S3 · 夸克 · 局域网")) }
        item { SectionCard("数据", listOf("导入旅行计划（.tripbook）", "导出旅行计划（整本 / 单个日程）")) }
        item { SectionCard("个人资料", listOf("姓名 · 年龄 · 身高 · 体重", "药物过敏史 · 本人/家人电话", "常驻锁屏紧急信息 开关")) }
        item { SectionCard("设置", listOf("通知总开关", "推送当前条目到灵动岛/实况窗", "关于（作者 · GitHub）")) }
    }
}

@Composable
private fun SectionCard(title: String, rows: List<String>) {
    ElevatedCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            rows.forEach { ListItem(headlineContent = { Text(it) }) }
        }
    }
}
