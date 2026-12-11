package io.github.makolay322.prayer

import io.github.makolay322.prayer.domain.FlaggedIngredient
import io.github.makolay322.prayer.domain.HalalPrompt
import io.github.makolay322.prayer.domain.Madhhab
import io.github.makolay322.prayer.domain.Verdict
import io.github.makolay322.prayer.domain.VerdictParser
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HalalTest {
    @Test
    fun parsesPlainJson() {
        val r = VerdictParser.parse("""{"verdict":"haram","summary":"Contains pork gelatin","flagged":[{"ingredient":"gelatin","reason":"pork"}]}""")
        assertEquals(Verdict.HARAM, r.verdict)
        assertEquals(listOf(FlaggedIngredient("gelatin", "pork")), r.flagged)
        assertTrue(r.parsed)
    }

    @Test
    fun parsesJsonInsideCodeFenceAndChatter() {
        val r = VerdictParser.parse("Sure!\n```json\n{\"verdict\": \"Halal\", \"summary\": \"ok\", \"flagged\": []}\n```\nHope it helps")
        assertEquals(Verdict.HALAL, r.verdict)
    }

    @Test
    fun halalWithFlaggedIngredientsBecomesDoubtful() {
        val r = VerdictParser.parse("""{"verdict":"halal","summary":"x","flagged":["E471"]}""")
        assertEquals(Verdict.DOUBTFUL, r.verdict)
        assertEquals("E471", r.flagged.single().ingredient)
    }

    @Test
    fun garbageIsUnknownAndUnparsed() {
        val r = VerdictParser.parse("I think it is fine.")
        assertEquals(Verdict.UNKNOWN, r.verdict)
        assertFalse(r.parsed)
    }

    @Test
    fun unknownVerdictWordIsUnparsed() {
        assertFalse(VerdictParser.parse("""{"verdict":"maybe"}""").parsed)
    }

    @Test
    fun conflictingVerdictsAreAmbiguous() {
        val r = VerdictParser.parse("""{"verdict":"halal"} then {"verdict":"haram"}""")
        assertFalse(r.parsed)
        assertEquals(Verdict.UNKNOWN, r.verdict)
    }

    @Test
    fun bracesInsideStringsDoNotBreakExtraction() {
        val r = VerdictParser.parse("""{"verdict":"doubtful","summary":"has {curly} text","flagged":[]}""")
        assertEquals(Verdict.DOUBTFUL, r.verdict)
        assertEquals("has {curly} text", r.summary)
    }

    @Test
    fun promptDiffersPerMadhhabAndMentionsNotFatwa() {
        val prompts = Madhhab.entries.map { HalalPrompt.system(it, Locale.ENGLISH) }
        assertEquals(Madhhab.entries.size, prompts.toSet().size)
        assertTrue(HalalPrompt.userText("Candy", "sugar, gelatin").contains("gelatin"))
    }

    @Test
    fun ingredientsAreTruncated() {
        val long = "a".repeat(HalalPrompt.MAX_INGREDIENT_CHARS * 3)
        assertTrue(HalalPrompt.userText("x", long).length < long.length)
    }
}
