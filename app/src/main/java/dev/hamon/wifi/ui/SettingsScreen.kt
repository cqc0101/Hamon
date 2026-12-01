package dev.hamon.wifi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hamon.wifi.BuildConfig
import dev.hamon.wifi.data.OuiLoadState
import dev.hamon.wifi.update.UpdateState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(rootEnabled: Boolean, rootStatus: String, ouiState: OuiLoadState,
    update: UpdateState, onBack: () -> Unit, onRoot: (Boolean) -> Unit,
    onCheck: () -> Unit, onDownload: () -> Unit, onInstall: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text("设置") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
        }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SettingsCard("扫描模式") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Root 主动扫描模式", fontSize = 14.sp)
                    Switch(rootEnabled, onRoot, modifier = Modifier.testTag("root_mode"))
                }
                Text(rootStatus, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                Text("默认关闭。开启时请求 su 并使用 iw 主动扫描；未授权、缺少 iw 或驱动不支持时自动回退。",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingsCard("离线厂商库") {
                Text(if (ouiState.loaded) "${ouiState.entries} 条 IEEE MA-L 前缀" else ouiState.error ?: "正在加载离线数据",
                    fontSize = 13.sp)
                Text("常见网络设备厂商子集；本地管理或随机地址不推断品牌。", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingsCard("应用更新") {
                Text("Hamon ${BuildConfig.VERSION_NAME}", fontSize = 15.sp)
                Text(update.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (update.busy) {
                    if (update.progress != null) LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCheck, enabled = !update.busy, modifier = Modifier.testTag("check_updates")) { Text("检测更新", fontSize = 11.sp) }
                    if (update.release != null && update.downloaded == null) Button(onClick = onDownload, enabled = !update.busy, modifier = Modifier.testTag("download_update")) {
                        Text("下载更新", fontSize = 11.sp)
                    }
                    if (update.downloaded != null) Button(onClick = onInstall, enabled = !update.busy) { Text("安装并重开", fontSize = 11.sp) }
                }
                Text("从 cqc0101/Hamon 的 GitHub Releases 下载，校验 SHA-256、包名和签名后交给系统确认安装。若系统阻止自动重开，请点击安装器的“打开”。",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
