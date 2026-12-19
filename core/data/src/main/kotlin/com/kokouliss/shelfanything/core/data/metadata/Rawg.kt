package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.domain.model.ItemDraft
import com.kokouliss.shelfanything.core.domain.model.Shelf

/**
 * Video games, from RAWG. Needs an API key (free tier; see the README). The search knows only
 * names; a maker's games come from the list filtered by the maker's slug.
 */
internal object Rawg {
    const val SOURCE = "rawg"

    /** The makers RAWG can filter by (studios, publishers, people such as Hideo Kojima), each with the word a result found through it shows. */
    val MAKER_FIELDS = mapOf("developers" to "Developer", "publishers" to "Publisher", "creators" to "Creator")

    /** RAWG allows at most a few thousand games per maker; many more means the filter was ignored. */
    private const val MAX_MAKER_GAMES = 50_000

    /** RAWG names makers by slugs like "naughty-dog", and the words typed become one. A wrong guess answers 404 or nothing. */
    fun slug(query: String): String = query.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-')

    fun byMakerUrl(field: String, slug: String, key: String): String =
        "https://api.rawg.io/api/games?key=${key.encode()}&$field=${slug.encode()}&page_size=20&ordering=-added"

    /**
     * A maker's games, most collected first. shortcut: RAWG was not seen answering an unknown slug
     * without a key to test with; if it ever answered with the whole catalogue, the list is dropped.
     */
    fun parseMaker(body: String): List<ItemDraft> {
        val count = body.toJson()["count"].int() ?: return emptyList()
        return if (count > MAX_MAKER_GAMES) emptyList() else parse(body)
    }

    fun searchUrl(query: String, key: String): String =
        "https://api.rawg.io/api/games?key=${key.encode()}&search=${query.encode()}&page_size=20"

    fun parse(body: String): List<ItemDraft> = body.toJson()["results"].objects().mapNotNull { game ->
        val name = game["name"].string() ?: return@mapNotNull null
        val id = game["id"].int() ?: return@mapNotNull null
        val platforms = game["platforms"].objects().mapNotNull { it["platform"]["name"].string() }
        ItemDraft(
            shelf = Shelf.VIDEO_GAMES,
            title = name,
            creator = platforms.take(3).joinToString(", "),
            year = game["released"].string().year(),
            coverUrl = game["background_image"].string(),
            source = SOURCE,
            sourceId = id.toString(),
            details = details(
                "Released" to game["released"].string(),
                "Platforms" to platforms,
                "Genres" to game["genres"].objects().mapNotNull { it["name"].string() },
                "Rating" to game["rating"].double()?.let { "$it / 5" },
                "Metacritic" to game["metacritic"].int(),
                "Playtime" to game["playtime"].int()?.takeIf { it > 0 }?.let { "$it h" },
                "Age rating" to game["esrb_rating"]["name"].string(),
                "RAWG" to game["slug"].string()?.let { "https://rawg.io/games/$it" },
            ),
        )
    }
}
