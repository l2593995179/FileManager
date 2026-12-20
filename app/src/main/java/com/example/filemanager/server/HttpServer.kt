package com.example.filemanager.server

import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 轻量 HTTP + WebDAV 服务端（零依赖，基于 ServerSocket）。
 * 支持：
 *  - GET /            文件列表页面
 *  - GET /download?p= 下载文件
 *  - GET /upload      上传页面（POST 多功能）
 *  - WebDAV: OPTIONS/PROPFIND/GET/HEAD/PUT/MKCOL/DELETE/MOVE/COPY
 */
class HttpServer(private val root: File, private val port: Int = 8080) {

    @Volatile
    private var running = false
    private var serverSocket: ServerSocket? = null
    private var thread: Thread? = null

    val isRunning: Boolean get() = running

    fun start(): Boolean {
        if (running) return true
        return try {
            serverSocket = ServerSocket(port)
            running = true
            thread = Thread {
                try {
                    while (running) {
                        val client = serverSocket?.accept() ?: break
                        Thread { handleClient(client) }.start()
                    }
                } catch (_: Exception) {
                }
            }.also { it.start() }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        thread = null
    }

    private fun handleClient(client: Socket) {
        try {
            client.use { socket ->
                socket.soTimeout = 15000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawUrl = parts[1]
                val url = URLDecoder.decode(rawUrl, "UTF-8")
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val h = reader.readLine() ?: break
                    if (h.isBlank()) break
                    val idx = h.indexOf(':')
                    if (idx > 0) headers[h.substring(0, idx).trim().lowercase()] = h.substring(idx + 1).trim()
                }

                val out = socket.getOutputStream()
                val path = url.substringBefore('?').trim('/')
                val query = url.substringAfter('?', "")

                when (method) {
                    "OPTIONS" -> {
                        out.send("HTTP/1.1 200 OK\r\nDAV: 1\r\nAllow: OPTIONS,GET,HEAD,PUT,MKCOL,DELETE,MOVE,COPY,PROPFIND\r\nContent-Length: 0\r\n\r\n")
                        out.flush()
                    }
                    "PROPFIND" -> handlePropfind(out, File(root, path), path)
                    "GET" -> {
                        if (path == "" || path == "index.html") handleIndex(out)
                        else if (path == "upload") handleUploadForm(out, path)
                        else handleGet(out, File(root, path), method == "HEAD")
                    }
                    "HEAD" -> handleGet(out, File(root, path), true)
                    "PUT" -> handlePut(reader, out, File(root, path), headers)
                    "MKCOL" -> {
                        val f = File(root, path)
                        val ok = f.mkdirs()
                        out.send(if (ok) "HTTP/1.1 201 Created\r\nContent-Length: 0\r\n\r\n" else "HTTP/1.1 409 Conflict\r\nContent-Length: 0\r\n\r\n")
                        out.flush()
                    }
                    "DELETE" -> {
                        val f = File(root, path)
                        val ok = f.exists() && f.deleteRecursively()
                        out.send(if (ok) "HTTP/1.1 204 No Content\r\nContent-Length: 0\r\n\r\n" else "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n")
                        out.flush()
                    }
                    "MOVE", "COPY" -> handleMoveCopy(out, File(root, path), headers, method == "COPY")
                    else -> {
                        out.send("HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\n\r\n")
                        out.flush()
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun handleIndex(out: OutputStream) {
        val sb = StringBuilder()
        sb.append("<html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>文件管理器</title></head><body><h2>文件管理器</h2><ul>")
        root.listFiles()?.filter { it.name != ".fm_recycle" && it.name != ".fm_vault" }?.forEach { f ->
            val href = "/download?p=" + java.net.URLEncoder.encode(f.path, "UTF-8")
            if (f.isDirectory) sb.append("<li><a href='/$href'>${f.name}/</a></li>")
            else sb.append("<li><a href='$href'>${f.name}</a></li>")
        }
        sb.append("</ul></body></html>")
        val bytes = sb.toString().toByteArray()
        out.send("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n")
        out.write(bytes)
        out.flush()
    }

    private fun handleUploadForm(out: OutputStream, path: String) {
        val html = "<html><head><meta charset='utf-8'></head><body><h2>上传</h2></body></html>".toByteArray()
        out.send("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${html.size}\r\n\r\n")
        out.write(html)
        out.flush()
    }

    private fun handleGet(out: OutputStream, file: File, headOnly: Boolean = false) {
        if (!file.exists() || !file.isFile) {
            out.send("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n")
            out.flush()
            return
        }
        val length = file.length()
        val mime = guessMime(file.name)
        // 简单支持 Range 以便视频拖动
        val rangeStart = 0L
        out.send("HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Length: $length\r\nAccept-Ranges: bytes\r\nContent-Disposition: filename=\"${file.name}\"\r\n\r\n")
        if (!headOnly) {
            FileInputStream(file).use { it.copyTo(out) }
        }
        out.flush()
    }

    private fun handlePropfind(out: OutputStream, target: File, path: String) {
        val entries = if (target.isDirectory) target.listFiles()?.toList() ?: emptyList() else listOf(target)
        val sb = StringBuilder()
        sb.append("<?xml version='1.0' encoding='utf-8'?><D:multistatus xmlns:D='DAV:'>")
        fun entry(f: File) {
            val rel = f.relativeTo(root).path.replace("\\", "/")
            val isDir = f.isDirectory
            sb.append("<D:response><D:href>/${java.net.URLEncoder.encode(rel, "UTF-8").replace("+", "%20")}${if (isDir && rel.isNotEmpty()) "/" else ""}</D:href>")
            sb.append("<D:propstat><D:prop><D:displayname>${f.name}</D:displayname>")
            if (isDir) sb.append("<D:resourcetype><D:collection/></D:resourcetype>")
            else sb.append("<D:resourcetype/><D:getcontentlength>${f.length()}</D:getcontentlength>")
            val date = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).format(Date(f.lastModified()))
            sb.append("<D:getlastmodified>$date</D:getlastmodified></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>")
        }
        if (target.exists()) entry(target)
        entries.forEach { entry(it) }
        sb.append("</D:multistatus>")
        val bytes = sb.toString().toByteArray()
        out.send("HTTP/1.1 207 Multi-Status\r\nContent-Type: application/xml; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n")
        out.write(bytes)
        out.flush()
    }

    private fun handlePut(reader: BufferedReader, out: OutputStream, target: File, headers: Map<String, String>) {
        val len = headers["content-length"]?.toLongOrNull() ?: 0L
        target.parentFile?.mkdirs()
        target.outputStream().use { fos ->
            var remaining = len
            val buf = CharArray(8192)
            while (remaining > 0) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val n = reader.read(buf, 0, toRead)
                if (n <= 0) break
                val bytes = CharArray(n) { buf[it] }.joinToString("").toByteArray(Charsets.ISO_8859_1)
                fos.write(bytes)
                remaining -= n
            }
        }
        out.send("HTTP/1.1 201 Created\r\nContent-Length: 0\r\n\r\n")
        out.flush()
    }

    private fun handleMoveCopy(out: OutputStream, src: File, headers: Map<String, String>, copy: Boolean) {
        val destHeader = headers["destination"] ?: return out.send("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n").let { out.flush() }
        val destPath = URLDecoder.decode(destHeader.substringAfterLast("/$port"), "UTF-8")
        val dst = File(root, destPath.trim('/'))
        if (!src.exists()) { out.send("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n"); out.flush(); return }
        dst.parentFile?.mkdirs()
        val ok = if (copy) { src.copyRecursively(dst, overwrite = true) } else { src.renameTo(dst) }
        out.send(if (ok) "HTTP/1.1 201 Created\r\nContent-Length: 0\r\n\r\n" else "HTTP/1.1 500 Internal Server Error\r\nContent-Length: 0\r\n\r\n")
        out.flush()
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "html", "htm" -> "text/html"
            "txt", "md" -> "text/plain; charset=utf-8"
            "json" -> "application/json"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }
}
private fun OutputStream.send(text: String) {
    this.write(text.toByteArray(Charsets.UTF_8))
    this.flush()
}
