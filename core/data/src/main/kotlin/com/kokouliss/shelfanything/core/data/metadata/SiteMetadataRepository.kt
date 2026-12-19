package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.data.BuildConfig
import com.kokouliss.shelfanything.core.data.log.AppLog
import com.kokouliss.shelfanything.core.domain.model.ItemDraft
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.model.ShelfGroup
import com.kokouliss.shelfanything.core.domain.repository.MetadataRepository
import com.kokouliss.shelfanything.core.domain.repository.SearchResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * Routes each shelf to its site. The keys come from the build (see core/data/build.gradle.kts).
 * A search finds by title and by whatever else the site can match, a name above all: the author,
 * artist, director, actor, studio or developer. Where the site has no such search, the title
 * search and a name search run side by side and the lists are joined, each item once.
 */
@Singleton
internal class SiteMetadataRepository @Inject constructor(
    private val http: Http,
) : MetadataRepository {

    private val rawgKey = BuildConfig.RAWG_API_KEY
    private val bggToken = BuildConfig.BGG_API_TOKEN

    override suspend fun search(shelf: Shelf, query: String): SearchResult {
        val q = query.trim()
        if (q.isEmpty()) return SearchResult.Found(emptyList())
        // A barcode or ISBN typed in is looked up as a scanned one would be.
        typedBarcode(q)?.let { return lookupBarcode(shelf, it) }
        val result = when (shelf) {
            // Open Library's own search already matches authors, publishers, subjects and ISBNs.
            Shelf.BOOKS, Shelf.COMICS, Shelf.MANGA, Shelf.AUDIOBOOKS ->
                fetch(OpenLibrary.searchUrl(q)) { OpenLibrary.parse(it, shelf) }
            Shelf.MOVIES -> searchMovies(q)
            Shelf.SERIES -> searchSeries(q)
            // One request asks for titles, studios, staff and characters at once.
            Shelf.ANIME -> http.postJson(AniList.URL, AniList.searchBody(q))?.let { SearchResult.Found(AniList.parse(it)) } ?: SearchResult.Failed
            Shelf.CDS, Shelf.VINYL, Shelf.CASSETTES -> searchMusic(q, shelf)
            Shelf.VIDEO_GAMES -> withKey(rawgKey) { searchGames(q, it) }
            // BGG's API searches names only.
            Shelf.BOARD_GAMES -> withKey(bggToken) { searchBgg(q, it) }
        }
        AppLog.i(TAG, "Search ${shelf.id} for \"$q\": ${result.summary()}")
        return if (result is SearchResult.Found) SearchResult.Found(explain(result.drafts, q)) else result
    }

    override suspend fun lookupBarcode(shelf: Shelf, barcode: String): SearchResult {
        // The digits, and the X that ends some ten-digit ISBNs.
        val code = barcode.uppercase().filter { it.isDigit() || it == 'X' }
        if (code.isEmpty()) return SearchResult.Found(emptyList())
        val result = when (shelf.group) {
            ShelfGroup.READ -> fetch(OpenLibrary.barcodeUrl(code)) { OpenLibrary.parse(it, shelf) }
            ShelfGroup.LISTEN -> fetch(MusicBrainz.barcodeUrl(code)) { MusicBrainz.parse(it, shelf) }
            // Series and anime have no barcodes to speak of; a disc box set is looked up like a movie's.
            ShelfGroup.WATCH, ShelfGroup.PLAY -> searchByProductTitle(shelf, code)
        }
        AppLog.i(TAG, "Barcode $code on ${shelf.id}: ${result.summary()}")
        return result
    }

    /** UPCitemdb names the product; the title is searched like a typed one, and the first match keeps the barcode. */
    private suspend fun searchByProductTitle(shelf: Shelf, code: String): SearchResult {
        val body = http.get(UpcItemDb.lookupUrl(code)) ?: return SearchResult.Failed
        val title = UpcItemDb.parseTitle(body)?.let(UpcItemDb::workTitle)?.takeIf { it.isNotBlank() }
            ?: return SearchResult.Found(emptyList())
        return when (val found = search(shelf, title)) {
            // The barcode belongs to the scanned edition, so the first match keeps it.
            is SearchResult.Found -> SearchResult.Found(
                found.drafts.mapIndexed { i, d -> if (i == 0) d.copy(barcode = code) else d },
            )
            else -> found
        }
    }

    private fun SearchResult.summary(): String = when (this) {
        is SearchResult.Found -> "${drafts.size} found"
        SearchResult.NeedsKey -> "needs a key"
        SearchResult.Failed -> "failed"
    }

    /** The exact words first; when they find nothing, once more with each word allowed a typo. */
    private suspend fun searchMusic(query: String, shelf: Shelf): SearchResult {
        val exact = fetch(MusicBrainz.searchUrl(query, shelf)) { MusicBrainz.parse(it, shelf) }
        if (exact !is SearchResult.Found || exact.drafts.isNotEmpty()) return exact
        // MusicBrainz allows one request a second.
        delay(1_000)
        return fetch(MusicBrainz.searchUrl(query, shelf, fuzzy = true)) { MusicBrainz.parse(it, shelf) }
    }

    /**
     * Wikidata names the films two ways at once: the search finds the ones named or described
     * like the words, a query finds the ones made by the people or companies named like them.
     * One more query brings the facts, best known first; Wikipedia's opening paragraphs replace
     * its one-line descriptions where an article exists, and are skipped when that call fails.
     */
    private suspend fun searchMovies(query: String): SearchResult = coroutineScope {
        val named = async { http.get(Wikidata.searchUrl(query))?.let(Wikidata::parseSearch) }
        val made = async { http.get(Wikidata.creatorsUrl(query))?.let(Wikidata::parseCreators).orEmpty() }
        val makers = made.await()
        val ids = (makers.keys + (named.await() ?: return@coroutineScope SearchResult.Failed)).take(MAX_FILMS)
        if (ids.isEmpty()) return@coroutineScope SearchResult.Found(emptyList())
        val films = http.get(Wikidata.detailsUrl(ids))?.let(Wikidata::parseDetails) ?: return@coroutineScope SearchResult.Failed
        val titles = films.mapNotNull(Wikidata::articleTitle)
        val intros = if (titles.isEmpty()) emptyMap() else http.get(Wikipedia.extractsUrl(titles))?.let(Wikipedia::parseExtracts).orEmpty()
        SearchResult.Found(films.map { film ->
            film.copy(description = intros[Wikidata.articleTitle(film)] ?: film.description, foundBy = makers[film.sourceId].orEmpty())
        })
    }

    /**
     * The shows named like the words, then the shows of up to two people named like them, as
     * actors or as creators, writers and producers, the best known first. The people's calls
     * only add to the list, so one of them failing is logged and nothing more.
     */
    private suspend fun searchSeries(query: String): SearchResult = coroutineScope {
        val shows = async { http.get(Tvmaze.searchUrl(query)) }
        val people = async { http.get(Tvmaze.peopleUrl(query))?.let { Tvmaze.parsePeople(it, query) }.orEmpty() }
        val credits = people.await()
            .flatMap { (id, name) ->
                listOf("cast", "crew").map { kind -> async { http.get(Tvmaze.creditsUrl(id, kind))?.let { Tvmaze.parseCredits(it, name) }.orEmpty() } }
            }
            .awaitAll().flatten().sortedByDescending { (weight, _) -> weight }.map { (_, show) -> show }
        val body = shows.await() ?: return@coroutineScope SearchResult.Failed
        SearchResult.Found((Tvmaze.parse(body) + credits).distinctBy { it.sourceId })
    }

    /** The games of a developer, publisher or person whose name the words are, then the games named like them. */
    private suspend fun searchGames(query: String, key: String): SearchResult = coroutineScope {
        val named = async { http.get(Rawg.searchUrl(query, key)) }
        val slug = Rawg.slug(query)
        val made = if (slug.isEmpty()) emptyList() else Rawg.MAKER_FIELDS.map { (field, role) ->
            async { http.get(Rawg.byMakerUrl(field, slug, key))?.let(Rawg::parseMaker).orEmpty().map { it.copy(foundBy = "$role: $query") } }
        }
        val body = named.await() ?: return@coroutineScope SearchResult.Failed
        SearchResult.Found((made.awaitAll().flatten() + Rawg.parse(body)).distinctBy { it.sourceId })
    }

    private suspend fun searchBgg(query: String, token: String): SearchResult {
        val headers = Bgg.headers(token)
        val ids = http.get(Bgg.searchUrl(query), headers)?.let(Bgg::parseSearch) ?: return SearchResult.Failed
        if (ids.isEmpty()) return SearchResult.Found(emptyList())
        return fetch(Bgg.thingUrl(ids.take(12)), headers) { Bgg.parseThings(it) }
    }

    private suspend fun fetch(url: String, headers: Map<String, String> = emptyMap(), parse: (String) -> List<ItemDraft>): SearchResult {
        val body = http.get(url, headers) ?: return SearchResult.Failed
        return SearchResult.Found(parse(body))
    }

    private inline fun withKey(key: String, block: (String) -> SearchResult): SearchResult =
        if (key.isBlank()) SearchResult.NeedsKey else block(key)

    private companion object {
        const val TAG = "Metadata"

        /** Films per search: the title list and the makers' list together, before the facts query. */
        const val MAX_FILMS = 40
    }
}

