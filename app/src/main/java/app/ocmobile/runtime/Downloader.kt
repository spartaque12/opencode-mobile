package app.ocmobile.runtime

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Download with progress and a sha256 check. Writes to .part and renames when done. A connection that drops goes on
 * from the byte it stopped at, a few times by itself and also on the next try: on a weak network the hundred
 * megabytes of Ubuntu and OpenCode started over each time and never arrived.
 */
object Downloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Pause before a retry, times its number. */
    internal var pause = 1_500L

    fun fetch(url: String, dest: File, sha256: String?, onProgress: (done: Long, total: Long) -> Unit) {
        dest.parentFile?.mkdirs()
        if (dest.exists() && (sha256 == null || sha256Of(dest) == sha256)) {
            onProgress(dest.length(), dest.length()); return
        }
        val part = File(dest.path + ".part")
        // what the piece on the disk was cut from: another version under the same name must not be glued to it
        val from = File(dest.path + ".from")
        if (part.exists() && runCatching { from.readText() }.getOrNull() != url) part.delete()
        from.writeText(url)
        var tries = 0
        while (true) {
            val had = part.length()
            try { pull(url, part, onProgress); break } catch (e: IOException) {
                if (part.length() > had) tries = 0
                if (++tries > 4) throw e
                Thread.sleep(pause * tries)
            }
        }
        val got = if (sha256 != null) sha256Of(part) else null
        if (got != sha256) {
            part.delete()
            error("Checksum mismatch for ${dest.name}: $got")
        }
        dest.delete()
        if (!part.renameTo(dest)) error("Could not rename ${part.name}")
        from.delete()
        onProgress(dest.length(), dest.length())
    }

    /** One connection: adds to [part] what it doesn't have yet. */
    private fun pull(url: String, part: File, onProgress: (done: Long, total: Long) -> Unit) {
        val have = part.length()
        val req = Request.Builder().url(url).header("User-Agent", "opencode-mobile").apply { if (have > 0) header("Range", "bytes=$have-") }.build() // i18n-ignore
        client.newCall(req).execute().use { r ->
            // nothing left to send: the piece is the whole file already, the checksum tells
            if (r.code == 416 && have > 0 && r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() == have) return
            if (r.code == 416) { part.delete(); throw IOException("Download $url: starting over") } // i18n-ignore
            if (r.code >= 500) throw IOException("Download $url: HTTP ${r.code}")
            if (!r.isSuccessful) error("Download $url: HTTP ${r.code}")
            val start = if (r.code == 206) have else 0L
            val body = r.body
            val total = body.contentLength().let { if (it >= 0) start + it else -1L }
            var done = start
            var last = start
            FileOutputStream(part, start > 0).buffered(1 shl 16).use { out ->
                val buf = ByteArray(1 shl 16)
                val src = body.byteStream()
                while (true) {
                    val n = src.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (done - last > 128 * 1024) { last = done; onProgress(done, total) }
                }
            }
        }
    }

    fun sha256Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered(1 shl 16).use { i ->
            val buf = ByteArray(1 shl 16)
            while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun getText(url: String): String =
        client.newCall(Request.Builder().url(url).header("User-Agent", "opencode-mobile").build()).execute().use {
            if (!it.isSuccessful) error("GET $url: HTTP ${it.code}")
            it.body.string()
        }
}
