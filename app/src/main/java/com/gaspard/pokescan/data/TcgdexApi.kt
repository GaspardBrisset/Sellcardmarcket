package com.gaspard.pokescan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Prix Cardmarket (EUR) d'une variante, carte brute non gradée. */
data class Prices(
    val trend: Double?,
    val avg: Double?,
    val low: Double?,
    val avg1: Double?,
    val avg7: Double?,
    val avg30: Double?,
) {
    /** Prix conseillé : la tendance Cardmarket, sinon les moyennes. */
    val suggested: Double? get() = trend ?: avg30 ?: avg7 ?: avg
    val isEmpty: Boolean get() = listOf(trend, avg, low, avg1, avg7, avg30).all { it == null }
}

data class CardInfo(
    val lang: String,
    val id: String,
    val localId: String,
    val name: String,
    val setId: String,
    val setName: String,
    val setOfficial: Int?,
    val rarity: String?,
    val imageUrl: String?,
    val hasNormal: Boolean,
    val hasReverse: Boolean,
    val hasHolo: Boolean,
    val standard: Prices?,
    val holo: Prices?,
    val priceUpdated: String?,
) {
    val numberLabel: String get() = if (setOfficial != null) "$localId/$setOfficial" else localId

    /** Variantes proposées à l'utilisateur. */
    val variants: List<String>
        get() = buildList {
            if (hasNormal || (!hasReverse && !hasHolo)) add(VARIANT_NORMAL)
            if (hasReverse) add(VARIANT_REVERSE)
            if (hasHolo) add(VARIANT_HOLO)
        }

    fun pricesFor(variant: String): Prices? = when (variant) {
        VARIANT_NORMAL -> standard ?: if (!hasNormal) holo else null
        else -> holo ?: if (!hasNormal) standard else null
    }

    companion object {
        const val VARIANT_NORMAL = "Normale"
        const val VARIANT_REVERSE = "Reverse"
        const val VARIANT_HOLO = "Holo"
    }
}

data class SetBrief(val id: String, val name: String, val official: Int, val total: Int)
data class CardBrief(val id: String, val localId: String, val name: String, val imageUrl: String?)

/** Accès à l'API gratuite TCGdex (cartes en français + prix Cardmarket). */
object TcgdexApi {
    private const val BASE = "https://api.tcgdex.net/v2"
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Langues proposées (code TCGdex → libellé). */
    val LANGUAGES = linkedMapOf(
        "fr" to "Français",
        "en" to "English",
        "de" to "Deutsch",
        "it" to "Italiano",
        "es" to "Español",
        "pt" to "Português",
    )

    private val setsCache = java.util.concurrent.ConcurrentHashMap<String, List<SetBrief>>()

    private suspend fun get(path: String): String? = withContext(Dispatchers.IO) {
        try {
            client.newCall(Request.Builder().url(BASE + path).build()).execute().use { r ->
                if (!r.isSuccessful) android.util.Log.w("PokeScan", "HTTP ${r.code} $path")
                if (r.isSuccessful) r.body?.string() else null
            }
        } catch (e: Exception) {
            android.util.Log.w("PokeScan", "Erreur réseau $path : $e")
            null
        }
    }

