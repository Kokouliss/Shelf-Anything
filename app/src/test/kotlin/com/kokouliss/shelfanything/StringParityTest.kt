package com.kokouliss.shelfanything

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * English and Greek are two drafts of the same app: every module's values-el/strings.xml names the
 * same keys as its values/strings.xml, and each Greek text keeps the placeholders of the English
 * one. Otherwise a screen falls back to English, or crashes in Greek on a missing %1$s.
 */
class StringParityTest {

    /** The repository, found from the module the test runs in. */
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

    @Test
    fun greekAndEnglishNameTheSameKeysWithTheSamePlaceholders() {
        val englishFiles = root.walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.name == "strings.xml" && it.parentFile.name == "values" }
            .toList()
        assertTrue(englishFiles.size >= 4, "Expected the string files of every module, found ${englishFiles.size}")
        for (englishFile in englishFiles) {
            val module = englishFile.relativeTo(root).path.substringBefore("/src/")
            val english = entries(englishFile)
            val greek = entries(File(englishFile.parentFile.parentFile, "values-el/strings.xml"))
            assertEquals(english.keys, greek.keys, "$module: the Greek keys differ from the English ones")
            for ((name, text) in english) {
                assertEquals(placeholders(text), placeholders(greek.getValue(name)), "$module/$name: the placeholders differ")
            }
        }
    }

    /** Each translatable string, plurals or string-array of [file], by name, with its text. */
    private fun entries(file: File): Map<String, String> =
        Regex("""<(string|plurals|string-array)\s+([^>]*?)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .filter { "translatable=\"false\"" !in it.groupValues[2] }
            .associate { Regex("""name="([^"]+)"""").find(it.groupValues[2])!!.groupValues[1] to it.groupValues[3] }

    private fun placeholders(text: String): Set<String> = Regex("""%\d+\$[sd]""").findAll(text).map { it.value }.toSet()
}
