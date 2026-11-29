package com.gaspard.pokescan.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gaspard.pokescan.data.SaleItem
import com.gaspard.pokescan.data.SaleRepository
import com.gaspard.pokescan.data.TcgdexApi
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SalesScreen(repo: SaleRepository, onSell: (List<SaleItem>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = repo.items
    var editing by remember { mutableStateOf<SaleItem?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("À vendre", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (refreshing) {
                CircularProgressIndicator(Modifier.size(24.dp))
            } else {
                IconButton(onClick = {
                    refreshing = true
                    scope.launch {
                        items.toList().forEach { item ->
                            val c = TcgdexApi.card(item.cardId, item.language)
                            val p = c?.pricesFor(item.variant)?.suggested
                            if (p != null) repo.update(item.copy(suggested = p))
                        }
                        refreshing = false
                    }
                }) { Icon(Icons.Default.Refresh, "Actualiser les prix") }
            }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Cartes à vendre")
                    putExtra(Intent.EXTRA_TEXT, repo.toCsv())
                }
                ctx.startActivity(Intent.createChooser(send, "Exporter la liste (CSV)"))
            }) { Icon(Icons.Default.Share, "Exporter") }
        }

        val count = items.sumOf { it.quantity }
        val total = items.sumOf { it.myPrice * it.quantity }
        val market = items.sumOf { (it.suggested ?: 0.0) * it.quantity }
        Text(
            "$count carte(s) • mon total ${euro(total)} • marché ${euro(market)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (items.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    val notListed = items.filter { !it.listed }.map { it.id }
                    if (selected.containsAll(notListed) && notListed.isNotEmpty()) selected.clear()
                    else { selected.clear(); selected.addAll(notListed) }
                }) { Text("Tout sélectionner") }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { onSell(items.filter { it.id in selected }) },
                    enabled = selected.isNotEmpty(),
                ) { Text("Mettre en vente (${selected.size})") }
            }
        }

        if (items.isEmpty()) {
            Text(
                "Aucune carte pour l'instant. Scanne une carte puis appuie sur « Mettre en vente ».",
                modifier = Modifier.padding(top = 32.dp),
            )
        }

        LazyColumn(Modifier.padding(top = 8.dp)) {
            items(items, key = { it.id }) { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { editing = item }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = item.id in selected,
                        onCheckedChange = { c -> if (c) selected.add(item.id) else selected.remove(item.id) },
                    )
                    AsyncImage(
                        model = item.imageUrl?.replace("/high.webp", "/low.webp"),
                        contentDescription = null,
                        modifier = Modifier.width(52.dp).height(72.dp),
                    )
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        if (item.listed) {
                            Text("En vente sur Cardmarket ✓", style = MaterialTheme.typography.labelSmall, color = Color(0xFF15803D))
                        }
                        Text("${item.setName} • ${item.number}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${item.language.uppercase()} • ${item.variant} • ${item.condition} • x${item.quantity}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(euro(item.myPrice), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("conseillé ${euro(item.suggested)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
            }
        }
    }

    editing?.let { item ->
        EditSaleDialog(
            item = item,
            onDismiss = { editing = null },
            onSave = { repo.update(it); editing = null },
            onDelete = { repo.remove(item.id); editing = null },
            onCardmarket = {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TcgdexApi.cardmarketUrl(item.name))))
            },
        )
    }
}

@Composable
private fun EditSaleDialog(
    item: SaleItem,
    onDismiss: () -> Unit,
    onSave: (SaleItem) -> Unit,
    onDelete: () -> Unit,
    onCardmarket: () -> Unit,
) {
    var priceText by remember { mutableStateOf(String.format(Locale.FRANCE, "%.2f", item.myPrice)) }
    var qty by remember { mutableIntStateOf(item.quantity) }
    var condition by remember { mutableStateOf(item.condition) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${item.setName} • ${item.number} • ${item.variant} • ${TcgdexApi.LANGUAGES[item.language] ?: item.language}")
                Text("Prix conseillé : ${euro(item.suggested)}")
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Mon prix (€)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CONDITIONS.forEach { c ->
                        FilterChip(selected = condition == c, onClick = { condition = c }, label = { Text(c) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Quantité", Modifier.weight(1f))
                    IconButton(onClick = { if (qty > 1) qty-- }) { Icon(Icons.Default.Remove, "Moins") }
                    Text("$qty")
                    IconButton(onClick = { qty++ }) { Icon(Icons.Default.Add, "Plus") }
                }
                TextButton(onClick = onCardmarket) { Text("Ouvrir sur Cardmarket") }
                if (item.listed) {
                    TextButton(onClick = { onSave(item.copy(listed = false)) }) { Text("Marquer « pas encore en vente »") }
                }
                TextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }) {
                    Text(
                        if (confirmDelete) "Confirmer la suppression" else "Retirer de la liste",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(item.copy(myPrice = parsePrice(priceText) ?: item.myPrice, quantity = qty, condition = condition))
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
