package com.gaspard.pokescan.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

data class SaleItem(
    val id: String = UUID.randomUUID().toString(),
    val cardId: String,
    val name: String,
    val setName: String,
    val number: String,
    val imageUrl: String?,
    val variant: String,
    val language: String = "fr",
    val condition: String,
    val quantity: Int,
    val suggested: Double?,
    val myPrice: Double,
    val listed: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
)

/** Liste « À vendre », enregistrée sur le téléphone (fichier JSON privé de l'app). */
class SaleRepository(context: Context) {
    private val file = File(context.filesDir, "ventes.json")
    private val prefs = context.getSharedPreferences("pokescan", Context.MODE_PRIVATE)
    val items = mutableStateListOf<SaleItem>()

    init {
        load()
    }

    private fun load() {
        runCatching {
            if (!file.exists()) return
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) items.add(fromJson(arr.getJSONObject(i)))
        }
    }

    private fun save() {
        val arr = JSONArray()
        items.forEach { arr.put(toJson(it)) }
        file.writeText(arr.toString())
    }

    fun add(item: SaleItem) {
        items.add(0, item)
        save()
    }

    fun update(item: SaleItem) {
        val i = items.indexOfFirst { it.id == item.id }
        if (i >= 0) {
            items[i] = item
            save()
        }
    }

    /** Langue des cartes choisie dans le scanner (mémorisée). */
    var language: String
        get() = prefs.getString("lang", "fr") ?: "fr"
        set(v) { prefs.edit().putString("lang", v).apply() }

    fun remove(id: String) {
        items.removeAll { it.id == id }
        save()
    }

    fun toCsv(): String {
        val sb = StringBuilder("Nom;Extension;Numéro;Langue;Variante;État;Quantité;Prix conseillé (€);Mon prix (€)\n")
        items.forEach {
            sb.append(listOf(
                it.name, it.setName, it.number, TcgdexApi.LANGUAGES[it.language] ?: it.language, it.variant, it.condition, it.quantity.toString(),
                it.suggested?.let { p -> String.format(Locale.FRANCE, "%.2f", p) } ?: "",
                String.format(Locale.FRANCE, "%.2f", it.myPrice),
            ).joinToString(";") { s -> s.replace(";", ",") }).append('\n')
        }
        return sb.toString()
    }

    private fun toJson(i: SaleItem) = JSONObject().apply {
        put("id", i.id); put("cardId", i.cardId); put("name", i.name); put("setName", i.setName)
        put("number", i.number); put("imageUrl", i.imageUrl ?: ""); put("variant", i.variant); put("language", i.language)
        put("condition", i.condition); put("quantity", i.quantity)
        put("suggested", i.suggested ?: -1.0); put("myPrice", i.myPrice); put("listed", i.listed); put("addedAt", i.addedAt)
    }

    private fun fromJson(o: JSONObject) = SaleItem(
        id = o.getString("id"),
        cardId = o.getString("cardId"),
        name = o.optString("name"),
        setName = o.optString("setName"),
        number = o.optString("number"),
        imageUrl = o.optString("imageUrl").takeIf { it.isNotBlank() },
        variant = o.optString("variant", CardInfo.VARIANT_NORMAL),
        language = o.optString("language", "fr"),
        condition = o.optString("condition", "NM"),
        quantity = o.optInt("quantity", 1),
        suggested = o.optDouble("suggested", -1.0).takeIf { it > 0 },
        myPrice = o.optDouble("myPrice", 0.0),
        listed = o.optBoolean("listed", false),
        addedAt = o.optLong("addedAt"),
    )
}
