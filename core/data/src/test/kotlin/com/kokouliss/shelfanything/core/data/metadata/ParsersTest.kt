package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.domain.model.ItemDraft
import com.kokouliss.shelfanything.core.domain.model.Shelf
import java.net.URLDecoder
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Each site's answer, cut down to the fields the app reads, in the shape the site sent on 2026-11-25. */
class ParsersTest {

    @Test
    fun openLibraryGivesTitleAuthorYearCoverAndIsbn() {
        val body = """{"docs":[{"author_name":["Frank Herbert"],"cover_i":11481354,"edition_count":155,"first_publish_year":1965,
            "isbn":["0340960191","9780340960196"],"key":"/works/OL893415W","title":"Dune","publisher":["Ace","Hodder"],
            "number_of_pages_median":604,"language":["eng","ger"],"subject":["Science fiction","Deserts"]},{"key":"/works/x"}]}"""
        val books = OpenLibrary.parse(body, Shelf.BOOKS)
        assertEquals(1, books.size)
        val dune = books[0]
        assertEquals("Dune", dune.title)
        assertEquals("Frank Herbert", dune.creator)
        assertEquals(1965, dune.year)
        assertEquals("https://covers.openlibrary.org/b/id/11481354-M.jpg", dune.coverUrl)
        assertEquals("9780340960196", dune.barcode)
        assertEquals("/works/OL893415W", dune.sourceId)
        assertEquals("604", dune.details["Pages"])
        assertEquals("Science fiction, Deserts", dune.details["Subjects"])
    }

    @Test
    fun tvmazeGivesNetworkYearAndPlainSummary() {
        val body = """[{"score":0.9,"show":{"id":123,"url":"https://www.tvmaze.com/shows/123/lost","name":"Lost","genres":["Drama"],
            "status":"Ended","averageRuntime":60,"premiered":"2004-09-22","ended":"2010-05-23","rating":{"average":8.2},
            "network":{"name":"ABC"},"webChannel":null,"externals":{"imdb":"tt0411008"},
            "image":{"medium":"https://static.tvmaze.com/m.jpg"},"summary":"<p>Out of the <b>blackness</b>.</p>"}}]"""
        val lost = Tvmaze.parse(body).single()
        assertEquals("Lost", lost.title)
        assertEquals("ABC", lost.creator)
        assertEquals(2004, lost.year)
        assertEquals("Out of the blackness.", lost.description)
        assertEquals("https://www.imdb.com/title/tt0411008/", lost.details["IMDb"])
        assertNull(lost.details["Web channel"])
    }

    @Test
    fun musicBrainzGivesArtistsLabelsAndCoverArtLink() {
        val body = """{"releases":[{"id":"abc-123","title":"Abbey Road","date":"1969-09-26","country":"GB","barcode":"5099969943515",
            "status":"Official","packaging":"Jewel Case","track-count":17,"artist-credit":[{"name":"The Beatles"}],
            "label-info":[{"catalog-number":"PCS 7088","label":{"name":"Apple Records"}}],"media":[{"format":"12\" Vinyl"}]}]}"""
        val album = MusicBrainz.parse(body, Shelf.VINYL).single()
        assertEquals("The Beatles", album.creator)
        assertEquals(1969, album.year)
        assertEquals("https://coverartarchive.org/release/abc-123/front-250", album.coverUrl)
        assertEquals("5099969943515", album.barcode)
        assertEquals("Apple Records", album.details["Labels"])
    }

