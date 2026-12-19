package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.domain.model.ItemDraft
import com.kokouliss.shelfanything.core.domain.model.Shelf
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Anime, from AniList's GraphQL API. No key; 30 requests a minute. Free for commercial apps under
 * $150 a month of revenue. One request asks four things at once: the anime named like the words,
 * and the anime of the studios, the staff (directors, authors, voice actors) and the characters
 * named like them.
 */
internal object AniList {
    const val SOURCE = "anilist"
    const val URL = "https://graphql.anilist.co"

    private val QUERY = """
        query (${'$'}search: String) {
          Page(perPage: 20) { media(search: ${'$'}search, type: ANIME, isAdult: false, sort: SEARCH_MATCH) { ...anime } }
          studios: Page(perPage: 2) { studios(search: ${'$'}search) { name media(sort: POPULARITY_DESC, isMain: true, perPage: 12) { nodes { ...anime } } } }
          staff: Page(perPage: 2) { staff(search: ${'$'}search) { name { full }
            staffMedia(sort: POPULARITY_DESC, type: ANIME, perPage: 12) { edges { staffRole node { ...anime } } }
            characterMedia(sort: POPULARITY_DESC, perPage: 6) { nodes { ...anime } } } }
          characters: Page(perPage: 2) { characters(search: ${'$'}search) { name { full } media(sort: POPULARITY_DESC, type: ANIME, perPage: 6) { nodes { ...anime } } } }
        }
        fragment anime on Media {
          id type isAdult format status episodes duration season seasonYear averageScore genres siteUrl source
          title { romaji english native }
          startDate { year month day }
          endDate { year month day }
          studios(isMain: true) { nodes { name } }
          coverImage { large }
          description(asHtml: false)
        }
    """.trimIndent()

    /** The POST body for a search; the JSON library escapes the query so quotes are safe. */
    fun searchBody(query: String): String = buildJsonObject {
        put("query", QUERY)
        put("variables", buildJsonObject { put("search", query) })
    }.toString()

    /**
     * The anime named like the words first, then the studios', the staff's own work, the
     * characters' anime and the voice roles, each once and each saying what it was found by
     * ("Studio: Studio Ghibli", "Director: Hayao Miyazaki"). A studio's list and a voice actor's
     * can hold manga or adult titles, which the search's own filters never let through.
     */
    fun parse(body: String): List<ItemDraft> {
        val data = body.toJson()["data"]
        val found = mutableListOf<Pair<JsonObject, String>>()
        data["Page"]["media"].objects().forEach { found += it to "" }
        data["studios"]["studios"].objects().forEach { studio ->
            studio["media"]["nodes"].objects().forEach { found += it to "Studio: ${studio["name"].string().orEmpty()}" }
        }
        val staff = data["staff"]["staff"].objects()
        staff.forEach { person ->
            person["staffMedia"]["edges"].objects().forEach { edge ->
                // Roles come with episode numbers, "Key Animation (ep 3)", which say nothing here.
                val role = edge["staffRole"].string()?.substringBefore(" (") ?: "Staff"
                edge["node"].obj?.let { found += it to "$role: ${person["name"]["full"].string().orEmpty()}" }
            }
        }
        data["characters"]["characters"].objects().forEach { character ->
            character["media"]["nodes"].objects().forEach { found += it to "Character: ${character["name"]["full"].string().orEmpty()}" }
        }
        staff.forEach { person ->
            person["characterMedia"]["nodes"].objects().forEach { found += it to "Voice: ${person["name"]["full"].string().orEmpty()}" }
        }
        return found
            .filter { (anime, _) -> anime["type"].string() != "MANGA" && anime["isAdult"].bool() != true }
            .distinctBy { (anime, _) -> anime["id"].int() }
            .mapNotNull { (anime, foundBy) -> anime(anime)?.copy(foundBy = foundBy) }
    }

    private fun anime(anime: JsonObject): ItemDraft? {
        val titles = anime["title"]
        val title = titles["english"].string() ?: titles["romaji"].string() ?: return null
        val id = anime["id"].int() ?: return null
        val studios = anime["studios"]["nodes"].objects().mapNotNull { it["name"].string() }
        val season = anime["season"].string()?.lowercase()?.replaceFirstChar { it.uppercase() }
        return ItemDraft(
            shelf = Shelf.ANIME,
            title = title,
            creator = studios.joinToString(", "),
            year = anime["seasonYear"].int() ?: anime["startDate"]["year"].int(),
            coverUrl = anime["coverImage"]["large"].string(),
            source = SOURCE,
            sourceId = id.toString(),
            description = anime["description"].string()?.replace(Regex("<br\\s*/?>"), "\n").stripHtml(),
            details = details(
                "Japanese title" to titles["native"].string(),
                "Romaji title" to titles["romaji"].string()?.takeIf { it != title },
                "Type" to anime["format"].string()?.format(),
                "Episodes" to anime["episodes"].int(),
                "Episode length" to anime["duration"].int()?.let { "$it min" },
                "Status" to anime["status"].string()?.label(),
                "Aired" to listOfNotNull(anime["startDate"].date(), anime["endDate"].date()).joinToString(" to ").ifEmpty { null },
                "Season" to listOfNotNull(season, anime["seasonYear"].int()?.toString()),
                "Studios" to studios,
                "Genres" to anime["genres"].strings(),
                "Score" to anime["averageScore"].int()?.let { "$it / 100" },
                "Source" to anime["source"].string()?.label(),
                "AniList" to anime["siteUrl"].string(),
            ),
        )
    }

    /** AniList enums are SHOUTING_SNAKE: "NOT_YET_RELEASED" -> "Not yet released". */
    private fun String.label(): String = lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

    private fun String.format(): String = when (this) {
        "TV", "OVA", "ONA" -> this
        "TV_SHORT" -> "TV short"
        else -> label()
    }

    private fun JsonElement?.date(): String? {
        val year = this["year"].int() ?: return null
        return listOfNotNull(year, this["month"].int(), this["day"].int()).joinToString("-") { "$it".padStart(2, '0') }
    }
}
