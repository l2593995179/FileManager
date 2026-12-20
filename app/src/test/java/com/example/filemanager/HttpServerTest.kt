package com.example.filemanager

import com.example.filemanager.server.HttpServer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL

class HttpServerTest {

    private var server: HttpServer? = null
    private val port = 18089

    @After
    fun tearDown() {
        server?.stop()
    }

    private fun readAll(socket: Socket): String {
        socket.soTimeout = 3000
        val bytes = socket.getInputStream().readBytes()
        return String(bytes, Charsets.UTF_8)
    }

    @Test
    fun indexAndDownloadWork() {
        val dir = File(System.getProperty("java.io.tmpdir"), "fm_http_${System.currentTimeMillis()}").apply { mkdirs() }
        File(dir, "hello.txt").writeText("hi there")
        val s = HttpServer(dir, port)
        server = s
        assertTrue(s.start())

        val conn = URL("http://127.0.0.1:$port/hello.txt").openConnection() as HttpURLConnection
        conn.connectTimeout = 3000
        conn.readTimeout = 3000
        assertTrue(conn.responseCode == 200)
        assertTrue(conn.inputStream.bufferedReader().readText() == "hi there")

        val index = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
        assertTrue(index.responseCode == 200)
        assertTrue(index.inputStream.bufferedReader().readText().contains("hello.txt"))
    }

    @Test
    fun webdavPropfindReturnsMultiStatus() {
        val dir = File(System.getProperty("java.io.tmpdir"), "fm_dav_${System.currentTimeMillis()}").apply { mkdirs() }
        File(dir, "a.txt").writeText("abc")
        val s = HttpServer(dir, port + 1)
        server = s
        assertTrue(s.start())

        Socket("127.0.0.1", port + 1).use { sock ->
            val req = "PROPFIND / HTTP/1.1\r\nHost: 127.0.0.1\r\nDepth: 1\r\nConnection: close\r\n\r\n"
            sock.getOutputStream().write(req.toByteArray())
            sock.getOutputStream().flush()
            val resp = readAll(sock)
            assertTrue(resp.contains("207 Multi-Status"))
            assertTrue(resp.contains("a.txt"))
            assertTrue(resp.contains("multistatus"))
        }
    }
}