    @Test
    fun aniListGivesEnglishTitleStudioYearCoverAndReadableDetails() {
        val body = """{"data":{"Page":{"media":[{"id":16498,"format":"TV","status":"FINISHED","episodes":25,"duration":24,
            "season":"SPRING","seasonYear":2013,"averageScore":84,"genres":["Action","Drama"],"siteUrl":"https://anilist.co/anime/16498",
            "source":"MANGA","title":{"romaji":"Shingeki no Kyojin","english":"Attack on Titan","native":"進撃の巨人"},
            "startDate":{"year":2013,"month":4,"day":7},"endDate":{"year":2013,"month":9,"day":28},
            "studios":{"nodes":[{"name":"WIT STUDIO"}]},"coverImage":{"large":"https://s4.anilist.co/large.jpg"},
            "description":"Several hundred years ago<br><br>humans were <i>nearly</i> exterminated."},
            {"id":1,"title":{"romaji":null,"english":null,"native":"x"}}]}}}"""
        val anime = AniList.parse(body)
        assertEquals(1, anime.size)
        val aot = anime[0]
        assertEquals("Attack on Titan", aot.title)
        assertEquals("WIT STUDIO", aot.creator)
        assertEquals(2013, aot.year)
        assertEquals("https://s4.anilist.co/large.jpg", aot.coverUrl)
        assertEquals("anilist", aot.source)
        assertEquals("16498", aot.sourceId)
        assertEquals("Several hundred years ago\n\nhumans were nearly exterminated.", aot.description)
        assertEquals("Shingeki no Kyojin", aot.details["Romaji title"])
        assertEquals("TV", aot.details["Type"])
        assertEquals("Finished", aot.details["Status"])
        assertEquals("2013-04-07 to 2013-09-28", aot.details["Aired"])
        assertEquals("Spring, 2013", aot.details["Season"])
        assertEquals("84 / 100", aot.details["Score"])
        assertEquals("Manga", aot.details["Source"])
        assertTrue(AniList.searchBody("Attack on \"Titan\"").contains("\"search\":\"Attack on \\\"Titan\\\"\""))
    }

    @Test
    fun musicBrainzSearchLooksAtTitleArtistAndLabelAndEscapesLucene() {
        val url = URLDecoder.decode(MusicBrainz.searchUrl("AC/DC Live", Shelf.CDS), "UTF-8")
        assertTrue(url.contains("(release:(ac\\/dc AND live) OR artist:(ac\\/dc AND live) OR label:(ac\\/dc AND live)) AND format:CD"), url)
    }

    @Test
    fun musicBrainzFuzzySearchLetsWordsOfFourLettersBeOff() {
        val url = URLDecoder.decode(MusicBrainz.searchUrl("linkin paek", Shelf.CDS, fuzzy = true), "UTF-8")
        assertTrue(url.contains("release:(linkin~ AND paek~)"), url)
        val short = URLDecoder.decode(MusicBrainz.searchUrl("the cure", Shelf.CDS, fuzzy = true), "UTF-8")
        assertTrue(short.contains("release:(the AND cure~)"), short)
    }

    @Test
    fun musicBrainzSearchFiltersByTheShelfFormat() {
        assertTrue(MusicBrainz.searchUrl("abbey road", Shelf.CASSETTES).contains("Cassette"))
    }

    @Test
    fun wikidataSearchGivesTheFilmIdsAndOnlyThoseGoIntoTheQuery() {
        val body = """{"query":{"search":[{"ns":0,"title":"Q103569","snippet":"1979 film"},{"ns":120,"title":"Property:P31"}]}}"""
        assertEquals(listOf("Q103569"), Wikidata.parseSearch(body))
        val query = URLDecoder.decode(Wikidata.detailsUrl(listOf("Q103569", "Q1 } DROP")), "UTF-8")
        assertTrue(query.contains("VALUES ?film { wd:Q103569 }"))
    }

