package almost.ears

/** A word as it was heard; not [sure] while it may still change. */
data class Said(val text: String, val sure: Boolean)

/**
 * The dictionary: names as they are heard, and how to write them. Lines of "heard, heard too = Written"; a star at
 * the end takes any ending. The same as in al0ud. Shared by the phone and the computer.
 */
class Words(text: String) {
    private class Name(val heard: String, val anyEnd: Boolean, val write: String)

    private val names: List<Name> = lines(text).flatMap { (heard, write) ->
        heard.split(',').map { Name(letters(it), it.trim().endsWith('*'), write) }
    }.filter { it.heard.isNotEmpty() && it.write.isNotEmpty() }

    /** Writes the names in; one of several words is only as sure as the least sure of them. */
    fun fix(words: List<Said>): List<Said> {
        if (names.isEmpty()) return words
        val plain = words.map { letters(it.text) }
        val out = ArrayList<Said>(words.size)
        var i = 0
        while (i < words.size) {
            var took = 0
            for (n in minOf(LONGEST, words.size - i) downTo 1) {
                // a name does not go on over a comma or the end of a sentence
                if ((i until i + n - 1).any { words[it].text.last() in ENDS }) continue
                val heard = (i until i + n).joinToString("") { plain[it] }
                if (heard.isEmpty()) continue
                val name = names.firstOrNull { heard == it.heard || (it.anyEnd && n == 1 && heard.startsWith(it.heard)) } ?: continue
                val first = words[i].text; val last = words[i + n - 1].text
                val before = first.takeWhile { !it.isLetterOrDigit() }
                val after = last.takeLastWhile { !it.isLetterOrDigit() }
                out.add(Said(before + name.write + after, (i until i + n).all { words[it].sure }))
                took = n
                break
            }
            if (took == 0) { out.add(words[i]); took = 1 }
            i += took
        }
        return out
    }

    fun fix(text: String): String = fix(text.split(' ').filter { it.isNotEmpty() }.map { Said(it, true) }).joinToString(" ") { it.text }

    companion object {
        private const val LONGEST = 5
        private const val ENDS = ",.;:!?…"

        internal fun letters(s: String) = buildString { for (c in s) if (c.isLetterOrDigit()) append(c.lowercaseChar().let { if (it == 'ё') 'е' else it }) }

        /** The dictionary as pairs: heard, written. */
        fun lines(text: String): List<Pair<String, String>> = text.lines().filter { !it.trimStart().startsWith("#") && '=' in it }
            .map { it.substringBefore('=').trim() to it.substringAfter('=').trim() }

        fun text(lines: List<Pair<String, String>>) = lines.filter { it.first.isNotBlank() && it.second.isNotBlank() }
            .joinToString("\n") { (h, w) -> "${h.replace('=', ' ').replace('\n', ' ').trim()} = ${w.replace('\n', ' ').trim()}" }

        /** What people say to cl0udly and recognizers write their own way. Only what can't be an ordinary word. */
        val FIRST = """
            клаудли, клоудли, cloudly = cl0udly
            олмост = almost
            тайпо = typ0
            алауд, элауд = al0ud
            опенкод, опен код, оупен код, opencode = OpenCode
            клод код, клауд код, claude code = Claude Code
            чат гпт, чат джипити, чат джи пи ти, chat gpt = ChatGPT
            дипсик, дип сик, deep seek = DeepSeek
            джемини, джеминай = Gemini
            гитхаб*, гит хаб, git hub = GitHub
            пайтон*, python = Python
            джаваскрипт*, джава скрипт, java script = JavaScript
            тайпскрипт*, тайп скрипт, type script = TypeScript
            котлин*, kotlin = Kotlin
            убунту, ubuntu = Ubuntu
            шизуку, shizuku = Shizuku
            апк, апэка, эй пи кей = APK
            эйпиай, эй пи ай = API
            джсон, джейсон файл, json = JSON
            хтмл, эйчтиэмэль, html = HTML
        """.trimIndent()
    }
}
