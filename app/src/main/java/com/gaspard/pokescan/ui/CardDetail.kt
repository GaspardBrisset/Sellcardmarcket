package com.gaspard.pokescan.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gaspard.pokescan.data.CardInfo
import com.gaspard.pokescan.data.Prices
import com.gaspard.pokescan.data.SaleItem
import com.gaspard.pokescan.data.TcgdexApi
import java.util.Locale

@Composable
fun CardDetail(card: CardInfo, onAdd: (SaleItem) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val variants = card.variants
    var variant by remember(card.id) { mutableStateOf(variants.first()) }
    val prices = card.pricesFor(variant)
    var condition by remember(card.id) { mutableStateOf("NM") }
    var qty by remember(card.id) { mutableIntStateOf(1) }
    var priceText by remember(card.id, variant) {
        mutableStateOf(prices?.suggested?.let { String.format(Locale.FRANCE, "%.2f", it) } ?: "")
    }
    var added by remember(card.id) { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(card.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(card.setName, card.numberLabel, card.rarity, card.lang.uppercase()).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Fermer") }
        }

        AsyncImage(
            model = card.imageUrl,
            contentDescription = card.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp),
        )

        if (variants.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                variants.forEach { v ->
                    FilterChip(selected = variant == v, onClick = { variant = v }, label = { Text(v) })
                }
            }
        }

        PriceCard(prices, card.priceUpdated)

        Text("État", style = MaterialTheme.typography.titleSmall)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CONDITIONS.forEach { c ->
                FilterChip(selected = condition == c, onClick = { condition = c }, label = { Text(c) })
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quantité", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = { if (qty > 1) qty-- }) { Icon(Icons.Default.Remove, "Moins") }
            Text("$qty", style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { qty++ }) { Icon(Icons.Default.Add, "Plus") }
        }

        OutlinedTextField(
            value = priceText,
            onValueChange = { priceText = it },
            label = { Text("Mon prix de vente (€)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                onAdd(
                    SaleItem(
                        cardId = card.id,
                        name = card.name,
                        setName = card.setName,
                        number = card.numberLabel,
                        imageUrl = card.imageUrl,
                        variant = variant,
                        language = card.lang,
                        condition = condition,
                        quantity = qty,
                        suggested = prices?.suggested,
                        myPrice = parsePrice(priceText) ?: prices?.suggested ?: 0.0,
                    )
                )
                added = true
            },
            enabled = !added,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (added) "Ajoutée à la vente ✓" else "Mettre en vente") }

        OutlinedButton(
            onClick = {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TcgdexApi.cardmarketUrl(card.name))))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Voir sur Cardmarket") }

        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Scanner une autre carte") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun PriceCard(prices: Prices?, updated: String?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (prices == null) {
                Text("Pas de prix Cardmarket pour cette variante.", style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            Text("Prix conseillé (carte brute)", style = MaterialTheme.typography.labelLarge)
            Text(
                euro(prices.suggested),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
            )
            HorizontalDivider()
            PriceRow("Tendance", prices.trend)
            PriceRow("Moyenne 7 jours", prices.avg7)
            PriceRow("Moyenne 30 jours", prices.avg30)
            PriceRow("Plus bas en vente", prices.low)
            if (updated != null) {
                Text(
                    "Cardmarket, mis à jour le ${updated.take(10)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PriceRow(label: String, value: Double?) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(euro(value), fontWeight = FontWeight.SemiBold)
    }
}
