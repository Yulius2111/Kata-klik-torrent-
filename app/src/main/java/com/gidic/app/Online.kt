package com.gidic.app

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Klien OpenSubtitles REST API (opensubtitles.com). Hanya subtitle bahasa Inggris. */
object OpenSubs {
    private const val UA = "KataKlik v5.0"
    private const val DEFAULT_HOST = "api.opensubtitles.com"

    data class Creds(val key: String, val user: String, val pass: String)
    class Hit(
        val fileId: Long,
        val release: String,
        val downloads: Int,
        val hashMatch: Boolean,
        val machine: Boolean
    )
    data class Guess(val title: String, val season: Int?, val episode: Int?, val year: Int?)

    @Volatile private var token: String? = null
    @Volatile private var host: String = DEFAULT_HOST

    fun creds(ctx: Context): Creds {
        val p = ctx.getSharedPreferences("kataklik", Context.MODE_PRIVATE)
        return Creds(p.getString("os_key", "") ?: "", p.getString("os_user", "") ?: "", p.getString("os_pass", "") ?: "")
    }

    fun logout() { token = null; host = DEFAULT_HOST }

    private fun errorMsg(code: Int, text: String): String {
        val m = try { JSONObject(text).optString("message") } catch (_: Exception) { "" }
        return when (code) {
            401, 403 -> "API key atau login ditolak. Cek menu Akun."
            406 -> "Kuota unduhan hari ini habis."
            429 -> "Terlalu banyak permintaan, coba lagi sebentar."
            else -> m.ifEmpty { "Error server ($code)." }
        }
    }

