package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.domain.model.ItemDraft
import com.kokouliss.shelfanything.core.domain.model.Shelf
import kotlinx.serialization.json.JsonElement

/**
 * Series, from TVmaze. No key. The show search knows only names, so a person's name goes through
 * the people search and that person's cast and crew credits, which carry the shows.
 */
internal object Tvmaze {
    const val SOURCE = "tvmaze"

    fun searchUrl(query: String): String = "https://api.tvmaze.com/search/shows?q=${query.encode()}"

    fun peopleUrl(query: String): String = "https://api.tvmaze.com/search/people?q=${query.encode()}"

    /** [kind] is "cast" or "crew"; the show comes embedded in each credit. */
    fun creditsUrl(personId: String, kind: String): String = "https://api.tvmaze.com/people/$personId/${kind}credits?embed=show"

    fun parse(body: String): List<ItemDraft> = body.toJson().objects().mapNotNull { hit -> hit["show"]?.let(::show) }

    /**
     * Up to two people, id to name, whose name has every word typed. TVmaze's people search is
     * fuzzy, and "Friends" must not bring the shows of someone called Friend.
     */
    fun parsePeople(body: String, query: String): List<Pair<String, String>> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return body.toJson().objects().mapNotNull { it["person"] }
            .filter { person -> person["name"].string()?.lowercase()?.let { name -> words.all { it in name } } == true }
            .mapNotNull { person -> person["id"].int()?.let { it.toString() to person["name"].string().orEmpty() } }
            .take(2)
    }

    /**
     * The shows of [person]'s credits, each with TVmaze's popularity weight (0 to 100) so the
     * known ones can go first, found by "Actor: name" or by the crew role, "Creator: name".
     */
    fun parseCredits(body: String, person: String): List<Pair<Int, ItemDraft>> = body.toJson().objects().mapNotNull { credit ->
        val show = credit["_embedded"]["show"] ?: return@mapNotNull null
        val role = credit["type"].string() ?: if (credit["voice"].bool() == true) "Voice" else "Actor"
        show(show)?.copy(foundBy = "$role: $person")?.let { (show["weight"].int() ?: 0) to it }
    }

    private fun show(show: JsonElement): ItemDraft? {
        val name = show["name"].string() ?: return null
        val id = show["id"].int() ?: return null
        val network = show["network"]["name"].string() ?: show["webChannel"]["name"].string()
        return ItemDraft(
            shelf = Shelf.SERIES,
            title = name,
            creator = network.orEmpty(),
            year = show["premiered"].string().year(),
            coverUrl = show["image"]["medium"].string(),
            source = SOURCE,
            sourceId = id.toString(),
            description = show["summary"].string().stripHtml(),
            details = details(
                "Network" to network,
                "Status" to show["status"].string(),
                "Premiered" to show["premiered"].string(),
                "Ended" to show["ended"].string(),
                "Genres" to show["genres"].strings(),
                "Language" to show["language"].string(),
                "Episode length" to show["averageRuntime"].int()?.let { "$it min" },
                "Rating" to show["rating"]["average"].double()?.let { "$it / 10" },
                "IMDb" to show["externals"]["imdb"].string()?.let { "https://www.imdb.com/title/$it/" },
                "TVmaze" to show["url"].string(),
            ),
        )
    }
}
