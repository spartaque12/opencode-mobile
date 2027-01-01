package app.ocmobile

import almost.ears.Packs
import almost.ears.Said
import almost.ears.Words
import app.ocmobile.data.Levels
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The dictionary of names, the languages, and the level closest to the one chosen for the orchestra. */
class WordsTest {
    private val w = Words(Words.FIRST)

    @Test fun namesAreWrittenTheUsersWay() {
        assertEquals("Открой cl0udly, там OpenCode.", w.fix("Открой Клаудли, там опен код."))
        assertEquals("ask Claude Code about GitHub", w.fix("ask claude code about git hub"))
        assertEquals("a name doesn't go on over a comma", "опен, код", w.fix("опен, код"))
        assertEquals("ordinary words stay", "read it aloud, it is a typo", w.fix("read it aloud, it is a typo"))
    }

    @Test fun aNameIsAsSureAsItsParts() = assertEquals(listOf(Said("GitHub", false)), w.fix(listOf(Said("git", true), Said("hub", false))))

    @Test fun theDictionarySurvivesEditing() {
        val l = listOf("дубль ю ноль ай" to "w0y", "a=b" to "c")
        assertEquals(listOf("дубль ю ноль ай" to "w0y", "a b" to "c"), Words.lines(Words.text(l)))
        assertTrue("an emptied one stays empty", Words.lines("#").isEmpty())
    }

    @Test fun oneFileForBothLanguages() {
        val p = Packs(File("build/none"))
        assertEquals("en-ru-uk", p.best(Packs.code("ru-RU"), "en")!!.name)
        assertTrue("en" in p.best("en", "pt")!!.codes && "pt" in p.best("en", "pt")!!.codes)
        assertTrue(p.installed().isEmpty())
    }

    @Test fun theClosestLevel() {
        assertEquals("high", Levels.nearest(listOf("low", "high"), "high"))
        assertEquals("high", Levels.nearest(listOf("low", "medium", "high"), "max"))
        assertEquals("", Levels.nearest(emptyList(), "high"))
    }
}