    private fun request(method: String, url: String, c: Creds, body: String?): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = 25000
            conn.setRequestProperty("Api-Key", c.key)
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "application/json")
            token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return code to text
        } finally { conn.disconnect() }
    }

    /** Login opsional. Mengembalikan pesan error, atau null bila berhasil. */
    fun login(c: Creds): String? {
        return try {
            val body = JSONObject().put("username", c.user).put("password", c.pass).toString()
            val (code, text) = request("POST", "https://$DEFAULT_HOST/api/v1/login", c, body)
            if (code == 200) {
                val j = JSONObject(text)
                token = j.optString("token").ifEmpty { null }
                host = j.optString("base_url").ifEmpty { DEFAULT_HOST }
                null
            } else if (code == 401 || code == 403) "Username/password salah atau API key ditolak."
            else errorMsg(code, text)
        } catch (e: Exception) { "Tidak bisa terhubung ke OpenSubtitles." }
    }

    private fun ensureLogin(c: Creds) {
        if (token == null && c.user.isNotBlank() && c.pass.isNotBlank()) login(c)
    }

    fun guess(fileName: String): Guess {
        val s = fileName.substringBeforeLast('.').replace(Regex("[._]"), " ")
        var cut = s.length
        var season: Int? = null
        var episode: Int? = null
        var year: Int? = null
        val ep = Regex("(?i)\\bS(\\d{1,2})\\s?E(\\d{1,3})\\b").find(s)
        if (ep != null) {
            season = ep.groupValues[1].toInt(); episode = ep.groupValues[2].toInt(); cut = minOf(cut, ep.range.first)
        } else {
            val y = Regex("\\b(19|20)\\d{2}\\b").findAll(s).firstOrNull { it.range.first > 0 }
            if (y != null) { year = y.value.toInt(); cut = minOf(cut, y.range.first) }
        }
        val tag = Regex("(?i)\\b(480p|576p|720p|1080p|2160p|4k|bluray|brrip|bdrip|web-?dl|webrip|hdtv|x264|x265|hevc|h264|dvdrip)\\b").find(s)
        if (tag != null) cut = minOf(cut, tag.range.first)
        var title = s.substring(0, cut).replace(Regex("[()\\[\\]-]"), " ").replace(Regex("\\s+"), " ").trim()
        if (title.isEmpty()) title = s.trim()
        return Guess(title, season, episode, year)
    }

    /** OpenSubtitles moviehash: ukuran file + jumlah 64-bit dari 64KB awal & akhir. */
    private fun movieHash(ctx: Context, uri: Uri): String? {
        ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val ch = FileInputStream(pfd.fileDescriptor).channel
            val size = ch.size()
            val chunk = 65536
            if (size < chunk * 2L) return null
            var hash = size
            val buf = ByteBuffer.allocate(chunk).order(ByteOrder.LITTLE_ENDIAN)
            for (pos in longArrayOf(0L, size - chunk)) {
                buf.clear()
                ch.position(pos)
                while (buf.hasRemaining()) { if (ch.read(buf) < 0) break }
                buf.flip()
                val lb = buf.asLongBuffer()
                while (lb.hasRemaining()) hash += lb.get()
            }
            return "%016x".format(hash)
        }
        return null
    }

    private fun urlFor(params: List<Pair<String, String>>): String =
        "https://$host/api/v1/subtitles?" + params.sortedBy { it.first }
            .joinToString("&") { "${it.first}=" + URLEncoder.encode(it.second, "UTF-8").replace("+", "%20") }

    private fun parse(text: String, fromHash: Boolean): List<Hit> {
        val out = ArrayList<Hit>()
        val data = JSONObject(text).optJSONArray("data") ?: return out
        for (i in 0 until data.length()) {
            val a = data.getJSONObject(i).optJSONObject("attributes") ?: continue
            val files = a.optJSONArray("files") ?: continue
            if (files.length() == 0) continue
            val f = files.getJSONObject(0)
            val id = f.optLong("file_id", -1L)
            if (id < 0) continue
            out.add(
                Hit(
                    fileId = id,
                    release = a.optString("release").ifEmpty { f.optString("file_name") }.ifEmpty { "Subtitle #$id" },
                    downloads = a.optInt("download_count"),
                    hashMatch = fromHash && a.optBoolean("moviehash_match", true) || a.optBoolean("moviehash_match", false),
                    machine = a.optBoolean("ai_translated", false) || a.optBoolean("machine_translated", false)
                )
            )
        }
        return out
    }

    /** Cari subtitle English: lewat hash file (paling cocok) lalu lewat nama file. Tidak memakai kuota unduhan. */
    fun searchFor(ctx: Context, v: VideoItem, c: Creds): List<Hit> {
        ensureLogin(c)
        val out = LinkedHashMap<Long, Hit>()
        val hash = try { movieHash(ctx, v.uri) } catch (_: Exception) { null }
        if (hash != null) {
            try {
                val (code, text) = request("GET", urlFor(listOf("languages" to "en", "moviehash" to hash)), c, null)
                if (code == 200) parse(text, true).forEach { out[it.fileId] = it }
                else if (code == 401 || code == 403) throw Exception(errorMsg(code, text))
            } catch (e: Exception) { if (e.message?.startsWith("API key") == true) throw e }
        }
        val g = guess(v.name)
        val p = arrayListOf("languages" to "en", "query" to g.title.lowercase())
        g.season?.let { p.add("season_number" to it.toString()) }
        g.episode?.let { p.add("episode_number" to it.toString()) }
        g.year?.let { p.add("year" to it.toString()) }
        val (code, text) = request("GET", urlFor(p), c, null)
        if (code != 200) throw Exception(errorMsg(code, text))
        parse(text, false).forEach { if (!out.containsKey(it.fileId)) out[it.fileId] = it }
        return out.values.sortedWith(compareByDescending<Hit> { it.hashMatch }.thenByDescending { it.downloads })
    }

    /** Unduh isi subtitle (srt). Memakai 1 kuota unduhan. */
    fun download(c: Creds, fileId: Long): ByteArray {
        ensureLogin(c)
        val body = JSONObject().put("file_id", fileId).put("sub_format", "srt").toString()
        val (code, text) = request("POST", "https://$host/api/v1/download", c, body)
        if (code == 401) token = null
        if (code != 200) throw Exception(errorMsg(code, text))
        val link = JSONObject(text).optString("link")
        if (link.isEmpty()) throw Exception("Server tidak memberi link unduhan.")
        val conn = URL(link).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15000
            conn.readTimeout = 25000
            conn.setRequestProperty("User-Agent", UA)
            if (conn.responseCode !in 200..299) throw Exception("Gagal mengunduh file subtitle (${conn.responseCode}).")
            return conn.inputStream.use { it.readBytes() }
        } finally { conn.disconnect() }
    }
}

// ======================= Dialog akun / login =======================

