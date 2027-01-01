package almost.ears

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.GZIPInputStream

/** One file of tinyasr: its name is the codes of its languages, [mb] is what it takes to download. */
class Pack(val name: String, val mb: Int) {
    val codes = name.split('-')
}

/** The languages tinyasr knows, which of them are on the device, and getting them. Shared by the phone and the computer. */
class Packs(private val dir: File) {
    val vad get() = File(dir, "silero_vad.onnx")
    fun file(p: Pack) = File(dir, "${p.name}.tzf")
    fun here(p: Pack) = file(p).isFile && vad.isFile
    fun installed(): List<Pack> = ALL.filter { here(it) }
    fun find(code: String): Pack? = installed().firstOrNull { code in it.codes }
    fun remove(p: Pack) { file(p).delete() }

    /** The file to get for [code]: one that also knows [also], the other language of the person, when there is such. */
    fun best(code: String, also: String): Pack? = ALL.filter { code in it.codes }.let { l -> l.firstOrNull { also in it.codes } ?: l.firstOrNull { it.codes.size < 5 } ?: l.firstOrNull() }

    /** Blocking. [progress] is 0 to 1; a broken connection goes on from where it stopped. */
    fun get(p: Pack, progress: (Float) -> Unit, stop: () -> Boolean) {
        dir.mkdirs()
        if (!vad.isFile) fetch("silero_vad.onnx", vad, { progress(it * 0.05f) }, stop)
        if (!file(p).isFile) fetch("${p.name}.tzf", file(p), { progress(0.05f + it * 0.95f) }, stop)
    }

    private fun fetch(name: String, to: File, progress: (Float) -> Unit, stop: () -> Boolean) {
        val gz = File(dir, "$name.gz.part")
        var tries = 0
        while (true) {
            val had = gz.length()
            try { pull("$SOURCE/$name.gz", gz, progress, stop); break } catch (e: IOException) {
                if (stop()) throw e
                if (gz.length() > had) tries = 0
                if (++tries > 4) throw e
                Thread.sleep(1500L * tries)
            }
        }
        // unpacked next to its place and put there only when it is whole
        val part = File(dir, "$name.part")
        try {
            GZIPInputStream(gz.inputStream().buffered(1 shl 16)).use { i -> part.outputStream().buffered(1 shl 16).use { o -> i.copyTo(o, 1 shl 16) } }
            to.delete()
            if (!part.renameTo(to)) throw IOException("Couldn't save $name") // i18n-ignore
        } finally { part.delete(); gz.delete() }
    }

    private fun pull(url: String, to: File, progress: (Float) -> Unit, stop: () -> Boolean) {
        val had = to.length()
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 30_000; c.readTimeout = 60_000
            c.setRequestProperty("Accept-Encoding", "identity") // i18n-ignore
            if (had > 0) c.setRequestProperty("Range", "bytes=$had-") // i18n-ignore
            val code = c.responseCode
            if (code == 416) { to.delete(); throw IOException("starting over") } // i18n-ignore
            if (code != 200 && code != 206) throw IOException("HTTP $code")
            val from = if (code == 206) had else 0L
            val total = c.contentLengthLong.let { if (it > 0) it + from else -1L }
            var done = from
            c.inputStream.use { i ->
                FileOutputStream(to, from > 0).use { o ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        if (stop()) throw IOException("stopped") // i18n-ignore
                        val n = i.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (total > 0 && done < total) throw IOException("cut off") // i18n-ignore
        } finally { c.disconnect() }
    }

    companion object {
        /** The files of this exact version of tinyasr. */
        private const val SOURCE = "https://raw.githubusercontent.com/dkaraush/tinyasr/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/models"

        // i18n-ignore-start
        val ALL = ("en-ru-uk 32,en-es-it-pt 31,pl-cs-sk 30,fr-de 31,be 35,kk-ky 36,uz 33,tr-az 30,ka-hy 35,tt-ba 36,tg 35,tk 35,mn 35,lt-lv 35," +
            "ro-sq 35,bg-sr-hr-bs-sl-mk 35,hu-fi-et 36,nl-sv-no-da-is-af 37,el 34,he 36,ar 30,en-fa 29,fa 34,zh 36,yue 38,ja 37,ko 36,vi 35," +
            "th-lo 35,id-ms 30,my 34,en-km 29,hi-mr-ur 30,bn 34,gu-bn-pa-si-or-as 37,ta-te-kn-ml 37,am 35")
            .split(',').map { it.split(' ').let { (n, mb) -> Pack(n, mb.toInt()) } }
        // i18n-ignore-end

        val codes: List<String> = ALL.flatMap { it.codes }.distinct()

        /** "pt-BR" to "pt"; old and regional names of a language to the one in the files. */
        fun code(tag: String): String = when (val c = tag.substringBefore('-').substringBefore('_').lowercase()) {
            "iw" -> "he"; "in" -> "id"; "nb", "nn" -> "no"; else -> c
        }

        /** The language's own name for itself. */
        fun title(code: String): String = Locale.forLanguageTag(code).let { l -> l.getDisplayLanguage(l).ifBlank { code } }.replaceFirstChar { it.uppercase() }
        fun title(p: Pack): String = p.codes.joinToString(", ") { title(it) }
    }
}