/**
 * Each result whose title is not the words says which of its facts is: "Author: Stephen King",
 * "Label: Motown", "Subject: Greek mythology". A result that a site already explained keeps its
 * reason, and one that nothing explains (the words were in its description) stays as it is.
 */
internal fun explain(drafts: List<ItemDraft>, query: String): List<ItemDraft> {
    val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    fun String.hasAll() = lowercase().let { text -> words.all { it in text } }
    return drafts.map { draft ->
        if (draft.foundBy.isNotBlank() || draft.title.hasAll()) return@map draft
        draft.details.firstNotNullOfOrNull { (fact, values) ->
            values.split(", ").firstOrNull { !it.startsWith("http") && it.hasAll() }?.let { "${fact.singular()}: $it" }
        }?.let { draft.copy(foundBy = it) } ?: draft
    }
}

/** "Authors" to "Author", "Countries" to "Country"; "Status" stays. */
private fun String.singular(): String = when {
    endsWith("ies") -> dropLast(3) + "y"
    endsWith("s") && !endsWith("ss") && !endsWith("us") -> dropLast(1)
    else -> this
}

/** An EAN-8, UPC, EAN-13, GTIN-14 or ISBN typed in, spaces and hyphens allowed; null for words. */
internal fun typedBarcode(query: String): String? =
    query.replace(Regex("[\\s-]"), "").uppercase().takeIf { it.matches(BARCODE) }

private val BARCODE = Regex("\\d{8}|\\d{9}[\\dX]|\\d{12,14}")