@Composable
private fun AccountDialog(onClose: (changed: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("kataklik", Context.MODE_PRIVATE) }
    var key by remember { mutableStateOf(prefs.getString("os_key", "") ?: "") }
    var user by remember { mutableStateOf(prefs.getString("os_user", "") ?: "") }
    var pass by remember { mutableStateOf(prefs.getString("os_pass", "") ?: "") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = { if (!busy) onClose(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.88f).widthIn(max = 520.dp).heightIn(max = 340.dp)
                .clip(RoundedCornerShape(26.dp)).background(Color(0xFF26282E))
                .verticalScroll(rememberScrollState()).padding(20.dp)
        ) {
            Text("Akun OpenSubtitles", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(
                "API key gratis dibuat di opensubtitles.com/consumers. Login (opsional) menaikkan kuota unduhan harian.",
                color = Muted, fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(key, { key = it }, label = { Text("API key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(user, { user = it }, label = { Text("Username (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                pass, { pass = it }, label = { Text("Password (opsional)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { if (!busy) onClose(false) }) { Text("Batal", color = Color.White) }
                TextButton(onClick = {
                    if (busy) return@TextButton
                    busy = true
                    prefs.edit().putString("os_key", key.trim()).putString("os_user", user.trim()).putString("os_pass", pass).apply()
                    OpenSubs.logout()
                    scope.launch {
                        if (key.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) {
                            val err = withContext(Dispatchers.IO) { OpenSubs.login(OpenSubs.Creds(key.trim(), user.trim(), pass)) }
                            Toast.makeText(ctx, err ?: "Login berhasil", Toast.LENGTH_LONG).show()
                        }
                        busy = false
                        onClose(true)
                    }
                }) { Text(if (busy) "Menyimpan…" else "Simpan", color = Accent) }
            }
        }
    }
}

// ======================= Dialog daftar subtitle online =======================

@Composable
fun OnlineSubtitleDialog(video: VideoItem, onBack: () -> Unit, onDownloaded: (ByteArray) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var hits by remember { mutableStateOf<List<OpenSubs.Hit>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAccount by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableLongStateOf(-1L) }
    val g = remember(video.id) { OpenSubs.guess(video.name) }
    val account = remember(reload) { OpenSubs.creds(ctx) }

    LaunchedEffect(video.id, reload) {
        val c = OpenSubs.creds(ctx)
        hits = emptyList()
        if (c.key.isBlank()) {
            error = "Isi API key OpenSubtitles dulu lewat tombol Akun."
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        try {
            hits = withContext(Dispatchers.IO) { OpenSubs.searchFor(ctx, video, c) }
            if (hits.isEmpty()) error = "Subtitle bahasa Inggris tidak ditemukan."
        } catch (e: Exception) {
            error = e.message ?: "Gagal mencari. Cek koneksi internet."
        }
        loading = false
    }

    val epText = if (g.season != null && g.episode != null) " S%02dE%02d".format(g.season, g.episode) else g.year?.let { " ($it)" } ?: ""
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.88f).widthIn(max = 520.dp).fillMaxHeight(0.9f)
                .clip(RoundedCornerShape(26.dp)).background(Color(0xFF26282E))
        ) {
            Text(
                "Cari subtitle online", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)
            )
            Text(
                "English · ${g.title}$epText", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            )
            Text(
                if (account.user.isNotBlank()) "Login: ${account.user}" else "Tanpa login (kuota unduhan kecil)",
                color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp)
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x22FFFFFF)))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        error?.let {
                            Text(it, color = Color(0xFFE88F8F), fontSize = 14.sp, modifier = Modifier.padding(20.dp))
                        }
                        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                            items(hits, key = { it.fileId }) { h ->
                                Column(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            if (downloading < 0) {
                                                downloading = h.fileId
                                                error = null
                                                scope.launch {
                                                    try {
                                                        val bytes = withContext(Dispatchers.IO) { OpenSubs.download(OpenSubs.creds(ctx), h.fileId) }
                                                        downloading = -1L
                                                        onDownloaded(bytes)
                                                    } catch (e: Exception) {
                                                        downloading = -1L
                                                        error = e.message ?: "Gagal mengunduh."
                                                    }
                                                }
                                            }
                                        }
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                ) {
                                    Text(h.release, color = Color.White, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val info = buildList {
                                        if (h.hashMatch) add("Cocok dengan file video")
                                        add("${h.downloads} unduhan")
                                        if (h.machine) add("terjemahan mesin")
                                    }.joinToString(" · ")
                                    Text(info, color = if (h.hashMatch) Accent else Muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                if (downloading >= 0) {
                    Box(Modifier.fillMaxSize().background(Color(0xAA26282E)), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x22FFFFFF)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showAccount = true }) { Text("Akun", color = Color.White) }
                TextButton(onClick = onBack) { Text("Kembali", color = Accent) }
            }
        }
    }
    if (showAccount) AccountDialog { changed -> showAccount = false; if (changed) reload++ }
}
