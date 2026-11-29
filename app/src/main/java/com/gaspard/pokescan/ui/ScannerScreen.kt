package com.gaspard.pokescan.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.gaspard.pokescan.data.CardBrief
import com.gaspard.pokescan.data.CardInfo
import com.gaspard.pokescan.data.CardTextParser
import com.gaspard.pokescan.data.SaleRepository
import com.gaspard.pokescan.data.TcgdexApi
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

private const val HINT = "Cadre la carte entière, numéro du bas bien lisible (ex. 025/165)"

@Composable
fun ScannerScreen(repo: SaleRepository, initialCardId: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var card by remember { mutableStateOf<CardInfo?>(null) }
    var choices by remember { mutableStateOf<List<CardInfo>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(HINT) }
    var showSearch by remember { mutableStateOf(false) }
    var lang by remember { mutableStateOf(repo.language) }
    var langMenu by remember { mutableStateOf(false) }

    // Anti-répétition : il faut lire 2 fois le même numéro, et on ignore un numéro introuvable pendant 6 s.
    val lastSeen = remember { arrayOfNulls<String>(1) }
    val failed = remember { mutableMapOf<String, Long>() }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) launcher.launch(Manifest.permission.CAMERA) }

    LaunchedEffect(initialCardId) {
        if (initialCardId != null) {
            busy = true
            card = TcgdexApi.card(initialCardId, lang)
            busy = false
        }
    }

    fun lookup(d: CardTextParser.Detected, text: String) {
        busy = true
        status = "Recherche de la carte ${d.label}…"
        scope.launch {
            val found = TcgdexApi.findByNumber(d.number, d.total, lang)
            busy = false
            if (found.isEmpty()) {
                failed[d.label] = System.currentTimeMillis()
                status = "Carte ${d.label} introuvable. Réessaie ou cherche par nom (loupe)."
            } else {
                val best = CardTextParser.bestMatch(found, text)
                when {
                    best != null -> card = best
                    found.size == 1 -> card = found.first()
                    else -> choices = found
                }
                status = HINT
            }
        }
    }

    val scanning = card == null && choices.isEmpty() && !busy && !showSearch

    when {
        card != null -> CardDetail(
            card = card!!,
            onAdd = { repo.add(it) },
            onClose = { card = null; choices = emptyList(); lastSeen[0] = null },
        )

        choices.isNotEmpty() -> CardChoiceList(
            title = "Plusieurs cartes possibles",
            cards = choices,
            onPick = { card = it },
            onBack = { choices = emptyList() },
        )

        showSearch -> SearchPanel(
            lang = lang,
            onBack = { showSearch = false },
            onOpenCard = { c -> showSearch = false; card = c },
            onChoices = { list -> showSearch = false; choices = list },
        )

        else -> Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (hasPermission) {
                CameraView(
                    active = { scanning },
                    onText = { text ->
                        val d = CardTextParser.detect(text)
                        if (d == null) {
                            lastSeen[0] = null
                        } else {
                            val recentlyFailed = (failed[d.label] ?: 0L) > System.currentTimeMillis() - 6000
                            if (!recentlyFailed) {
                                if (lastSeen[0] == d.label) lookup(d, text) else lastSeen[0] = d.label
                            }
                        }
                    },
                )
            } else {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("L'app a besoin de la caméra pour lire les cartes.", color = Color.White, textAlign = TextAlign.Center)
                    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Autoriser la caméra") }
                }
            }

            // Cadre de visée au format carte (63 × 88 mm)
            Box(
                Modifier
                    .align(Alignment.Center)
                    .width(260.dp)
                    .aspectRatio(63f / 88f)
                    .border(3.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(14.dp)),
            )

            Row(
                Modifier.align(Alignment.TopEnd).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    FilledTonalButton(onClick = { langMenu = true }) { Text(lang.uppercase()) }
                    DropdownMenu(expanded = langMenu, onDismissRequest = { langMenu = false }) {
                        TcgdexApi.LANGUAGES.forEach { (code, label) ->
                            DropdownMenuItem(
                                text = { Text(if (code == lang) "✓ $label" else label) },
                                onClick = {
                                    lang = code
                                    repo.language = code
                                    langMenu = false
                                    failed.clear()
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = { showSearch = true }) {
                    Icon(Icons.Default.Search, contentDescription = "Chercher par nom")
                }
            }

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (busy) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
                Text(status, color = Color.White, textAlign = TextAlign.Center)
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraView(active: () -> Boolean, onText: (String) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val ctx = LocalContext.current
    val currentActive by rememberUpdatedState(active)
    val currentOnText by rememberUpdatedState(onText)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    val providerHolder = remember { arrayOfNulls<ProcessCameraProvider>(1) }

    DisposableEffect(Unit) {
        onDispose {
            providerHolder[0]?.unbindAll()
            executor.shutdown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                val previewView = PreviewView(c)
                val future = ProcessCameraProvider.getInstance(c)
                future.addListener({
                    val provider = future.get()
                    providerHolder[0] = provider
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor) { proxy ->
                        val media = proxy.image
                        if (media == null || !currentActive()) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        val image = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                        recognizer.process(image)
                            .addOnSuccessListener { result -> if (currentActive()) currentOnText(result.text) }
                            .addOnCompleteListener { proxy.close() }
                    }
                    runCatching {
                        provider.unbindAll()
                        camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
        )
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            FilledTonalIconButton(
                onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) },
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            ) { Icon(if (torch) Icons.Default.FlashOn else Icons.Default.FlashOff, contentDescription = "Lampe") }
        }
    }
}

@Composable
private fun SearchPanel(lang: String, onBack: () -> Unit, onOpenCard: (CardInfo) -> Unit, onChoices: (List<CardInfo>) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CardBrief>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    var message by remember { mutableStateOf("Tape un nom (ex. Pikachu) ou un numéro (ex. 025/165).") }

    fun run() {
        val q = query.trim()
        if (q.isEmpty()) return
        busy = true
        scope.launch {
            val d = CardTextParser.detect(q)
            if (d != null) {
                val found = TcgdexApi.findByNumber(d.number, d.total, lang)
                busy = false
                when (found.size) {
                    0 -> message = "Aucune carte ${d.label}."
                    1 -> onOpenCard(found.first())
                    else -> onChoices(found)
                }
            } else {
                results = TcgdexApi.searchByName(q, lang)
                busy = false
                message = if (results.isEmpty()) "Aucun résultat." else "${results.size} résultats"
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Retour") }
            Text("Recherche (${TcgdexApi.LANGUAGES[lang]})", style = MaterialTheme.typography.titleLarge)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text("Nom ou numéro") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { run() }),
            trailingIcon = { IconButton(onClick = { run() }) { Icon(Icons.Default.Search, "Chercher") } },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp).padding(end = 8.dp))
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn {
            items(results, key = { it.id }) { b ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            busy = true
                            scope.launch {
                                val c = TcgdexApi.card(b.id, lang)
                                busy = false
                                if (c != null) onOpenCard(c) else message = "Impossible de charger cette carte."
                            }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(model = b.imageUrl, contentDescription = null, modifier = Modifier.width(48.dp).height(66.dp))
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(b.name, fontWeight = FontWeight.SemiBold)
                        Text(b.id, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun CardChoiceList(title: String, cards: List<CardInfo>, onPick: (CardInfo) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Retour") }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn {
            items(cards, key = { it.id }) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = c.imageUrl?.replace("/high.webp", "/low.webp"),
                        contentDescription = null,
                        modifier = Modifier.width(56.dp).height(78.dp),
                    )
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold)
                        Text("${c.setName} • ${c.numberLabel}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(euro(c.pricesFor(c.variants.first())?.suggested), fontWeight = FontWeight.Bold)
                }
                HorizontalDivider()
            }
        }
    }
}
