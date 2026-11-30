package vn.edu.se405.arvocabulary

import org.junit.Assert.*
import org.junit.Test

class PlacementAndVocabularyTest {
    @Test fun placementPrefersTableJustBelowObjectThenItsBottomEdge() {
        val points = Box(100f,200f,300f,400f).placementPoints(gapPx = 30f, viewHeight = 1000f)
        assertEquals(listOf(200f to 430f, 200f to 384f), points)
    }
    @Test fun placementDropsPointsOutsideTheView() {
        val points = Box(100f,800f,300f,990f).placementPoints(gapPx = 30f, viewHeight = 1000f)
        assertEquals(listOf(200f to 974.8f), points)
    }
    @Test fun everyDemoClassHasPronunciationAndVietnameseMeaning() {
        listOf("bottle","cup","book","chair","laptop").forEach { word ->
            val entry = vocabularyFor(word)
            assertEquals(word, entry.word)
            assertTrue("$word ipa", entry.ipa.startsWith("/") && entry.ipa.endsWith("/"))
            assertTrue("$word meaning", entry.meaning.isNotBlank())
        }
        assertEquals("cái cốc", vocabularyFor("cup").meaning)
    }
    @Test fun unknownWordFallsBackWithoutCrashing() {
        val entry = vocabularyFor("banana")
        assertEquals("banana", entry.word)
        assertEquals("", entry.ipa)
        assertEquals("", entry.meaning)
    }
}
