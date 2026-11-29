package com.gaspard.pokescan.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.gaspard.pokescan.data.SaleItem
import com.gaspard.pokescan.data.SaleRepository
import com.gaspard.pokescan.data.TcgdexApi
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** Une carte à mettre en vente, avec ses noms anglais (Cardmarket référence les cartes en anglais). */
private data class SellJob(val item: SaleItem, val enName: String, val enSet: String)

private val CM_LANG = mapOf("en" to 1, "fr" to 2, "de" to 3, "es" to 4, "it" to 5, "pt" to 8)
private val CM_LANG_EN = mapOf(
    "en" to "English", "fr" to "French", "de" to "German", "es" to "Spanish", "it" to "Italian", "pt" to "Portuguese",
)
private val CONDITION_LONG = mapOf(
    "MT" to "Mint", "NM" to "Near Mint", "EX" to "Excellent", "GD" to "Good",
    "LP" to "Light Played", "PL" to "Played", "PO" to "Poor",
)

private fun searchUrl(job: SellJob) =
    "https://www.cardmarket.com/fr/Pokemon/Products/Search?searchString=" +
        URLEncoder.encode(job.enName, "UTF-8")

private fun itemJson(job: SellJob): String {
    val i = job.item
    return JSONObject().apply {
        put("enName", job.enName)
        put("enSet", job.enSet)
        put("number", i.number.substringBefore('/'))
        put("cmLangId", CM_LANG[i.language] ?: 2)
        put("langLabel", TcgdexApi.LANGUAGES[i.language] ?: "Français")
        put("langLabelEn", CM_LANG_EN[i.language] ?: "French")
        put("condition", i.condition)
        put("conditionLong", CONDITION_LONG[i.condition] ?: "Near Mint")
        put("quantity", i.quantity)
        put("price", i.myPrice)
        put("decimalSep", ",")
        put("reverse", i.variant == "Reverse")
    }.toString()
}

