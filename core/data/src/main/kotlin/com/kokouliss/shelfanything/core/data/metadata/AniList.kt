package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.domain.model.ItemDraft
import com.kokouliss.shelfanything.core.domain.model.Shelf
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Anime, from AniList's GraphQL API. No key; 30 requests a minute. Free for commercial apps under $150 a month of revenue. */
internal object AniList {
    const val SOURCE = "anilist"
    const val URL = "https://graphql.anilist.co"

    private val QUERY = """
        query (${'$'}search: String) {
          Page(perPage: 20) {
            media(search: ${'$'}search, type: ANIME, isAdult: false, sort: SEARCH_MATCH) {
              id format status episodes duration season seasonYear averageScore genres siteUrl source
              title { romaji english native }
              startDate { year month day }
              endDate { year month day }
              studios(isMain: true) { nodes { name } }
              coverImage { large }
              description(asHtml: false)
            }
          }
        }
    """.trimIndent()

    /** The POST body for a title search; the JSON library escapes the query so quotes are safe. */
    fun searchBody(query: String): String = buildJsonObject {
        put("query", QUERY)
        put("variables", buildJsonObject { put("search", query) })
    }.toString()

    fun parse(body: String): List<ItemDraft> = body.toJson()["data"]["Page"]["media"].objects().mapNotNull { anime ->
        val titles = anime["title"]
        val title = titles["english"].string() ?: titles["romaji"].string() ?: return@mapNotNull null
        val id = anime["id"].int() ?: return@mapNotNull null
        val studios = anime["studios"]["nodes"].objects().mapNotNull { it["name"].string() }
        val season = anime["season"].string()?.lowercase()?.replaceFirstChar { it.uppercase() }
        ItemDraft(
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