    @Test
    fun wikidataFilmsGiveDirectorYearCommonsPictureAndLinks() {
        val body = """{"results":{"bindings":[{"film":{"type":"uri","value":"http://www.wikidata.org/entity/Q155163"},
            "filmLabel":{"xml:lang":"en","type":"literal","value":"Alien vs. Predator"},
            "filmDescription":{"xml:lang":"en","type":"literal","value":"2004 film directed by Paul W. S. Anderson"},
            "sitelinks":{"type":"literal","value":"46"},"released":{"type":"literal","value":"2004-08-13T00:00:00Z"},
            "minutes":{"type":"literal","value":"100"},"imdb":{"type":"literal","value":"tt0370263"},
            "image":{"type":"uri","value":"http://commons.wikimedia.org/wiki/Special:FilePath/DragonCon-AlienVsPredator.jpg"},
            "article":{"xml:lang":"en","type":"literal","value":"Alien vs. Predator (film)"},
            "directors":{"type":"literal","value":"Paul W. S. Anderson"},"genres":{"type":"literal","value":"science fiction film|horror film"},
            "countries":{"type":"literal","value":"United States|Canada"},"languages":{"type":"literal","value":"English"}},
            {"film":{"type":"uri","value":"http://www.wikidata.org/entity/Q1"},"filmLabel":{"type":"literal","value":"Q1"},
            "sitelinks":{"type":"literal","value":"0"},"directors":{"type":"literal","value":""}}]}}"""
        val avp = Wikidata.parseDetails(body).single()
        assertEquals("Alien vs. Predator", avp.title)
        assertEquals("Paul W. S. Anderson", avp.creator)
        assertEquals(2004, avp.year)
        assertEquals("Q155163", avp.sourceId)
        assertEquals("2004 film directed by Paul W. S. Anderson", avp.description)
        assertEquals("https://commons.wikimedia.org/wiki/Special:FilePath/DragonCon-AlienVsPredator.jpg?width=342", avp.coverUrl)
        assertEquals("100 min", avp.details["Runtime"])
        assertEquals("science fiction film, horror film", avp.details["Genres"])
        assertEquals("https://www.imdb.com/title/tt0370263/", avp.details["IMDb"])
        assertEquals("https://en.wikipedia.org/wiki/Alien_vs._Predator_%28film%29", avp.details["Wikipedia"])
        assertEquals("https://commons.wikimedia.org/wiki/File:DragonCon-AlienVsPredator.jpg", avp.details["Picture"])
        assertEquals("Alien vs. Predator (film)", Wikidata.articleTitle(avp))
    }

    @Test
    fun wikipediaIntrosAreKeyedByArticleTitleAndMissingPagesAreLeftOut() {
        val body = """{"query":{"pages":[{"pageid":1,"title":"Alien (film)","extract":"Alien is a 1979 film.\n\nIt was directed by Ridley Scott."},
            {"title":"Nope","missing":true}]}}"""
        val intros = Wikipedia.parseExtracts(body)
        assertEquals(mapOf("Alien (film)" to "Alien is a 1979 film.\n\nIt was directed by Ridley Scott."), intros)
        assertTrue(Wikipedia.extractsUrl(listOf("Alien (film)", "Alien 3")).contains("titles=Alien+%28film%29%7CAlien+3"))
    }

    @Test
    fun bggThingsGiveDesignersPlayersAndRating() {
        val body = """<?xml version="1.0" encoding="utf-8"?><items><item type="boardgame" id="13">
            <thumbnail>https://cf.geekdo-images.com/t.jpg</thumbnail><image>https://cf.geekdo-images.com/i.jpg</image>
            <name type="alternate" value="Catan" /><name type="primary" value="CATAN" />
            <description>Settle &amp; trade.</description><yearpublished value="1995" />
            <minplayers value="3" /><maxplayers value="4" /><playingtime value="120" /><minage value="10" />
            <link type="boardgamedesigner" id="11" value="Klaus Teuber" /><link type="boardgamepublisher" id="1" value="KOSMOS" />
            <statistics page="1"><ratings><average value="7.09" /></ratings></statistics></item></items>"""
        val catan = Bgg.parseThings(body).single()
        assertEquals("CATAN", catan.title)
        assertEquals("Klaus Teuber", catan.creator)
        assertEquals(1995, catan.year)
        assertEquals("3 to 4", catan.details["Players"])
        assertEquals("7.1 / 10", catan.details["Rating"])
        assertEquals("Settle & trade.", catan.description)
        assertEquals(listOf("13"), Bgg.parseSearch("""<items><item id="13"><name value="Catan"/></item></items>"""))
    }

    @Test
    fun upcTitleLosesTheDiscAndEditionWords() {
        assertEquals("Alien", UpcItemDb.workTitle("Alien (Blu-ray) [Region B] - Steelbook Edition"))
        assertEquals("The Legend of Zelda", UpcItemDb.workTitle("The Legend of Zelda - Nintendo Switch"))
    }

