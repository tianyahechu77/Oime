package com.azime.input.ui.donate

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * 2026-12-24：**打赏页**（○ 菜单 → 打赏）。
 * 显示收款码图片：把图片放到 `/sdcard/Download/oime_donate.png`（或 .jpg / OimeDonate.png）即可。
 */
class DonateActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Page() }
    }

    private fun findQr(): File? {
        val names = listOf("oime_donate.png", "oime_donate.jpg", "OimeDonate.png", "OimeDonate.jpg")
        val dirs = listOf(
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
            android.os.Environment.getExternalStorageDirectory(),
            getExternalFilesDir(null) ?: filesDir,
        )
        for (d in dirs) for (n in names) {
            val f = File(d, n)
            if (f.isFile && f.length() > 0) return f
        }
        return null
    }

    @Composable
    private fun Page() {
        val c = MaterialTheme.colorScheme
        val qr = remember { findQr() }
        val bmp = remember {
            qr?.let { f -> runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() }
        }
        Surface(modifier = Modifier.fillMaxSize(), color = c.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("谢谢你使用 Oime", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Oime 是免费、开源、无广告的输入法。\n如果它帮到了你，欢迎打赏支持作者继续维护。",
                    fontSize = 14.sp,
                    color = c.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "打赏收款码",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(280.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("收款码未放置", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.error)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "把收款码图片重命名为 oime_donate.png 放到平板：\n/sdcard/Download/oime_donate.png\n重新进入本页即可显示。",
                            fontSize = 13.sp,
                            color = c.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "再次进入本页可刷新图片",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "返回",
                    fontSize = 15.sp,
                    color = c.onPrimary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .background(c.primary, RoundedCornerShape(8.dp))
                        .clickable { finish() }
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
