package com.azime.input.core.transfer

import android.content.Context
import android.os.Environment
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 2026-12-24：**极简 HTTP 文件传输服务**（零第三方依赖，纯 ServerSocket）。
 *
 * - `GET  /`           上传页（HTML：多文件选择 + 拖拽 + 文件列表）
 * - `POST /upload`     multipart/form-data 多文件上传 → 存进 [dir]
 * - `GET  /dl/<name>`  下载
 *
 * 只监听局域网（Wi-Fi），无鉴权——用完即关（Activity 关闭即 stop）。
 */
object FileTransferServer {

    const val PORT = 8899

    @Volatile
    private var server: ServerSocket? = null
    private var thread: Thread? = null

    @Volatile
    var running: Boolean = false
        private set

    @Volatile
    var lastError: String = ""
        private set

    /** 存文件的目录：优先公共 `Download/Oime传输`；不可写时退到应用外部目录。 */
    fun dir(context: Context): File {
        val pub = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Oime传输",
        )
        if (pub.exists() || pub.mkdirs()) {
            if (pub.canWrite()) return pub
        }
        val alt = File(context.getExternalFilesDir(null) ?: context.filesDir, "transfer")
        alt.mkdirs()
        return alt
    }

    fun start(context: Context, port: Int = PORT): Boolean {
        if (running) return true
        val app = context.applicationContext
        return try {
            val ss = ServerSocket(port)
            ss.reuseAddress = true
            server = ss
            running = true
            lastError = ""
            val t = Thread { acceptLoop(ss, app) }
            t.isDaemon = true
            t.name = "oime-http"
            t.start()
            thread = t
            true
        } catch (e: Exception) {
            running = false
            lastError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    fun stop() {
        running = false
        runCatching { server?.close() }
        server = null
        thread?.interrupt()
        thread = null
    }

    private fun acceptLoop(ss: ServerSocket, app: Context) {
        while (running) {
            try {
                val s = ss.accept()
                Thread {
                    runCatching { handle(s, app) }
                        .onFailure { android.util.Log.e("OimeHttp", "handle error", it) }
                    runCatching { s.close() }
                }.apply { isDaemon = true; start() }
            } catch (e: Exception) {
                if (!running) break
            }
        }
    }

    // ── HTTP 处理 ─────────────────────────────────────────────

    private class Req(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
    )

    private fun readHead(ins: InputStream): Req? {
        val buf = ByteArrayOutputStream()
        var s = 0
        while (true) {
            val b = ins.read()
            if (b < 0) return null
            buf.write(b)
            s = when (s) {
                0 -> if (b == 13) 1 else 0
                1 -> if (b == 10) 2 else if (b == 13) 1 else 0
                2 -> if (b == 13) 3 else 0
                3 -> if (b == 10) 4 else 0
                else -> 4
            }
            if (s == 4) break
            if (buf.size() > 65536) return null
        }
        val text = String(buf.toByteArray(), Charsets.ISO_8859_1)
        val lines = text.split("\r\n")
        val first = lines.firstOrNull().orEmpty().split(" ")
        if (first.size < 2) return null
        val headers = HashMap<String, String>()
        for (l in lines.drop(1)) {
            val i = l.indexOf(':')
            if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }
        return Req(first[0].uppercase(), first[1], headers)
    }

    private fun handle(sock: Socket, app: Context) {
        val ins = sock.getInputStream()
        val out = sock.getOutputStream()
        val req = readHead(ins) ?: return
        val target = dir(app)

        when {
            req.method == "GET" && (req.path == "/" || req.path.startsWith("/?")) -> {
                respond(out, 200, "text/html; charset=utf-8", pageHtml(target, app))
            }
            req.method == "GET" && req.path.startsWith("/dl/") -> {
                val name = URLDecoder.decode(req.path.removePrefix("/dl/"), "UTF-8")
                val f = File(target, name)
                if (f.canonicalFile.parentFile == target.canonicalFile && f.isFile) {
                    val head = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: application/octet-stream\r\n" +
                        "Content-Disposition: attachment; filename*=UTF-8''${URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")}\r\n" +
                        "Content-Length: ${f.length()}\r\nConnection: close\r\n\r\n"
                    out.write(head.toByteArray(Charsets.ISO_8859_1))
                    f.inputStream().use { it.copyTo(out, 64 * 1024) }
                    out.flush()
                } else {
                    respond(out, 404, "text/plain; charset=utf-8", "not found")
                }
            }
            req.method == "POST" && req.path == "/upload" -> {
                val len = req.headers["content-length"]?.toLongOrNull() ?: 0L
                val ctype = req.headers["content-type"].orEmpty()
                val boundary = ctype.substringAfter("boundary=", "").trim('"')
                if (len <= 0 || len > 512L * 1024 * 1024 || boundary.isEmpty()) {
                    respond(out, 400, "text/plain; charset=utf-8", "bad upload")
                    return
                }
                val body = ByteArray(len.toInt())
                var got = 0
                while (got < body.size) {
                    val n = ins.read(body, got, body.size - got)
                    if (n < 0) break
                    got += n
                }
                val saved = saveMultipart(body.copyOf(got), boundary, target)
                val html = buildString {
                    append("<meta charset='utf-8'><body style='font-family:sans-serif;padding:16px'>")
                    append("<h3>已收到 ${saved.size} 个文件</h3><ul>")
                    saved.forEach { append("<li>${esc(it)}</li>") }
                    append("</ul><a href='/'>返回</a></body>")
                }
                respond(out, 200, "text/html; charset=utf-8", html)
            }
            else -> respond(out, 404, "text/plain; charset=utf-8", "not found")
        }
    }

    private fun saveMultipart(body: ByteArray, boundary: String, target: File): List<String> {
        val saved = ArrayList<String>()
        val delim = ("--" + boundary).toByteArray(Charsets.ISO_8859_1)
        var pos = indexOf(body, delim, 0)
        while (pos >= 0) {
            var p = pos + delim.size
            // 结束标记 "--"
            if (p + 1 < body.size && body[p] == '-'.code.toByte() && body[p + 1] == '-'.code.toByte()) break
            if (p + 1 < body.size && body[p] == 13.toByte() && body[p + 1] == 10.toByte()) p += 2
            val headEnd = indexOf(body, "\r\n\r\n".toByteArray(Charsets.ISO_8859_1), p)
            if (headEnd < 0) break
            val headText = String(body, p, headEnd - p, Charsets.UTF_8)
            val dataStart = headEnd + 4
            val next = indexOf(body, delim, dataStart)
            val dataEnd = if (next < 0) body.size else next - 2  // 去掉 delim 前的 \r\n
            var name = Regex("filename=\"([^\"]*)\"").find(headText)?.groupValues?.get(1).orEmpty()
            if (name.isNotEmpty() && dataEnd >= dataStart) {
                name = name.replace('/', '_').replace('\\', '_').trim()
                if (name.isEmpty() || name == "." || name == "..") name = "file_${System.currentTimeMillis()}"
                var f = File(target, name)
                if (f.exists()) {
                    val base = name.substringBeforeLast('.', name)
                    val ext = name.substringAfterLast('.', "")
                    f = File(target, "${base}_${System.currentTimeMillis() % 100000}" + if (ext.isEmpty()) "" else ".$ext")
                }
                f.outputStream().use { it.write(body, dataStart, dataEnd - dataStart) }
                saved += f.name
            }
            if (next < 0) break
            pos = next
        }
        return saved
    }

    private fun indexOf(data: ByteArray, pat: ByteArray, from: Int): Int {
        if (pat.isEmpty()) return -1
        var i = from
        val last = data.size - pat.size
        outer@ while (i <= last) {
            for (j in pat.indices) if (data[i + j] != pat[j]) { i++; continue@outer }
            return i
        }
        return -1
    }

    private fun respond(out: OutputStream, code: Int, type: String, body: String) {
        val b = body.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 $code ${if (code == 200) "OK" else "ERR"}\r\n" +
            "Content-Type: $type\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(b)
        out.flush()
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun pageHtml(target: File, app: Context): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
        val files = target.listFiles()?.sortedByDescending { it.lastModified() }?.take(200).orEmpty()
        val list = files.joinToString("") { f ->
            val size = when {
                f.length() > 1024 * 1024 -> String.format(Locale.US, "%.1f MB", f.length() / 1048576.0)
                f.length() > 1024 -> String.format(Locale.US, "%.0f KB", f.length() / 1024.0)
                else -> "${f.length()} B"
            }
            "<li><a href='/dl/${URLEncoder.encode(f.name, "UTF-8")}'>${esc(f.name)}</a>" +
                " <span style='color:#888'>${size} · ${fmt.format(Date(f.lastModified()))}</span></li>"
        }
        return buildString {
            append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
            append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
            append("<title>Oime 文件传输</title><style>")
            append("body{font-family:sans-serif;max-width:720px;margin:0 auto;padding:18px;background:#f5f5f5;color:#222}")
            append("h2{margin:8px 0}.card{background:#fff;border-radius:12px;padding:16px;margin:12px 0;box-shadow:0 1px 3px rgba(0,0,0,.12)}")
            append("button{background:#2e7d32;color:#fff;border:0;border-radius:8px;padding:10px 18px;font-size:16px}")
            append("ul{padding-left:18px}li{margin:4px 0}a{color:#1565c0;word-break:break-all}")
            append("#f{width:100%;box-sizing:border-box}input[type=file]{margin:8px 0}")
            append("</style></head><body>")
            append("<h2>📦 Oime 文件传输</h2>")
            append("<div class='card'><form method='post' action='/upload' enctype='multipart/form-data'>")
            append("<input id='f' type='file' name='file' multiple><br>")
            append("<button type='submit'>上传到平板</button></form>")
            append("<p style='color:#666;font-size:13px'>电脑/手机浏览器打开本页，选文件点上传即可；文件存到平板：<br><b>${esc(target.absolutePath)}</b></p></div>")
            append("<div class='card'><b>已收到的文件（${files.size}）</b><ul>$list</ul></div>")
            append("<p style='color:#aaa;font-size:12px'>Oime 输入法内置 · 仅局域网可用 · 退出本页即停止服务</p>")
            append("</body></html>")
        }
    }
}