    @Test
    fun tvmazePeopleMustHaveEveryWordTypedAndAtMostTwoAreTaken() {
        val body = """[{"score":0.5,"person":{"id":1,"name":"Cranston Brect"}},{"score":0.5,"person":{"id":2,"name":"Bryan Cranston"}},
            {"score":0.4,"person":{"id":3,"name":"Bryan Crane"}},{"score":0.3,"person":{"id":4,"name":"Bryan Cranston Jr"}},{"score":0.1}]"""
        assertEquals(listOf("2" to "Bryan Cranston", "4" to "Bryan Cranston Jr"), Tvmaze.parsePeople(body, " bryan  cranston"))
        assertEquals(listOf("1", "2"), Tvmaze.parsePeople(body, "Cranston").map { it.first })
        assertTrue(Tvmaze.parsePeople(body, "Breaking Bad").isEmpty())
    }

    @Test
    fun tvmazeCreditsGiveTheEmbeddedShowWithItsWeightAndWhoItWasFoundBy() {
        val body = """[{"type":"Creator","_embedded":{"show":{"id":169,"name":"Breaking Bad","weight":100,"premiered":"2008-01-20","network":{"name":"AMC"}}}},
            {"self":false,"voice":false,"_embedded":{"show":{"id":734,"name":"Battle Creek","weight":93}}},{"type":"Nothing"}]"""
        val credits = Tvmaze.parseCredits(body, "Vince Gilligan")
        assertEquals(listOf(100 to "Breaking Bad", 93 to "Battle Creek"), credits.map { (weight, show) -> weight to show.title })
        assertEquals(listOf("Creator: Vince Gilligan", "Actor: Vince Gilligan"), credits.map { it.second.foundBy })
        assertEquals("AMC", credits[0].second.creator)
        assertEquals(2008, credits[0].second.year)
        assertTrue(Tvmaze.creditsUrl("31025", "crew").endsWith("/people/31025/crewcredits?embed=show"))
    }

    @Test
    fun aniListJoinsTitleStudioStaffAndCharacterMatchesOnceEachWithoutMangaOrAdultTitles() {
        fun anime(id: Int, title: String) = """{"id":$id,"type":"ANIME","isAdult":false,"title":{"english":"$title"}}"""
        val body = """{"data":{
            "Page":{"media":[${anime(1, "Whisper of the Heart")}]},
            "studios":{"studios":[{"name":"Studio Ghibli","media":{"nodes":[${anime(2, "Spirited Away")},${anime(1, "Whisper of the Heart")},
                {"id":9,"type":"MANGA","isAdult":false,"title":{"english":"Nausicaa"}}]}}]},
            "staff":{"staff":[{"name":{"full":"Hayao Miyazaki"},
                "staffMedia":{"edges":[{"staffRole":"Director (ep 1-5)","node":${anime(3, "Howl's Moving Castle")}}]},
                "characterMedia":{"nodes":[${anime(5, "Mei and the Kittenbus")}]}}]},
            "characters":{"characters":[{"name":{"full":"Levi"},"media":{"nodes":[${anime(4, "Attack on Titan")},{"id":8,"type":"ANIME","isAdult":true,"title":{"english":"Nope"}}]}}]}}}"""
        val found = AniList.parse(body)
        assertEquals(
            listOf("Whisper of the Heart", "Spirited Away", "Howl's Moving Castle", "Attack on Titan", "Mei and the Kittenbus"),
            found.map { it.title },
        )
        assertEquals(
            listOf("", "Studio: Studio Ghibli", "Director: Hayao Miyazaki", "Character: Levi", "Voice: Hayao Miyazaki"),
            found.map { it.foundBy },
        )
        val request = AniList.searchBody("Ghibli")
        assertTrue(request.contains("studios(search: \$search)") && request.contains("characters(search: \$search)"), request)
    }

