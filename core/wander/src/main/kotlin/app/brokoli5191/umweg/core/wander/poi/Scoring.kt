package app.brokoli5191.umweg.core.wander.poi

/**
 * How much a place is worth a detour (docs/SPEC.md, section 5, step 4): its category's weight
 * times its richness times its novelty.
 *
 * @param weights per category; categories missing here use [DEFAULT_WEIGHTS].
 * @param language the app language: a text in it makes a place richer.
 * @param visited whether the place was passed in the last 30 days.
 */
class Scoring(
    private val weights: Map<Category, Double> = DEFAULT_WEIGHTS,
    private val language: String,
    private val visited: (Poi) -> Boolean = { false },
) {
    fun score(poi: Poi): Double = weight(poi.category) * richness(poi) * novelty(poi)

    fun weight(category: Category): Double = weights[category] ?: DEFAULT_WEIGHTS.getValue(category)

    /**
     * A picture adds, a text in the app language adds (an article in it counts too: its text is
     * fetched when the place is opened), hand-picked adds twice as much.
     */
    fun richness(poi: Poi): Double =
        1.0 +
            (if (poi.image != null) RICHER else 0.0) +
            (if (poi.text?.language == language || poi.article?.language == language) RICHER else 0.0) +
            (if (poi.curated) 2 * RICHER else 0.0)

    fun novelty(poi: Poi): Double = if (visited(poi)) VISITED else 1.0

    companion object {
        /** Global defaults; a city pack may override them (`categoryWeights`). */
        val DEFAULT_WEIGHTS: Map<Category, Double> = mapOf(
            Category.Art to 1.0,
            Category.Tree to 0.8,
            Category.Historic to 1.0,
            Category.Curiosity to 1.2,
            Category.Fountain to 0.8,
            Category.Park to 0.7,
            Category.Notable to 0.9,
        )

        const val RICHER = 0.25

        /** A place passed in the last 30 days counts for this much. */
        const val VISITED = 0.4
    }
}
