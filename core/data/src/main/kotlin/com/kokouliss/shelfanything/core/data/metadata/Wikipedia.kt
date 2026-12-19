package com.kokouliss.shelfanything.core.data.metadata

/** The opening paragraphs of English Wikipedia articles (CC BY-SA), for the films Wikidata found. No key. */
internal object Wikipedia {
    /** Up to twenty titles in one call, which is the API's limit for introductions. */
    fun extractsUrl(titles: List<String>): String =
        "https://en.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&exlimit=20&redirects=1" +
            "&format=json&formatversion=2&titles=${titles.take(20).joinToString("|").encode()}"

    /** Article title to its introduction; articles that do not exist are left out. */
    fun parseExtracts(body: String): Map<String, String> = body.toJson()["query"]["pages"].objects().mapNotNull { page ->
        val title = page["title"].string() ?: return@mapNotNull null
        val text = page["extract"].string()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        title to text
    }.toMap()
}
