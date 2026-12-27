package com.shieldlauncher.tv.server

import com.shieldlauncher.tv.data.WallpaperCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class UploadServerStatus(
    val isRunning: Boolean = false,
    val url: String? = null,
    val statusMessage: String = "Paleidžiamas vietinis serveris…",
    val activeUploadPercent: Int? = null,
)

object UploadFilenameSanitizer {

    private val ALLOWED_EXTENSIONS = setOf("mp4", "jpg", "jpeg", "png")

    fun sanitize(rawName: String?): String? {
        if (rawName.isNullOrBlank()) return null
        val decoded = runCatching {
            URLDecoder.decode(rawName, StandardCharsets.UTF_8.name())
        }.getOrDefault(rawName)

        val leaf = decoded
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
        if (leaf.isEmpty() || leaf.startsWith(".")) return null

        val dotIdx = leaf.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx == leaf.lastIndex) return null

        val ext = leaf.substring(dotIdx + 1).lowercase(Locale.ROOT)
        if (ext !in ALLOWED_EXTENSIONS) return null

        val rawBase = leaf.substring(0, dotIdx)
        val cleanBase = rawBase
            .replace(Regex("""[^A-Za-z0-9 _-]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(64)
            .ifBlank { "wallpaper_${System.currentTimeMillis()}" }

        return "$cleanBase.$ext"
    }
}

/**
 * Lightweight, zero-dependency embedded HTTP server for local LAN wallpaper uploads.
 * - Starts ONLY while the Browser Upload dialog is open and stops immediately on close.
 * - Streams large .mp4 / .jpg / .png uploads directly to disk in 32 KB chunks (O(1) RAM, zero OOM).
 */
class WallpaperUploadServer(
    private val targetDir: File,
    private val onWallpapersChanged: () -> Unit,
    private val preferredPort: Int = 8080,
) {
    private val _status = MutableStateFlow(UploadServerStatus())
    val status: StateFlow<UploadServerStatus> = _status.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null

    fun start(): String? {
        stop()
        if (!targetDir.exists()) targetDir.mkdirs()

        val socket = bindPort(preferredPort) ?: run {
            _status.value = UploadServerStatus(
                isRunning = false,
                statusMessage = "Nepavyko paleisti vietinio serverio",
            )
            return null
        }

        val ip = findLocalIpv4Address() ?: "127.0.0.1"
        val url = "http://$ip:${socket.localPort}"
        serverSocket = socket

        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope

        _status.value = UploadServerStatus(
            isRunning = true,
            url = url,
            statusMessage = "Paruošta įkėlimui (.mp4, .jpg, .png)",
        )

        acceptJob = serverScope.launch {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch { handleClient(client) }
            }
        }
        return url
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope?.cancel()
        scope = null
        _status.value = UploadServerStatus(
            isRunning = false,
            url = null,
            statusMessage = "Serveris sustabdytas",
            activeUploadPercent = null,
        )
    }

    private fun bindPort(startPort: Int): ServerSocket? {
        val candidates = if (startPort > 0) {
            (startPort..(startPort + 10)).toList() + listOf(0)
        } else {
            listOf(0)
        }
        for (port in candidates) {
            val bound = runCatching {
                ServerSocket(port).apply { reuseAddress = true }
            }.getOrNull()
            if (bound != null) return bound
        }
        return null
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 30_000
            val input = BufferedInputStream(client.getInputStream(), BUFFER_SIZE)
            val output = client.getOutputStream()

            val requestLine = readHttpLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.ROOT)
            val rawTarget = parts[1]

            val headers = HashMap<String, String>()
            while (true) {
                val line = readHttpLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                }
            }

            val path = rawTarget.substringBefore('?')
            val query = parseQueryParams(rawTarget.substringAfter('?', ""))

            when {
                method == "GET" && (path == "/" || path == "/index.html") -> {
                    sendResponse(
                        output = output,
                        statusLine = "200 OK",
                        contentType = "text/html; charset=utf-8",
                        body = UPLOAD_PAGE_HTML.toByteArray(StandardCharsets.UTF_8),
                    )
                }

                method == "GET" && path == "/api/files" -> {
                    val json = buildFilesListJson()
                    sendResponse(
                        output = output,
                        statusLine = "200 OK",
                        contentType = "application/json; charset=utf-8",
                        body = json.toByteArray(StandardCharsets.UTF_8),
                    )
                }

                method == "POST" && path == "/upload" -> {
                    handleStreamingUpload(input, output, headers, query)
                }

                (method == "DELETE" && path == "/api/files") ||
                    (method == "POST" && path == "/delete") -> {
                    handleDelete(output, query)
                }

                else -> {
                    sendJsonError(output, "404 Not Found", "Nerasta")
                }
            }
        }
    }

    private fun handleStreamingUpload(
        input: InputStream,
        output: OutputStream,
        headers: Map<String, String>,
        query: Map<String, String>,
    ) {
        val rawName = query["name"] ?: headers["x-file-name"]
        val cleanName = UploadFilenameSanitizer.sanitize(rawName)
        if (cleanName == null) {
            sendJsonError(output, "400 Bad Request", "Leidžiami tik .mp4, .jpg ir .png failai")
            return
        }

        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
        if (contentLength <= 0L) {
            sendJsonError(output, "411 Length Required", "Failas tuščias arba trūksta Content-Length")
            return
        }
        if (contentLength > MAX_UPLOAD_BYTES) {
            sendJsonError(output, "413 Payload Too Large", "Maksimalus failo dydis – 500 MB")
            return
        }

        val tempFile = File(targetDir, ".$cleanName.part")
        val finalFile = File(targetDir, cleanName)
        if (!isInsideTargetDir(finalFile)) {
            sendJsonError(output, "400 Bad Request", "Netinkamas failo pavadinimas")
            return
        }

        updateStatus(
            message = "Įkeliama: $cleanName…",
            percent = 0,
        )

        var received = 0L
        var lastPct = -1
        val success = runCatching {
            FileOutputStream(tempFile).use { fileOut ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (received < contentLength) {
                    val toRead = minOf(buffer.size.toLong(), contentLength - received).toInt()
                    val read = input.read(buffer, 0, toRead)
                    if (read == -1) break
                    fileOut.write(buffer, 0, read)
                    received += read
                    val pct = ((received * 100L) / contentLength).toInt().coerceIn(0, 100)
                    if (pct != lastPct) {
                        lastPct = pct
                        updateStatus(message = "Įkeliama: $cleanName ($pct%)", percent = pct)
                    }
                }
                fileOut.flush()
            }
            if (received != contentLength) {
                error("Incomplete upload ($received / $contentLength)")
            }
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
        }.isSuccess

        if (!success) {
            tempFile.delete()
            updateStatus(message = "Įkėlimas nepavyko: $cleanName", percent = null)
            sendJsonError(output, "500 Internal Server Error", "Nepavyko išsaugoti failo")
            return
        }

        updateStatus(message = "Įkelta: ${WallpaperCatalog.formatDisplayName(cleanName)}", percent = null)
        onWallpapersChanged()

        val resp = JSONObject()
            .put("ok", true)
            .put("fileName", cleanName)
            .put("displayName", WallpaperCatalog.formatDisplayName(cleanName))
            .toString()
        sendResponse(
            output = output,
            statusLine = "200 OK",
            contentType = "application/json; charset=utf-8",
            body = resp.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun handleDelete(output: OutputStream, query: Map<String, String>) {
        val rawName = query["name"]
        val cleanName = UploadFilenameSanitizer.sanitize(rawName)
        if (cleanName == null) {
            sendJsonError(output, "400 Bad Request", "Netinkamas failo pavadinimas")
            return
        }
        val file = File(targetDir, cleanName)
        if (!isInsideTargetDir(file) || !file.isFile) {
            sendJsonError(output, "404 Not Found", "Failas nerastas")
            return
        }
        val deleted = runCatching { file.delete() }.getOrDefault(false)
        if (deleted) {
            updateStatus(message = "Ištrinta: ${WallpaperCatalog.formatDisplayName(cleanName)}", percent = null)
            onWallpapersChanged()
        }
        val resp = JSONObject().put("ok", deleted).toString()
        sendResponse(
            output = output,
            statusLine = if (deleted) "200 OK" else "500 Internal Server Error",
            contentType = "application/json; charset=utf-8",
            body = resp.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun buildFilesListJson(): String {
        val array = JSONArray()
        val files = targetDir.listFiles()
            ?.filter { it.isFile && WallpaperCatalog.isSupportedWallpaperFile(it.name) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }

        for (file in files) {
            array.put(
                JSONObject()
                    .put("name", file.name)
                    .put("displayName", WallpaperCatalog.formatDisplayName(file.name))
                    .put("sizeBytes", file.length())
                    .put("isVideo", WallpaperCatalog.isVideoFile(file.name)),
            )
        }
        return array.toString()
    }

    private fun isInsideTargetDir(file: File): Boolean {
        val base = runCatching { targetDir.canonicalPath }.getOrNull() ?: return false
        val target = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return target.startsWith(base + File.separator)
    }

    private fun updateStatus(message: String, percent: Int?) {
        _status.value = _status.value.copy(
            statusMessage = message,
            activeUploadPercent = percent,
        )
    }

    private fun readHttpLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(StandardCharsets.UTF_8.name())
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.UTF_8)
            }
            if (out.size() > 8192) return null
            out.write(b)
            prev = b
        }
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = pair.substring(0, eq)
                val v = pair.substring(eq + 1)
                map[k] = v
            }
        }
        return map
    }

    private fun sendJsonError(output: OutputStream, statusLine: String, message: String) {
        val body = JSONObject()
            .put("ok", false)
            .put("error", message)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        sendResponse(output, statusLine, "application/json; charset=utf-8", body)
    }

    private fun sendResponse(
        output: OutputStream,
        statusLine: String,
        contentType: String,
        body: ByteArray,
    ) {
        val header = buildString {
            append("HTTP/1.1 $statusLine\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        output.write(body)
        output.flush()
    }

    companion object {
        private const val BUFFER_SIZE = 32 * 1024
        private const val MAX_UPLOAD_BYTES = 500L * 1024L * 1024L // 500 MB cap

        fun findLocalIpv4Address(): String? {
            val candidates = mutableListOf<Pair<Int, String>>()
            runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                for (iface in interfaces.toList()) {
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val name = iface.name.lowercase(Locale.ROOT)
                    val priority = when {
                        name.startsWith("eth") -> 0
                        name.startsWith("wlan") || name.startsWith("en") -> 1
                        else -> 2
                    }
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            candidates.add(priority to (addr.hostAddress ?: continue))
                        }
                    }
                }
            }
            return candidates.minByOrNull { it.first }?.second
        }

        private val UPLOAD_PAGE_HTML = """
            <!doctype html>
            <html lang="lt">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>Shield Launcher · Fonų įkėlimas</title>
              <style>
                :root { color-scheme: dark; }
                * { box-sizing: border-box; }
                body {
                  margin: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                  background: #07080d; color: #f4f2ee; min-height: 100vh;
                  display: flex; justify-content: center; padding: 28px 16px;
                }
                .card {
                  width: 100%; max-width: 560px; background: #12141c;
                  border: 1px solid rgba(255,255,255,0.12); border-radius: 20px; padding: 26px;
                  box-shadow: 0 24px 60px rgba(0,0,0,0.55);
                }
                h1 { margin: 0 0 6px; font-size: 22px; font-weight: 600; }
                .sub { margin: 0 0 22px; color: #a7a198; font-size: 13px; }
                .drop {
                  border: 2px dashed rgba(255,140,36,0.55); border-radius: 16px;
                  background: rgba(255,140,36,0.06); padding: 34px 18px; text-align: center;
                  cursor: pointer; transition: 0.18s ease;
                }
                .drop.over { background: rgba(255,140,36,0.16); border-color: #ff8c24; }
                .drop strong { display: block; font-size: 15px; margin-bottom: 6px; color: #ffd88a; }
                .drop span { font-size: 12px; color: #b7b1a8; }
                input[type=file] { display: none; }
                .progress-wrap {
                  margin-top: 16px; display: none; background: rgba(255,255,255,0.06);
                  border-radius: 10px; overflow: hidden; height: 10px;
                }
                .progress-bar { height: 100%; width: 0%; background: #ff8c24; transition: width 0.12s; }
                .status { margin-top: 12px; font-size: 13px; color: #ffd88a; min-height: 18px; }
                h2 { margin: 26px 0 12px; font-size: 14px; color: #c7c1b8; font-weight: 600; }
                .list { display: flex; flex-direction: column; gap: 8px; }
                .item {
                  display: flex; align-items: center; justify-content: space-between; gap: 12px;
                  background: rgba(255,255,255,0.05); border: 1px solid rgba(255,255,255,0.08);
                  border-radius: 12px; padding: 11px 14px;
                }
                .meta { min-width: 0; }
                .name { font-size: 14px; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
                .info { font-size: 11px; color: #9c968d; margin-top: 2px; }
                .del {
                  background: rgba(239,68,68,0.18); color: #fca5a5; border: 1px solid rgba(239,68,68,0.38);
                  border-radius: 8px; padding: 6px 12px; font-size: 12px; cursor: pointer; flex-shrink: 0;
                }
                .del:hover { background: rgba(239,68,68,0.34); }
                .empty { color: #8c867e; font-size: 13px; }
              </style>
            </head>
            <body>
              <div class="card">
                <h1>Shield Launcher · Fonai</h1>
                <p class="sub">Įkelkite 4K vaizdo įrašą (.mp4) arba paveikslėlį (.jpg, .png) tiesiai į Nvidia Shield Pro.</p>
                <div id="drop" class="drop">
                  <strong>Pasirinkite arba nutempkite failą čia</strong>
                  <span>Palaikoma: .mp4, .jpg, .png (tiesioginis srautinis įkėlimas)</span>
                  <input id="fileInput" type="file" accept=".mp4,.jpg,.jpeg,.png,video/mp4,image/jpeg,image/png" />
                </div>
                <div id="pwrap" class="progress-wrap"><div id="pbar" class="progress-bar"></div></div>
                <div id="status" class="status"></div>
                <h2>Įkelti fonai</h2>
                <div id="list" class="list"><div class="empty">Kraunama…</div></div>
              </div>
              <script>
                const drop = document.getElementById('drop');
                const input = document.getElementById('fileInput');
                const pwrap = document.getElementById('pwrap');
                const pbar = document.getElementById('pbar');
                const statusEl = document.getElementById('status');
                const listEl = document.getElementById('list');

                drop.onclick = () => input.click();
                drop.ondragover = (e) => { e.preventDefault(); drop.classList.add('over'); };
                drop.ondragleave = () => drop.classList.remove('over');
                drop.ondrop = (e) => {
                  e.preventDefault(); drop.classList.remove('over');
                  if (e.dataTransfer.files && e.dataTransfer.files[0]) uploadFile(e.dataTransfer.files[0]);
                };
                input.onchange = () => { if (input.files && input.files[0]) uploadFile(input.files[0]); input.value = ''; };

                function formatBytes(b) {
                  if (b >= 1048576) return (b / 1048576).toFixed(1) + ' MB';
                  if (b >= 1024) return (b / 1024).toFixed(0) + ' KB';
                  return b + ' B';
                }

                function uploadFile(file) {
                  pwrap.style.display = 'block';
                  pbar.style.width = '0%';
                  statusEl.textContent = 'Įkeliama: ' + file.name + '…';

                  const xhr = new XMLHttpRequest();
                  xhr.open('POST', '/upload?name=' + encodeURIComponent(file.name), true);
                  xhr.upload.onprogress = (e) => {
                    if (e.lengthComputable) {
                      const pct = Math.round((e.loaded / e.total) * 100);
                      pbar.style.width = pct + '%';
                      statusEl.textContent = 'Įkeliama: ' + file.name + ' (' + pct + '%)';
                    }
                  };
                  xhr.onload = () => {
                    if (xhr.status >= 200 && xhr.status < 300) {
                      pbar.style.width = '100%';
                      statusEl.textContent = 'Sėkmingai įkelta: ' + file.name;
                      loadList();
                    } else {
                      let msg = 'Įkėlimo klaida';
                      try { msg = JSON.parse(xhr.responseText).error || msg; } catch (_) {}
                      statusEl.textContent = msg;
                    }
                  };
                  xhr.onerror = () => { statusEl.textContent = 'Ryšio klaida įkeliant failą.'; };
                  xhr.send(file);
                }

                async function deleteFile(name) {
                  const res = await fetch('/delete?name=' + encodeURIComponent(name), { method: 'POST' });
                  if (res.ok) {
                    statusEl.textContent = 'Ištrinta: ' + name;
                    loadList();
                  }
                }

                async function loadList() {
                  try {
                    const res = await fetch('/api/files');
                    const files = await res.json();
                    if (!files.length) {
                      listEl.innerHTML = '<div class="empty">Kol kas nėra įkeltų pasirinktinių fonų.</div>';
                      return;
                    }
                    listEl.innerHTML = '';
                    files.forEach((f) => {
                      const row = document.createElement('div');
                      row.className = 'item';
                      const meta = document.createElement('div');
                      meta.className = 'meta';
                      meta.innerHTML = '<div class="name"></div><div class="info"></div>';
                      meta.querySelector('.name').textContent = f.displayName;
                      meta.querySelector('.info').textContent = (f.isVideo ? 'MP4 vaizdo įrašas' : 'Paveikslėlis') + ' · ' + formatBytes(f.sizeBytes);
                      const btn = document.createElement('button');
                      btn.className = 'del';
                      btn.textContent = 'Ištrinti';
                      btn.onclick = () => deleteFile(f.name);
                      row.appendChild(meta);
                      row.appendChild(btn);
                      listEl.appendChild(row);
                    });
                  } catch (_) {
                    listEl.innerHTML = '<div class="empty">Nepavyko gauti sąrašo.</div>';
                  }
                }
                loadList();
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}
