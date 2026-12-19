package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.domain.model.ItemDraft
import com.kokouliss.shelfanything.core.domain.model.Shelf
import java.net.URLDecoder

/**
 * Movies, from Wikidata: CC0 data, no key and no commercial condition, so it never has to be
 * swapped (Panos, 2026-12-19). Two calls: the search API finds the films whose name has the
 * words, then one SPARQL query brings their facts with readable labels, the film with the most
 * Wikipedia articles first, since the search itself knows nothing about fame. Posters exist on
 * Wikimedia Commons for about one film in a hundred; the rest show a title card.
 */
internal object Wikidata {
    const val SOURCE = "wikidata"

    /** Items that are a film, feature film, animated film, television film, documentary film or anime film. */
    private const val FILM_CLASSES = "haswbstatement:P31=Q11424|P31=Q24869|P31=Q202866|P31=Q506240|P31=Q93204|P31=Q20650540"

    private val ID = Regex("Q\\d+")

    fun searchUrl(query: String): String =
        "https://www.wikidata.org/w/api.php?action=query&list=search&srlimit=30&format=json&srsearch=${"$query $FILM_CLASSES".encode()}"

    /** The ids of the matching films, as Q-numbers, in the search's order. */
    fun parseSearch(body: String): List<String> =
        body.toJson()["query"]["search"].objects().mapNotNull { it["title"].string() }.filter { it.matches(ID) }

    fun detailsUrl(ids: List<String>): String {
        val values = ids.filter { it.matches(ID) }.joinToString(" ") { "wd:$it" }
        val sparql = """
            SELECT ?film ?filmLabel ?filmDescription ?sitelinks (MIN(?date) AS ?released) (SAMPLE(?runtime) AS ?minutes)
              (SAMPLE(?poster) AS ?poster) (SAMPLE(?image) AS ?image) (SAMPLE(?imdb) AS ?imdb) (SAMPLE(?articleName) AS ?article)
              (GROUP_CONCAT(DISTINCT ?directorLabel; separator="|") AS ?directors)
              (GROUP_CONCAT(DISTINCT ?genreLabel; separator="|") AS ?genres)
              (GROUP_CONCAT(DISTINCT ?countryLabel; separator="|") AS ?countries)
              (GROUP_CONCAT(DISTINCT ?languageLabel; separator="|") AS ?languages)
            WHERE {
              VALUES ?film { $values }
              ?film wikibase:sitelinks ?sitelinks .
              OPTIONAL { ?film wdt:P577 ?date } OPTIONAL { ?film wdt:P2047 ?runtime }
              OPTIONAL { ?film wdt:P3383 ?poster } OPTIONAL { ?film wdt:P18 ?image } OPTIONAL { ?film wdt:P345 ?imdb }
              OPTIONAL { ?film wdt:P57 ?director } OPTIONAL { ?film wdt:P136 ?genre }
              OPTIONAL { ?film wdt:P495 ?country } OPTIONAL { ?film wdt:P364 ?language }
              OPTIONAL { ?article schema:about ?film; schema:isPartOf <https://en.wikipedia.org/>; schema:name ?articleName }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "en,mul".
                ?film rdfs:label ?filmLabel; schema:description ?filmDescription.
                ?director rdfs:label ?directorLabel. ?genre rdfs:label ?genreLabel.
                ?country rdfs:label ?countryLabel. ?language rdfs:label ?languageLabel. }
            }
            GROUP BY ?film ?filmLabel ?filmDescription ?sitelinks
            ORDER BY DESC(?sitelinks)
        """.trimIndent()
        return "https://query.wikidata.org/sparql?format=json&query=${sparql.encode()}"
    }

    fun parseDetails(body: String): List<ItemDraft> = body.toJson()["results"]["bindings"].objects().mapNotNull { row ->
        fun value(key: String) = row[key]["value"].string()
        fun list(key: String) = value(key).orEmpty().split('|').filter { it.isNotBlank() }
        val id = value("film")?.substringAfterLast('/') ?: return@mapNotNull null
        // A film with no label in any language is labelled by its own id; nobody can recognise that.
        val title = value("filmLabel")?.takeIf { it != id } ?: return@mapNotNull null
        val directors = list("directors")
        val picture = value("poster") ?: value("image")
        ItemDraft(
            shelf = Shelf.MOVIES,
            title = title,
            creator = directors.joinToString(", "),
            year = value("released").year(),
            coverUrl = picture?.let { "${it.replaceFirst("http://", "https://")}?width=342" },
            source = SOURCE,
            sourceId = id,
            description = value("filmDescription")?.replaceFirstChar { it.uppercase() }.orEmpty(),
            details = details(
                "Directors" to directors,
                "Runtime" to value("minutes")?.toDoubleOrNull()?.toInt()?.let { "$it min" },
                "Genres" to list("genres"),
                "Countries" to list("countries"),
                "Languages" to list("languages"),
                "IMDb" to value("imdb")?.let { "https://www.imdb.com/title/$it/" },
                "Wikipedia" to value("article")?.let { "https://en.wikipedia.org/wiki/${it.replace(' ', '_').encode()}" },
                "Wikidata" to "https://www.wikidata.org/wiki/$id",
                // Commons pictures carry their own licence; the file page names it and the author.
                "Picture" to picture?.let { "https://commons.wikimedia.org/wiki/File:${it.substringAfterLast('/')}" },
            ),
        )
    }

    /** The English Wikipedia article behind a draft from [parseDetails], or null when there is none. */
    fun articleTitle(draft: ItemDraft): String? =
        draft.details["Wikipedia"]?.substringAfterLast("/wiki/")?.let { URLDecoder.decode(it, "UTF-8").replace('_', ' ') }
}
