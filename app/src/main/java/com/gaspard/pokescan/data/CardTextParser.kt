package com.gaspard.pokescan.data

import java.text.Normalizer

/** Lit le texte reconnu par la caméra pour en extraire le numéro de carte (ex. « 025/165 »). */
object CardTextParser {
    private val numberRegex = Regex("""(?<!\d)(\d{1,3})\s?/\s?(\d{2,3})(?!\d)""")

    data class Detected(val number: String, val total: Int) {
        val label: String get() = "$number/$total"
    }

    fun detect(rawText: String): Detected? {
        // Corrige les confusions fréquentes de l'OCR autour du « / ».
        val text = rawText.replace('O', '0').replace('o', '0').replace('|', '/').replace('l', '1')
        val match = numberRegex.findAll(text).lastOrNull() ?: return null
        val number = match.groupValues[1]
        val total = match.groupValues[2].toIntOrNull() ?: return null
        if (total < 10 || (number.toIntOrNull() ?: 0) == 0) return null
        return Detected(number, total)
    }

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

    /** Parmi plusieurs cartes ayant le même numéro, garde celle dont le nom apparaît sur la photo. */
    fun bestMatch(cards: List<CardInfo>, rawText: String): CardInfo? {
        val t = normalize(rawText)
        return cards.firstOrNull { t.contains(normalize(it.name)) }
            ?: cards.firstOrNull { c ->
                normalize(c.name).split(" ", "-").filter { it.length >= 4 }.any { t.contains(it) }
            }
    }
}
