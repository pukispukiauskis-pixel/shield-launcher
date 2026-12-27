package com.shieldlauncher.tv.server

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

class WallpaperUploadServerTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun sanitizer_rejectsTraversalAndDisallowedExtensions() {
        assertEquals("sunset_4k.mp4", UploadFilenameSanitizer.sanitize("../evil/sunset_4k.mp4"))
        assertEquals("my bg.jpg", UploadFilenameSanitizer.sanitize("my%20bg.JPG"))
        assertNull(UploadFilenameSanitizer.sanitize("malware.apk"))
        assertNull(UploadFilenameSanitizer.sanitize(".hidden.mp4"))
        assertNull(UploadFilenameSanitizer.sanitize(""))
    }

    @Test
    fun embeddedServer_servesHtmlStreamsUploadListsAndDeletesCleanly() {
        val dir = tempFolder.newFolder("wallpapers")
        val changeCount = AtomicInteger(0)
        val server = WallpaperUploadServer(
            targetDir = dir,
            onWallpapersChanged = { changeCount.incrementAndGet() },
            preferredPort = 0, // Ephemeral port for deterministic test
        )

        val url = server.start()
        assertNotNull(url)
        val port = url!!.substringAfterLast(":").toInt()
        val base = "http://127.0.0.1:$port"

        try {
            // 1. GET / serves upload HTML page
            val homeConn = URL("$base/").openConnection() as HttpURLConnection
            assertEquals(200, homeConn.responseCode)
            val html = homeConn.inputStream.bufferedReader().readText()
            assertTrue(html.contains("Shield Launcher"))
            homeConn.disconnect()

            // 2. POST /upload streams file bytes directly to disk
            val payload = ByteArray(100_000) { idx -> (idx % 251).toByte() }
            val fileName = "beach wave.mp4"
            val uploadConn = (URL("$base/upload?name=${URLEncoder.encode(fileName, "UTF-8")}").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setFixedLengthStreamingMode(payload.size)
            }
            uploadConn.outputStream.use { it.write(payload) }
            assertEquals(200, uploadConn.responseCode)
            uploadConn.disconnect()

            val savedFile = File(dir, "beach wave.mp4")
            assertTrue(savedFile.isFile)
            assertArrayEquals(payload, savedFile.readBytes())
            assertEquals(1, changeCount.get())

            // 3. GET /api/files returns uploaded entry
            val listConn = URL("$base/api/files").openConnection() as HttpURLConnection
            assertEquals(200, listConn.responseCode)
            val json = listConn.inputStream.bufferedReader().readText()
            assertTrue(json.contains("beach wave.mp4"))
            assertTrue(json.contains("Beach Wave"))
            listConn.disconnect()

            // 4. POST /delete removes the uploaded file
            val delConn = (URL("$base/delete?name=${URLEncoder.encode(fileName, "UTF-8")}").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
            }
            assertEquals(200, delConn.responseCode)
            delConn.disconnect()
            assertFalse(savedFile.exists())
            assertEquals(2, changeCount.get())
        } finally {
            server.stop()
        }
    }
}