    @Test
    fun wikidataCreatorQueryKeepsTheWordsInsideOneStringAndGivesFilmIds() {
        val query = URLDecoder.decode(Wikidata.creatorsUrl("Tom \"Hanks\" } DROP"), "UTF-8")
        assertTrue(query.contains("""mwapi:search "Tom \"Hanks\" } DROP"; mwapi:language"""), query)
        assertTrue(query.contains("""{ ?film wdt:P161 ?who . BIND(0 AS ?rank) BIND("Actor" AS ?role) } UNION { ?film wdt:P57 ?who ."""), query)
        val body = """{"results":{"bindings":[
            {"film":{"type":"uri","value":"http://www.wikidata.org/entity/Q134773"},"role":{"value":"Actor"},"whoLabel":{"value":"Tom Hanks"}},
            {"film":{"type":"uri","value":"http://www.wikidata.org/entity/Q134773"},"role":{"value":"Producer"},"whoLabel":{"value":"Tom Hanks"}},
            {"film":{"type":"uri","value":"http://www.wikidata.org/entity/Q47703"},"role":{"value":"Actor"},"whoLabel":{"value":"Al Pacino"}},
            {"film":{"type":"uri","value":"http://www.wikidata.org/entity/P31"}}]}}"""
        assertEquals(mapOf("Q134773" to "Actor: Tom Hanks", "Q47703" to "Actor: Al Pacino"), Wikidata.parseCreators(body))
    }

    @Test
    fun rawgMakerSlugIsTheNameTypedAndAWholeCatalogueAnswerIsDropped() {
        assertEquals("naughty-dog", Rawg.slug("  Naughty  Dog! "))
        assertEquals("cd-projekt-red", Rawg.slug("CD Projekt RED"))
        assertTrue(Rawg.byMakerUrl("developers", "naughty-dog", "k").contains("&developers=naughty-dog&"))
        val game = """{"id":3498,"name":"Grand Theft Auto V","released":"2013-09-17","platforms":[]}"""
        assertEquals(listOf("Grand Theft Auto V"), Rawg.parseMaker("""{"count":1529,"results":[$game]}""").map { it.title })
        assertTrue(Rawg.parseMaker("""{"count":893401,"results":[$game]}""").isEmpty())
        assertTrue(Rawg.parseMaker("""{"detail":"Not found."}""").isEmpty())
    }

    @Test
    fun resultsSayWhichFactTheWordsMatchedUnlessTheTitleDoes() {
        val king = ItemDraft(Shelf.BOOKS, "It", details = mapOf("Authors" to "Stephen King", "Subjects" to "Horror, Clowns", "Open Library" to "https://openlibrary.org/king"))
        val myths = ItemDraft(Shelf.BOOKS, "Theogony", details = mapOf("Authors" to "Hesiod", "Subjects" to "Poetry, Greek mythology"))
        val titled = ItemDraft(Shelf.BOOKS, "Stephen King Goes to the Movies", details = mapOf("Authors" to "Stephen King"))
        val explained = ItemDraft(Shelf.MOVIES, "Scarface", details = mapOf("Directors" to "Brian De Palma"), foundBy = "Actor: Al Pacino")
        val unexplained = ItemDraft(Shelf.MOVIES, "Heat", details = mapOf("Countries" to "United States"), description = "film with Al Pacino")
        assertEquals(
            listOf("Author: Stephen King", "", "", "Actor: Al Pacino", ""),
            explain(listOf(king, titled, myths, explained, unexplained), "stephen KING").map { it.foundBy },
        )
        assertEquals("Subject: Greek mythology", explain(listOf(myths), "greek mythology").single().foundBy)
        assertEquals("Country: United States", explain(listOf(unexplained), "united states").single().foundBy)
    }

    @Test
    fun typedBarcodesAndIsbnsAreToldFromWords() {
        assertEquals("9780340960196", typedBarcode("978-0-340-96019-6"))
        assertEquals("034096019X", typedBarcode("034096019x"))
        assertEquals("5099969943515", typedBarcode("5099969943515"))
        assertNull(typedBarcode("1984"))
        assertNull(typedBarcode("2001 a space odyssey"))
    }
}