/** Mise en vente en série : ouvre Cardmarket dans l'app et remplit le formulaire de chaque carte. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SellScreen(repo: SaleRepository, items: List<SaleItem>, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val script = remember { ctx.assets.open("cardmarket_fill.js").bufferedReader().use { it.readText() } }
    var jobs by remember { mutableStateOf<List<SellJob>?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Préparation des cartes…") }
    var done by remember { mutableIntStateOf(0) }
    val webHolder = remember { arrayOfNulls<WebView>(1) }
    val submittedFlag = remember { booleanArrayOf(false) }
    // Connexion : on affiche la page d'accueil Cardmarket, puis on reprend la carte une fois connecté.
    val awaitingLogin = remember { booleanArrayOf(false) }

    LaunchedEffect(items) {
        // Cardmarket nomme les cartes en anglais : on récupère le nom anglais de chacune.
        jobs = items.map { item ->
            val en = TcgdexApi.card(item.cardId, "en")
            SellJob(item, en?.name ?: item.name, en?.setName ?: item.setName)
        }
    }

    val current = jobs?.getOrNull(index)
    val currentState by rememberUpdatedState(current)

    fun runFill() {
        val job = currentState ?: return
        val web = webHolder[0] ?: return
        web.evaluateJavascript(script.replace("__ITEM__", itemJson(job))) { raw ->
            val r = raw?.trim('"') ?: ""
            if (r == "login" && !awaitingLogin[0]) {
                awaitingLogin[0] = true
                status = "Connecte-toi à ton compte Cardmarket (une seule fois), en haut de la page."
                web.loadUrl("https://www.cardmarket.com/fr/Pokemon")
                return@evaluateJavascript
            }
            if (r != "login" && awaitingLogin[0]) {
                awaitingLogin[0] = false
                web.loadUrl(searchUrl(job))
                return@evaluateJavascript
            }
            status = when {
                r.startsWith("filled") -> "Formulaire rempli ✓ Vérifie puis appuie sur le bouton de mise en vente de Cardmarket."
                r == "navigating" -> "Carte trouvée, ouverture de sa page…"
                r == "retry" -> "Ouverture du formulaire de vente…"
                r == "choose" -> "Plusieurs versions possibles (encadrées en orange) : touche la bonne."
                r == "login" -> "Connecte-toi à ton compte Cardmarket (une seule fois)."
                r == "nosell" -> "Formulaire de vente introuvable. Es-tu bien connecté ?"
                r == "notfound" -> "Carte introuvable automatiquement : cherche-la puis ouvre sa page."
                else -> "En attente de la page…"
            }
            if (r == "retry") Handler(Looper.getMainLooper()).postDelayed({ runFill() }, 900)
        }
    }

    fun goTo(i: Int) {
        val list = jobs ?: return
        if (i >= list.size) {
            onExit()
            return
        }
        index = i
        submittedFlag[0] = false
        status = "Recherche de ${list[i].enName} sur Cardmarket…"
        webHolder[0]?.loadUrl(searchUrl(list[i]))
    }

    fun markListedAndNext() {
        currentState?.let { repo.update(it.item.copy(listed = true)) }
        done++
        goTo(index + 1)
    }

    BackHandler {
        val web = webHolder[0]
        if (web != null && web.canGoBack()) web.goBack() else onExit()
    }

    Column(Modifier.fillMaxSize()) {
        // Bandeau : carte en cours
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val total = jobs?.size ?: items.size
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Mise en vente ${minOf(index + 1, total)}/$total",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onExit) { Icon(Icons.Default.Close, "Terminer") }
            }
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else index.toFloat() / total },
                modifier = Modifier.fillMaxWidth(),
            )
            if (current != null) {
                val it = current.item
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = it.imageUrl?.replace("/high.webp", "/low.webp"),
                        contentDescription = null,
                        modifier = Modifier.width(40.dp).height(56.dp),
                    )
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text("${it.name} • ${it.number}", fontWeight = FontWeight.SemiBold)
                        Text(
                            "${it.language.uppercase()} • ${it.variant} • ${it.condition} • x${it.quantity} • " +
                                String.format(Locale.FRANCE, "%.2f €", it.myPrice),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = {
                    val url = webHolder[0]?.url ?: ""
                    if (url.contains("/Products/")) runFill() else currentState?.let { webHolder[0]?.loadUrl(searchUrl(it)) }
                }) { Text("Remplir") }
                TextButton(onClick = { goTo(index + 1) }) { Text("Passer") }
                Button(onClick = { markListedAndNext() }) { Text("Suivante ✓") }
            }
            TextButton(onClick = {
                webHolder[0]?.evaluateJavascript(
                    "JSON.stringify(Array.from(document.querySelectorAll('form input,form select')).map(e=>({n:e.name,id:e.id,t:e.type,o:e.options?Array.from(e.options).slice(0,12).map(o=>o.value+'='+o.text):undefined})))",
                ) { r ->
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("diagnostic", "URL: ${webHolder[0]?.url}\n$r"))
                    status = "Diagnostic copié : colle-le à Claude si le remplissage ne marche pas."
                }
            }) { Text("Copier le diagnostic", style = MaterialTheme.typography.bodySmall) }
        }

        if (jobs == null) {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text("  Préparation…")
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    CookieManager.getInstance().setAcceptCookie(true)
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun submitted() {
                                submittedFlag[0] = true
                            }
                        }, "PokeScan")
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                if (submittedFlag[0]) {
                                    submittedFlag[0] = false
                                    // Après validation : on vérifie qu'il n'y a pas de message d'erreur.
                                    view.evaluateJavascript(
                                        "(function(){var e=document.querySelector('.alert-danger');return e?e.textContent.trim():''})()",
                                    ) { err ->
                                        val msg = err?.trim('"') ?: ""
                                        if (msg.isEmpty()) {
                                            status = "Annonce validée ✓"
                                            Handler(Looper.getMainLooper()).postDelayed({ markListedAndNext() }, 1200)
                                        } else {
                                            status = "Cardmarket a refusé : $msg"
                                            runFill()
                                        }
                                    }
                                } else {
                                    Handler(Looper.getMainLooper()).postDelayed({ runFill() }, 400)
                                }
                            }
                        }
                        webHolder[0] = this
                        jobs?.firstOrNull()?.let {
                            status = "Recherche de ${it.enName} sur Cardmarket…"
                            loadUrl(searchUrl(it))
                        }
                    }
                },
            )
        }
    }
    if (jobs?.isEmpty() == true) onExit()
}
