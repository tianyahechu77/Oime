package com.azime.input.ui.transfer

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azime.input.core.transfer.FileTransferServer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 2026-12-24：**HTTP 文件传输页**（○ 菜单 → 文件传输）。
 * 进来即启动本机小服务（端口 8899），页面显示访问地址；退出页面即停服务。
 */
class FileTransferActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!FileTransferServer.running) FileTransferServer.start(applicationContext)
        setContent { Page() }
    }

    override fun onDestroy() {
        FileTransferServer.stop()
        super.onDestroy()
    }

    /**
     * 取本机局域网 IPv4（2026-12-24：不用 WifiManager.getConnectionInfo —— 它要
     * ACCESS_WIFI_STATE 权限，清单没声明会 SecurityException 崩）。
     * ① ConnectivityManager.linkProperties（只需已声明的 ACCESS_NETWORK_STATE）
     * ② 兜底：NetworkInterface 枚举 wlan/eth 的 IPv4。
     */
    private fun wifiIp(ctx: Context): String {
        runCatching {
            val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val lp = cm?.getLinkProperties(cm.activeNetwork)
            lp?.linkAddresses?.forEach { la ->
                val a = la.address
                if (a.address.size == 4 && !a.isLoopbackAddress) return a.hostAddress ?: ""
            }
        }
        runCatching {
            val ifs = java.net.NetworkInterface.getNetworkInterfaces()
            while (ifs != null && ifs.hasMoreElements()) {
                val iface = ifs.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val n = iface.name.orEmpty()
                if (!(n.startsWith("wlan") || n.startsWith("eth") || n.startsWith("en"))) continue
                for (a in iface.inetAddresses) {
                    val b = a.address
                    if (b.size == 4 && !a.isLoopbackAddress) return a.hostAddress ?: ""
                }
            }
        }
        return "未连接 Wi-Fi"
    }

    @Composable
    private fun Page() {
        val c = MaterialTheme.colorScheme
        var running by remember { mutableStateOf(FileTransferServer.running) }
        var err by remember { mutableStateOf(FileTransferServer.lastError) }
        var tick by remember { mutableStateOf(0) }
        val ip = remember { wifiIp(this@FileTransferActivity) }
        val dir = remember { FileTransferServer.dir(applicationContext) }
        val files = remember(tick) {
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.take(100).orEmpty()
        }
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(1500)
                tick++
            }
        }
        val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }

        Surface(modifier = Modifier.fillMaxSize(), color = c.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text("文件传输（HTTP）", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
                Spacer(Modifier.height(12.dp))

                Card {
                    Text(
                        if (running) "服务运行中" else "服务已停止",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (running) Color(0xFF2E7D32) else c.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (running) {
                        Text("在电脑 / 手机浏览器打开：", fontSize = 13.sp, color = c.onSurfaceVariant)
                        Text(
                            "http://$ip:${FileTransferServer.PORT}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.primary,
                        )
                        if (err.isNotEmpty()) {
                            Text("启动错误：$err", fontSize = 12.sp, color = c.error)
                        }
                    } else {
                        if (err.isNotEmpty()) Text("启动失败：$err", fontSize = 12.sp, color = c.error)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn(if (running) "停止服务" else "启动服务") {
                            if (running) {
                                FileTransferServer.stop()
                            } else {
                                FileTransferServer.start(applicationContext)
                            }
                            running = FileTransferServer.running
                            err = FileTransferServer.lastError
                        }
                        Btn("刷新列表") { tick++ }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("保存目录：${dir.absolutePath}", fontSize = 12.sp, color = c.onSurfaceVariant)
                    Text("提示：同一 Wi-Fi 下才能访问；页面里选文件点「上传」即可；退出本页服务自动停止。", fontSize = 12.sp, color = c.onSurfaceVariant)
                }

                Spacer(Modifier.height(12.dp))
                Text("已收到的文件（${files.size}）", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
                Spacer(Modifier.height(6.dp))
                if (files.isEmpty()) {
                    Text("（暂无文件）", fontSize = 13.sp, color = c.onSurfaceVariant)
                }
                files.forEach { f ->
                    Card {
                        Text(f.name, fontSize = 14.sp, color = c.onSurface, fontWeight = FontWeight.Medium)
                        Text(
                            "${fmt.format(Date(f.lastModified()))} · ${f.length() / 1024} KB",
                            fontSize = 12.sp,
                            color = c.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Btn("返回") { finish() }
            }
        }
    }

    @Composable
    private fun Card(content: @Composable () -> Unit) {
        val c = MaterialTheme.colorScheme
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .background(c.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(14.dp),
        ) { content() }
    }

    @Composable
    private fun Btn(label: String, onClick: () -> Unit) {
        val c = MaterialTheme.colorScheme
        Text(
            label,
            fontSize = 15.sp,
            color = c.onPrimary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .background(c.primary, RoundedCornerShape(8.dp))
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}
