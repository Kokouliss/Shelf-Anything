package com.kokouliss.shelfanything.core.domain.model

import java.text.Normalizer

/** True when [query] is in the title or the creator, whatever the case or the accents: "καβαφης" finds "Καβάφης". A blank query matches all. */
fun Item.matches(query: String): Boolean {
    val wanted = fold(query)
    return wanted.isBlank() || wanted in fold(title) || wanted in fold(creator)
}

private val MARKS = Regex("\\p{Mn}+")

private fun fold(text: String): String = MARKS.replace(Normalizer.normalize(text.trim(), Normalizer.Form.NFD), "").lowercase()
