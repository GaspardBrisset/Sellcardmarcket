package com.gaspard.pokescan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gaspard.pokescan.data.SaleItem
import com.gaspard.pokescan.data.SaleRepository
import com.gaspard.pokescan.data.TcgdexApi
import com.gaspard.pokescan.ui.PokeScanTheme
import com.gaspard.pokescan.ui.SalesScreen
import com.gaspard.pokescan.ui.SellScreen
import com.gaspard.pokescan.ui.ScannerScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = SaleRepository(applicationContext)
        // Options de démarrage (utilisées pour les captures automatiques) :
        //   cardId=<id TCGdex>  ouvre directement une carte
        //   seed=true           ajoute des cartes d'exemple si la liste est vide
        //   tab=ventes          ouvre l'onglet « À vendre »
        //   lang=en             change la langue des cartes
        intent.getStringExtra("lang")?.let { repo.language = it }
        val cardId = intent.getStringExtra("cardId")
        val seed = intent.getBooleanExtra("seed", false)
        val startTab = if (intent.getStringExtra("tab") == "ventes") 1 else 0
        val sellDemo = intent.getBooleanExtra("sellDemo", false)
        setContent { PokeScanTheme { App(repo, cardId, seed, startTab, sellDemo) } }
    }
}

private val DEMO_IDS = listOf("swsh3-136", "base1-4", "swsh12.5-160")

@Composable
private fun App(repo: SaleRepository, cardId: String?, seed: Boolean, startTab: Int, sellDemo: Boolean) {
    var tab by remember { mutableIntStateOf(startTab) }
    var selling by remember { mutableStateOf<List<SaleItem>?>(null) }

    LaunchedEffect(sellDemo) {
        if (sellDemo) {
            kotlinx.coroutines.delay(4000)
            selling = repo.items.toList().takeIf { it.isNotEmpty() }
        }
    }

    selling?.let { list ->
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            SellScreen(repo, list, onExit = { selling = null; tab = 1 })
        }
        return
    }

    LaunchedEffect(seed) {
        if (seed && repo.items.isEmpty()) {
            DEMO_IDS.forEach { id ->
                val c = TcgdexApi.card(id, "fr") ?: return@forEach
                val variant = c.variants.first()
                val p = c.pricesFor(variant)?.suggested
                repo.add(
                    SaleItem(
                        cardId = c.id, name = c.name, setName = c.setName, number = c.numberLabel,
                        imageUrl = c.imageUrl, variant = variant, language = c.lang, condition = "NM", quantity = 1,
                        suggested = p, myPrice = p ?: 1.0,
                    )
                )
            }
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.CameraAlt, null) },
                    label = { Text("Scanner") },
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = {
                        BadgedBox(badge = { if (repo.items.isNotEmpty()) Badge { Text("${repo.items.size}") } }) {
                            Icon(Icons.Default.Sell, null)
                        }
                    },
                    label = { Text("À vendre") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> ScannerScreen(repo, cardId)
                else -> SalesScreen(repo, onSell = { selling = it })
            }
        }
    }
}
