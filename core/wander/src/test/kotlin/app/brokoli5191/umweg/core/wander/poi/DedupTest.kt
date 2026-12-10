package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlin.math.cos
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DedupTest {
    private val here = LatLon(48.2085, 16.3731)

    /** [meters] north of [here]. */
    private fun north(meters: Double) = LatLon(here.lat + meters / 111_195.0, here.lon)

    private fun place(
        id: String,
        name: String?,
        at: LatLon = here,
        wikidata: String? = null,
        source: SourceKind = SourceKind.OpenStreetMap,
        text: Text? = null,
        article: Article? = null,
    ) = Poi(id, Category.Historic, at, Attribution(source, "x"), name = name, wikidata = wikidata, text = text, article = article)

    /** Scores by id, so the tests say who wins. */
    private fun scores(vararg ranking: String): (Poi) -> Double = { ranking.size - ranking.indexOf(it.id).toDouble() }

    @Test
    fun aSharedItemMergesEvenSomeWayApart() {
        val osm = place("osm:way/1", "Stephansdom", wikidata = "Q5943")
        val wiki = place("wikipedia:de:1", "Stephansdom", at = north(120.0), wikidata = "Q5943", source = SourceKind.Wikipedia, article = Article("de", "Stephansdom"))
        val kept = dedupe(listOf(osm, wiki), scores("wikipedia:de:1", "osm:way/1"))
        assertEquals(listOf("wikipedia:de:1"), kept.map { it.id })
        // Too far for the same item.
        assertEquals(2, dedupe(listOf(osm, wiki.copy(position = north(400.0))), scores("wikipedia:de:1", "osm:way/1")).size)
    }

    @Test
    fun anArticleDoesNotMakeAWikipediaRecordBeatTheObjectItDescribes() {
        val osm = Poi("osm:node/9", Category.Art, here, Attribution(SourceKind.OpenStreetMap, "x"), name = "Stephansdom", wikidata = "Q5943")
        val article = Article("de", "Stephansdom")
        val wiki = Poi(
            "wikipedia:de:9", Category.Notable, north(200.0), Attribution(SourceKind.Wikipedia, "x"),
            name = "Stephansdom", wikidata = "Q5943", article = article,
        )
        // Art 1.0, Notable 0.9, and a bonus for an article.
        val score: (Poi) -> Double = { (if (it.category == Category.Art) 1.0 else 0.9) * (if (it.article != null) 1.25 else 1.0) }
        val kept = dedupe(listOf(wiki, osm), score).single()
        assertEquals("osm:node/9", kept.id)
        assertEquals(Category.Art, kept.category)
        assertEquals(here, kept.position)
        assertEquals(SourceKind.OpenStreetMap, kept.attribution.source)
        assertEquals(article, kept.article)
    }

    @Test
    fun ofTwoArticlesTheKeptPlaceTakesTheOneThatScoresHigher() {
        val osm = place("osm:node/5", "Stephansdom", wikidata = "Q5943", article = Article("de", "Stephansdom"))
        val wiki = place("wikipedia:en:5", "Stephansdom", wikidata = "Q5943", source = SourceKind.Wikipedia, article = Article("en", "St. Stephen's Cathedral"))
        fun scoreFor(language: String): (Poi) -> Double = { (if (it.article?.language == language) 1.25 else 1.0) + if (it.id == osm.id) 0.01 else 0.0 }
        val en = dedupe(listOf(osm, wiki), scoreFor("en")).single()
        assertEquals("osm:node/5", en.id)
        assertEquals("en", en.article?.language)
        assertEquals("de", dedupe(listOf(osm, wiki), scoreFor("de")).single().article?.language)
    }

    @Test
    fun aPlaceKeepsItsOwnArticleWhenTheOtherHasADifferentItem() {
        val osm = place("osm:node/6", "Leopoldsbrunnen", wikidata = "Q1", article = Article("de", "Leopoldsbrunnen"))
        val other = place("wikipedia:en:6", "Der Leopoldsbrunnen", at = north(10.0), wikidata = "Q2", source = SourceKind.Wikipedia, article = Article("en", "Leopold Fountain"))
        val score: (Poi) -> Double = { (if (it.article?.language == "en") 1.25 else 1.0) + if (it.id == osm.id) 0.01 else 0.0 }
        val kept = dedupe(listOf(osm, other), score).single()
        assertEquals("osm:node/6", kept.id)
        assertEquals(Article("de", "Leopoldsbrunnen"), kept.article)
    }

    @Test
    fun similarNamesMergeOnlyClose() {
        val city = place("wien/kunstwerke:1", "Leopoldsbrunnen", source = SourceKind.CityData)
        val osm = place("osm:way/2", "Der Leopoldsbrunnen", at = north(20.0))
        assertEquals(1, dedupe(listOf(city, osm), scores("osm:way/2", "wien/kunstwerke:1")).size)
        assertEquals(2, dedupe(listOf(city, osm.copy(position = north(40.0))), scores("osm:way/2", "wien/kunstwerke:1")).size)
        // Accents and case do not matter; different names do.
        assertEquals(1, dedupe(listOf(place("a", "Café Hawelka"), place("b", "CAFE HAWELKA")), scores("a", "b")).size)
        assertEquals(2, dedupe(listOf(place("a", "Peterskirche"), place("b", "Pestsäule")), scores("a", "b")).size)
    }

    @Test
    fun namelessPlacesAreNeverTheSame() {
        assertEquals(2, dedupe(listOf(place("a", null), place("b", null)), scores("a", "b")).size)
    }

    @Test
    fun theWinnerTakesOverWhatItLacksWithCredit() {
        val osm = place("osm:node/3", "Stock im Eisen", wikidata = "Q25629422", article = Article("de", "Stock-im-Eisen (Wien)"))
        val city = place("wien/kunstwerke:3", "Stock im Eisen", source = SourceKind.CityData, text = Text("Ein Baumstamm voller Nägel.", "de"))
        val kept = dedupe(listOf(city, osm), scores("osm:node/3", "wien/kunstwerke:3")).single()
        assertEquals("osm:node/3", kept.id)
        assertEquals("Ein Baumstamm voller Nägel.", kept.text?.value)
        assertEquals(SourceKind.CityData, kept.text?.credit?.source)

        val other = dedupe(listOf(city, osm), scores("wien/kunstwerke:3", "osm:node/3")).single()
        assertEquals(Article("de", "Stock-im-Eisen (Wien)"), other.article)
        assertNull(other.text?.credit)
    }

    /** An article about a park beats the park on the map, and takes its ground: the walk still goes into the park. */
    @Test
    fun theWinnerTakesTheGroundOfAPark() {
        val ground = ParkArea(listOf("_c`|@_c`|@_ibE?"), "Mo-Su 06:00-21:00")
        val osm = place("osm:way/9", "Augarten", wikidata = "Q699540").copy(category = Category.Park, park = ground)
        val wiki = place("wikipedia:de:9", "Augarten", at = north(80.0), wikidata = "Q699540", source = SourceKind.Wikipedia, article = Article("de", "Augarten"))
        val kept = dedupe(listOf(osm, wiki), scores("wikipedia:de:9", "osm:way/9")).single()
        assertEquals("wikipedia:de:9", kept.id)
        assertEquals(ground, kept.park)
    }

    @Test
    fun anUnnamedWinnerTakesTheName() {
        val unnamed = place("osm:node/5", null, wikidata = "Q1")
        val named = place("osm:node/6", "Stock im Eisen", wikidata = "Q1")
        assertEquals("Stock im Eisen", dedupe(listOf(unnamed, named), scores("osm:node/5", "osm:node/6")).single().name)
        val blank = place("osm:node/7", " ", wikidata = "Q1")
        assertEquals("Stock im Eisen", dedupe(listOf(blank, named), scores("osm:node/7", "osm:node/6")).single().name)
        // A name the winner has stays.
        assertEquals("Stock im Eisen", dedupe(listOf(named, place("osm:node/8", "Other", wikidata = "Q1")), scores("osm:node/6", "osm:node/8")).single().name)
    }

    @Test
    fun anArticleThatMayNotBeAPlaceOnlyEnriches() {
        val vague = place("wikipedia:en:1", "Haas House", wikidata = "Q697572", source = SourceKind.Wikipedia, article = Article("en", "Haas House"))
            .copy(enrichOnly = true)
        assertEquals(emptyList<Poi>(), dedupe(listOf(vague), scores("wikipedia:en:1")))
        val osm = place("osm:way/4", "Haas-Haus", at = north(30.0), wikidata = "Q697572")
        // The confirmed place is the base even when the article scores higher; it takes the article.
        for (ranking in listOf(scores("wikipedia:en:1", "osm:way/4"), scores("osm:way/4", "wikipedia:en:1"))) {
            val kept = dedupe(listOf(vague, osm), ranking).single()
            assertEquals("osm:way/4", kept.id)
            assertEquals(Article("en", "Haas House"), kept.article)
        }
    }

    @Test
    fun nameKeys() {
        assertEquals("strasse", nameKey("Straße"))
        assertEquals("st stephen s cathedral", nameKey("St. Stephen's Cathedral"))
        assertNull(nameKey("Ab"))
    }

    @Test
    fun twoStumblingStonesWithTheSameNameStayTwo() {
        val group = "stolperstein|danziger strasse|41"
        val a = place("osm:node/1", "Meta Wagner", wikidata = "Q1").copy(group = group)
        val b = place("osm:node/2", "Meta Wagner", at = north(1.0), wikidata = "Q2").copy(group = group)
        val c = place("osm:node/3", "Natan Stern", at = north(1.0)).copy(group = group)
        val d = place("osm:node/4", "Naftali Natan Stern", at = north(2.0)).copy(group = group)
        val kept = dedupe(listOf(a, b, c, d), scores("osm:node/1", "osm:node/2", "osm:node/3", "osm:node/4"))
        assertEquals(listOf("osm:node/1", "osm:node/2", "osm:node/3", "osm:node/4"), kept.map { it.id })
        // They still bundle into one stop that lists both names.
        val stop = bundle(kept).single()
        assertEquals(listOf("Meta Wagner", "Meta Wagner", "Naftali Natan Stern", "Natan Stern"), stop.members.map { it.name })
    }

    @Test
    fun aStumblingStoneNeverMergesWithAPlaceThatIsNoStone() {
        val stone = place("osm:node/1", "Meta Wagner").copy(group = "stolperstein")
        val other = place("wikipedia:de:1", "Meta Wagner", at = north(5.0), source = SourceKind.Wikipedia, article = Article("de", "Meta Wagner"))
        for (ranking in listOf(arrayOf("osm:node/1", "wikipedia:de:1"), arrayOf("wikipedia:de:1", "osm:node/1"))) {
            assertEquals(setOf("osm:node/1", "wikipedia:de:1"), dedupe(listOf(stone, other), scores(*ranking)).map { it.id }.toSet())
        }
    }

    @Test
    fun aDescriptionBeatsAnInscriptionWhicheverPlaceStays() {
        val inscription = Text("Hier wohnte|Anna", "de", inscription = true)
        val description = Text("Ein Denkmal fuer Anna.", "de")
        val osm = place("osm:node/1", "Annadenkmal", text = inscription)
        val city = place("wien/kunstwerke:1", "Annadenkmal", source = SourceKind.CityData, text = description)
        // The OSM place stays (it ranks first) and takes the city's description.
        val osmFirst = dedupe(listOf(osm, city), scores("osm:node/1", "wien/kunstwerke:1")).single()
        assertEquals("osm:node/1", osmFirst.id)
        assertEquals(description.copy(credit = city.attribution), osmFirst.text)
        // The city place stays and keeps its own.
        assertEquals(description, dedupe(listOf(osm, city), scores("wien/kunstwerke:1", "osm:node/1")).single().text)
        // Without any other text the inscription stays.
        val bare = place("wien/kunstwerke:1", "Annadenkmal", source = SourceKind.CityData)
        assertEquals(inscription, dedupe(listOf(osm, bare), scores("osm:node/1", "wien/kunstwerke:1")).single().text)
        // Two inscriptions: the kept place's own.
        val other = place("osm:node/2", "Annadenkmal", text = inscription.copy(value = "Anderer Text", inscription = true))
        assertEquals(inscription, dedupe(listOf(osm, other), scores("osm:node/1", "osm:node/2")).single().text)
    }

    @Test
    fun theGridMergesWhatComparingEveryPairMerges() {
        // Thousands of places about 15 m apart, most with one of a few names or items and some of
        // them stones: many pairs within reach, a lot of them across the edges of the grid's cells.
        val random = Random(7)
        val names = listOf("Brunnen", "Der Brunnen", "Denkmal", "Kapelle am Platz", "Kapelle", "Ab", null)
        val places = (0 until 3_000).map { i ->
            val at = LatLon(here.lat + random.nextDouble(-0.004, 0.004), here.lon + random.nextDouble(-0.006, 0.006))
            val item = if (random.nextInt(4) == 0) "Q${random.nextInt(40)}" else null
            place("osm:node/$i", names[random.nextInt(names.size)], at, wikidata = item)
                .copy(group = if (random.nextInt(10) == 0) "stolperstein" else null, enrichOnly = random.nextInt(20) == 0)
        }
        val score: (Poi) -> Double = { (it.id.hashCode() and 0xffff) / 65_536.0 }
        val everyPair = dedupe(places, score, NAME_RADIUS_METERS, ITEM_RADIUS_METERS, byGrid = false)
        assertTrue(everyPair.size in 100 until places.size)
        assertEquals(everyPair, dedupe(places, score))
    }

    @Test
    fun aStoneAndAPlaqueForTheSamePersonStayTwoPlacesInEveryLanguage() {
        val stone = place("osm:node/100", "Dr. Egon Ball", text = Text("deportiert und ermordet", inscription = true), source = SourceKind.OpenStreetMap)
            .copy(image = Image("https://commons.example/x.jpg", file = "x.jpg"), group = "stolperstein|spiegelgasse|3")
        val plaque = place("kunstwerke:200", "Gedenktafel für Dr. Egon Ball", at = north(8.0), source = SourceKind.CityData, text = Text("Gedenktafel", "de"))
        val sameItem = plaque.copy(id = "kunstwerke:201", wikidata = "Q1").let { it to stone.copy(wikidata = "Q1") }
        for (language in listOf("de", "en")) {
            val scoring = Scoring(language = language)
            val kept = dedupe(listOf(stone, plaque), scoring::score)
            assertEquals(language, setOf("osm:node/100", "kunstwerke:200"), kept.map { it.id }.toSet())
            assertEquals(language, "stolperstein|spiegelgasse|3", kept.single { it.id == "osm:node/100" }.group)
            assertNull(language, kept.single { it.id == "kunstwerke:200" }.image)
            assertEquals(language, 2, dedupe(listOf(sameItem.first, sameItem.second), scoring::score).size)
        }
    }

    @Test
    fun theGridReachesFarEnoughEastAndWestAtTheMostPolewardPlace() {
        // A degree of longitude is shortest at the highest latitude among the places: pairs with one
        // item 245 m apart east-west up there, set off a little from each other so that some pairs
        // straddle the edges of the grid's cells, and one place much further south.
        val degrees = 245.0 / (111_195.0 * cos(Math.toRadians(60.0)))
        val pairs = (0 until 20).flatMap { i ->
            val west = LatLon(60.0, 16.0 + i * 0.0003)
            listOf(
                place("osm:node/$i", null, west, wikidata = "Q$i"),
                place("wikipedia:de:$i", null, LatLon(west.lat, west.lon + degrees), wikidata = "Q$i", source = SourceKind.Wikipedia),
            )
        }
        val places = pairs + place("osm:node/south", "Brunnen", LatLon(40.0, 16.0))
        val kept = dedupe(places, { 1.0 })
        assertEquals(21, kept.size)
        assertEquals(dedupe(places, { 1.0 }, NAME_RADIUS_METERS, ITEM_RADIUS_METERS, byGrid = false), kept)
    }
}