    suspend fun sets(lang: String): List<SetBrief> {
        setsCache[lang]?.let { return it }
        val body = get("/$lang/sets") ?: return emptyList()
        val list = runCatching {
            val arr = JSONArray(body)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val cc = o.optJSONObject("cardCount") ?: return@mapNotNull null
                SetBrief(o.getString("id"), o.optString("name"), cc.optInt("official"), cc.optInt("total"))
            }
        }.getOrDefault(emptyList())
        if (list.isNotEmpty()) setsCache[lang] = list
        return list
    }

    private fun JSONObject.dbl(k: String): Double? {
        if (!has(k) || isNull(k)) return null
        val v = optDouble(k)
        return if (v.isNaN() || v <= 0.0) null else v
    }

    private fun parsePrices(cm: JSONObject?, suffix: String): Prices? {
        if (cm == null) return null
        val p = Prices(
            trend = cm.dbl("trend$suffix"),
            avg = cm.dbl("avg$suffix"),
            low = cm.dbl("low$suffix"),
            avg1 = cm.dbl("avg1$suffix"),
            avg7 = cm.dbl("avg7$suffix"),
            avg30 = cm.dbl("avg30$suffix"),
        )
        return if (p.isEmpty) null else p
    }

    private fun parseCard(lang: String, o: JSONObject, pricingOverride: JSONObject? = null): CardInfo {
        val set = o.optJSONObject("set")
        val v = o.optJSONObject("variants")
        val cm = (pricingOverride ?: o.optJSONObject("pricing"))?.optJSONObject("cardmarket")
        val image = o.optString("image").takeIf { it.isNotBlank() }?.let { "$it/high.webp" }
        return CardInfo(
            lang = lang,
            id = o.getString("id"),
            localId = o.optString("localId"),
            name = o.optString("name"),
            setId = set?.optString("id") ?: "",
            setName = set?.optString("name") ?: "",
            setOfficial = set?.optJSONObject("cardCount")?.optInt("official")?.takeIf { it > 0 },
            rarity = o.optString("rarity").takeIf { it.isNotBlank() },
            imageUrl = image,
            hasNormal = v?.optBoolean("normal", true) ?: true,
            hasReverse = v?.optBoolean("reverse", false) ?: false,
            hasHolo = v?.optBoolean("holo", false) ?: false,
            standard = parsePrices(cm, ""),
            holo = parsePrices(cm, "-holo"),
            priceUpdated = cm?.optString("updated")?.takeIf { it.isNotBlank() },
        )
    }

    /** Si la fiche française n'a pas de prix, on reprend ceux de la fiche anglaise (même id). */
    /** Si la fiche n'a pas de prix dans cette langue, on reprend ceux de la fiche anglaise (même id). */
    private suspend fun withPricing(lang: String, o: JSONObject): CardInfo {
        val card = parseCard(lang, o)
        if (card.standard != null || card.holo != null || lang == "en") return card
        val en = get("/en/cards/${card.id}") ?: return card
        val pricing = runCatching { JSONObject(en).optJSONObject("pricing") }.getOrNull() ?: return card
        return parseCard(lang, o, pricing)
    }

    suspend fun card(id: String, lang: String): CardInfo? {
        val body = get("/$lang/cards/$id") ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return runCatching { withPricing(lang, json) }
            .onFailure { android.util.Log.w("PokeScan", "Lecture carte $id ($lang) : $it") }
            .getOrNull()
    }

    private suspend fun cardInSet(lang: String, setId: String, localId: String): CardInfo? {
        val body = get("/$lang/sets/$setId/$localId") ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return runCatching { withPricing(lang, json) }.getOrNull()
    }

    /** Cherche une carte par son numéro imprimé (ex. 25 et 165 pour « 025/165 »). */
    suspend fun findByNumber(number: String, total: Int, lang: String): List<CardInfo> = coroutineScope {
        val all = sets(lang)
        var candidates = all.filter { it.official == total }
        if (candidates.isEmpty()) candidates = all.filter { it.total == total }
        candidates = candidates.takeLast(20)
        val n = number.trimStart('0').ifEmpty { "0" }
        val ids = listOf(number, n, n.padStart(3, '0'), n.padStart(2, '0')).distinct()
        candidates.map { s ->
            async {
                for (lid in ids) {
                    val c = cardInSet(lang, s.id, lid)
                    if (c != null) return@async c
                }
                null
            }
        }.awaitAll().filterNotNull().reversed()
    }

    suspend fun searchByName(query: String, lang: String): List<CardBrief> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val body = get("/$lang/cards?name=$q") ?: return emptyList()
        return runCatching {
            val arr = JSONArray(body)
            (0 until minOf(arr.length(), 60)).map { i ->
                val o = arr.getJSONObject(i)
                CardBrief(
                    id = o.getString("id"),
                    localId = o.optString("localId"),
                    name = o.optString("name"),
                    imageUrl = o.optString("image").takeIf { it.isNotBlank() }?.let { "$it/low.webp" },
                )
            }.reversed()
        }.getOrDefault(emptyList())
    }

    fun cardmarketUrl(name: String): String =
        "https://www.cardmarket.com/fr/Pokemon/Products/Search?searchString=" +
            URLEncoder.encode(name, "UTF-8")
}
