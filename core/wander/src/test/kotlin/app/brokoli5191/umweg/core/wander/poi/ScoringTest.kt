package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringTest {
    private val plain = Poi("osm:node/1", Category.Art, LatLon(48.2, 16.37), Attribution(SourceKind.OpenStreetMap))

    @Test
    fun richnessAddsUp() {
        val scoring = Scoring(language = "de")
        assertEquals(1.0, scoring.score(plain), 1e-9)
        val rich = plain.copy(image = Image("https://x"), text = Text("Eine Statue.", "de"))
        assertEquals(1.5, scoring.score(rich), 1e-9)
        // A text in another language is no help for the reader.
        assertEquals(1.25, scoring.score(rich.copy(text = Text("A statue.", "en"))), 1e-9)
        assertEquals(1.5, scoring.score(plain.copy(curated = true)), 1e-9)
    }

    @Test
    fun anArticleInTheAppLanguageCounts() {
        val scoring = Scoring(language = "de")
        assertEquals(1.25, scoring.score(plain.copy(article = Article("de", "Stephansdom"))), 1e-9)
        assertEquals(1.0, scoring.score(plain.copy(article = Article("en", "St. Stephen's Cathedral"))), 1e-9)
        // Text and article together are one bonus, not two.
        val both = plain.copy(article = Article("de", "X"), text = Text("Ein Text.", "de"))
        assertEquals(1.25, scoring.score(both), 1e-9)
    }

    @Test
    fun weightsAndNovelty() {
        val scoring = Scoring(weights = mapOf(Category.Art to 2.0), language = "de", visited = { it.id == "osm:node/1" })
        assertEquals(2.0 * Scoring.VISITED, scoring.score(plain), 1e-9)
        // Categories the override leaves out keep the default.
        assertEquals(Scoring.DEFAULT_WEIGHTS.getValue(Category.Park), scoring.weight(Category.Park), 1e-9)
        assertTrue(Scoring.DEFAULT_WEIGHTS.keys.containsAll(Category.entries))
    }
}
