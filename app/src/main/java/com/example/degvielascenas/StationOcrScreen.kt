package com.example.degvielascenas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text as MlText
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

// FileProvider must be registered in AndroidManifest.xml (included installer handles this).
class StationOcrFileProvider : FileProvider()

data class StationOcrSaveResult(
    val savedFuelIds: Set<Long> = emptySet(),
    val errorMessage: String? = null
)

/**
 * OCR for the selected station. The old OcrTestScreen.kt is deliberately kept intact.
 * It provides tested helper methods for locating digits and recognizing LED prices.
 */
@Composable
fun StationOcrScreen(
    station: StationDto,
    stationFuels: List<StationFuelDto>,
    onClose: () -> Unit,
    onSave: suspend (List<Pair<StationFuelDto, Double>>) -> StationOcrSaveResult
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    DisposableEffect(recognizer) { onDispose { recognizer.close() } }

    val entered = remember(station.id) { mutableStateMapOf<Long, String>() }
    val checked = remember(station.id) { mutableStateMapOf<Long, Boolean>() }
    val recognized = remember(station.id) { mutableStateMapOf<Long, Boolean>() }
    val ocrWarning = remember(station.id) { mutableStateMapOf<Long, String>() }

    var isReading by remember { mutableStateOf(false) }
    var photoPreview by remember(station.id) { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Nofotografējiet cenu stendu vai izvēlieties fotoattēlu.") }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun readPhoto(uri: Uri) {

        entered.clear()
        checked.clear()
        recognized.clear()
        ocrWarning.clear()
        isReading = true
        status = "Notiek attēla atpazīšana..."
        try {
            val bitmap = decodeOcrBitmap(context, uri)
            if (bitmap == null) {
                isReading = false
                status = "Neizdevās atvērt attēlu."
                return
            }
            photoPreview = bitmap
            // Reuse the two full-image passes and per-price crops from OcrTestScreen.
            val grayscale = improveImageForOcr(bitmap)
            processImageText(recognizer, InputImage.fromBitmap(bitmap, 0)) { _, first ->
                processImageText(recognizer, InputImage.fromBitmap(grayscale, 0)) { _, second ->
                    val recognitions: List<MlText> = listOfNotNull(first, second)
                    val anchors = stationOrderedAnchors(recognitions, bitmap.width)
                    val crops = createFuelPriceCrops(bitmap, anchors)
                    val boardFuels = anchors.map { BoardFuel(it.key, it.rect.toPriceBox()) }
                    val slope = stationLabelSlope(recognitions, anchors)
                    val orderedPasses = recognitions.map { result ->
                        matchOrderedPrices(boardFuels, stationTextPrices(result, anchors), slope)
                    }
                    val blocked = mutableSetOf<Long>()
                    fun targetFor(key: String): StationFuelDto? {
                        val code = when (key) {
                            "95" -> "PETROL_95"
                            "98" -> "PETROL_98"
                            "D" -> "DIESEL"
                            "PRO" -> if (station.brand.equals("Neste", ignoreCase = true)) "NESTE_PRO_DIESEL" else null
                            else -> null
                        }
                        return stationFuels.firstOrNull { it.fuelType.code == code }
                    }
                    fun finishWithOrderedText() {
                        fun applyPasses(passes: List<Map<String, String>>) {
                            val ordered = combineOrderedPasses(passes)
                            for ((key, price) in ordered) {
                                val target = targetFor(key) ?: continue
                                if (target.id in blocked || !entered[target.id].isNullOrBlank()) continue
                                entered[target.id] = price
                                checked[target.id] = false
                                recognized[target.id] = true
                                ocrWarning[target.id] = "Cena sasaistīta pēc rindas — pārbaudiet visus ciparus fotoattēlā!"
                            }
                            val count = recognized.values.count { it }
                            isReading = false
                            status = if (count > 0) {
                                "Atpazītas $count cenas. Pārbaudiet tās un atzīmējiet saglabājamās."
                            } else {
                                "Neizdevās droši sasaistīt cenas ar šīs DUS degvielām. Ievadiet manuāli."
                            }
                        }
                        // Only run an additional OCR pass when a detected, supported row
                        // still lacks a usable suggestion. Never overwrite primary reads.
                        val initial = combineOrderedPasses(orderedPasses)
                        val needsExtra = anchors.any { anchor ->
                            val target = targetFor(anchor.key)
                            target != null && target.id !in blocked && entered[target.id].isNullOrBlank() && anchor.key !in initial
                        }
                        if (!needsExtra) {
                            applyPasses(orderedPasses)
                        } else {
                            try {
                                val mask = createLedMask(bitmap)
                                processImageText(recognizer, InputImage.fromBitmap(mask, 0)) { _, maskResult ->
                                    val extra = maskResult?.let {
                                        matchOrderedPrices(boardFuels, stationTextPrices(it, anchors), slope)
                                    }.orEmpty()
                                    // Extra mask must not invalidate an already agreed normal-text suggestion.
                                    val withMask = orderedPasses + listOf(extra.filterKeys { it !in initial })
                                    val covered = combineOrderedPasses(withMask)
                                    val stillMissing = anchors.any { anchor ->
                                        val target = targetFor(anchor.key)
                                        target != null && target.id !in blocked && entered[target.id].isNullOrBlank() && anchor.key !in covered
                                    }
                                    if (!stillMissing) {
                                        applyPasses(withMask)
                                    } else {
                                        try {
                                            val softMask = stationSoftTextMask(bitmap)
                                            processImageText(recognizer, InputImage.fromBitmap(softMask, 0)) { _, softResult ->
                                                val soft = softResult?.let {
                                                    matchOrderedPrices(boardFuels, stationTextPrices(it, anchors), slope)
                                                }.orEmpty()
                                                applyPasses(withMask + listOf(soft.filterKeys { it !in covered }))
                                            }
                                        } catch (_: Exception) {
                                            applyPasses(withMask)
                                        }
                                    }
                                }
                            } catch (_: Exception) {
                                applyPasses(orderedPasses)
                            }
                        }
                    }

                    // Some full-image OCR lines already contain a clean
                    // fuel label and price (example: "95 I.60").
                    // Read that value before relying on an LED crop.
                    val fullImagePrices = anchors.associate { anchor ->
                        anchor.key to priceOnFuelRow(recognitions, anchor)
                    }
                    // Keep original-image evidence separate from the gray pass.
                    // A gray-only, unmatched number must not fill a price field.
                    val originalRowPrices = anchors.associate { anchor ->
                        anchor.key to priceOnFuelRow(listOfNotNull(first), anchor)
                    }
                    val originalRowFragments = anchors.associate { anchor ->
                        anchor.key to partialDigitsOnOriginalFuelRow(first, anchor)
                    }
                    android.util.Log.d("FuelOCR", "Full-row prices: $fullImagePrices")
                    android.util.Log.d("FuelOCR", "Original-row prices: $originalRowPrices, fragments: $originalRowFragments")

                    android.util.Log.d(
                        "FuelOCR",
                        "RAW OCR:\n" + recognitions.joinToString("\n---\n") {
                            it.text
                        }
                    )

                    android.util.Log.d(
                        "FuelOCR",
                        "Anchors: ${anchors.joinToString { it.key }}, crops: ${crops.size}"
                    )
                    if (crops.isEmpty()) {
                        finishWithOrderedText()
                    } else {
                        var finished = 0
                        crops.forEach { (anchor, crop) ->
                            val ledRead = readSevenSegmentPrice(crop)
                            recognizePriceFromCrop(recognizer, crop) { cropPrice, debug ->
                                // A crop confirmed by original / grayscale OCR
                                // wins. Otherwise try a number geolocated in
                                // the SAME row as this fuel label.
                                val rowPrice = fullImagePrices[anchor.key]
                                val fragment = originalRowFragments[anchor.key]

                                // Bright LED digits are read independently of ML Kit.
                                // On uncertain or contradictory evidence, the displayed
                                // suggestion remains UNCHECKED and must be verified.
                                val partialSuggestion = priceSuggestedByFragment(fragment, cropPrice)
                                val value = when {
                                    ledRead != null -> ledRead.price
                                    partialSuggestion != null -> partialSuggestion
                                    cropPrice != null && rowPrice != null && cropPrice != rowPrice -> null
                                    cropPrice != null -> cropPrice
                                    // Full-image text is considered separately, after all
                                    // direct reads finish, using ordered geometry.
                                    else -> null
                                }
                                val warning = when {
                                    ledRead != null && listOfNotNull(cropPrice, rowPrice)
                                        .any { it != ledRead.price } ->
                                        "LED un teksta OCR nesakrīt — pārbaudiet cenu fotoattēlā!"
                                    ledRead != null ->
                                        "Nolasīts no LED segmentiem — pārbaudiet pirms saglabāšanas."
                                    partialSuggestion != null ->
                                        "Nepilnīgi nolasīti cipari — pārbaudiet ieteikto cenu!"
                                    cropPrice != null && rowPrice != null && cropPrice != rowPrice ->
                                        "OCR nolasījumi nesakrīt — ievadiet cenu manuāli."
                                    cropPrice != null ->
                                        "OCR sniedza tikai vienu variantu — pārbaudiet cenu!"
                                    else -> null
                                }
                                android.util.Log.d(
                                    "FuelOCR",
                                    "Fuel: ${anchor.key}, LED: $ledRead, crop: $cropPrice, row: $rowPrice, fragment: $fragment, suggestion: $partialSuggestion, chosen: $value, warning: $warning, details: $debug"
                                )
                                val target = targetFor(anchor.key)
                                // Conflicting direct crop/row readings are not filled from a weaker fallback.
                                if (value == null && cropPrice != null && rowPrice != null && cropPrice != rowPrice && target != null) {
                                    blocked.add(target.id)
                                }
                                if (value != null && target != null) {
                                    entered[target.id] = value
                                    checked[target.id] = false
                                    recognized[target.id] = true
                                    if (warning == null) {
                                        ocrWarning.remove(target.id)
                                    } else {
                                        ocrWarning[target.id] = warning
                                    }
                                }
                                finished++
                                if (finished == crops.size) {
                                    finishWithOrderedText()
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            isReading = false
            status = "Attēla apstrādes kļūda: ${e.localizedMessage ?: "nezināma kļūda"}"
        } finally {
            // Camera photo is temporary and should not remain in device gallery.
            pendingCameraFile?.delete()
            pendingCameraFile = null
            pendingCameraUri = null
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) readPhoto(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { saved ->
        val uri = pendingCameraUri
        if (saved && uri != null) {
            readPhoto(uri)
        } else {
            pendingCameraFile?.delete()
            pendingCameraFile = null
            pendingCameraUri = null
            status = "Fotografēšana atcelta."
        }
    }

    val selectedFuels = stationFuels.filter { checked[it.id] == true }
    val parsedRows = selectedFuels.mapNotNull { fuel ->
        val value = entered[fuel.id].orEmpty().trim().replace(',', '.').toDoubleOrNull()
        if (value != null && value.isFinite() && value in 0.30..5.00) {
            fuel to value
        } else null
    }
    val validSelection = selectedFuels.isNotEmpty() && parsedRows.size == selectedFuels.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onClose, enabled = !isSaving && !isReading) { Text("← Atpakaļ uz DUS") }
        Text("Atjaunināt cenu", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(station.name, style = MaterialTheme.typography.titleMedium)
        Text(
            "Atpazītās cenas var labot. Saglabātas tiks tikai atzīmētās pozīcijas.",
            style = MaterialTheme.typography.bodySmall
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                modifier = Modifier.weight(1f),
                enabled = !isReading && !isSaving,
                onClick = {
                    try {
                        val folder = File(context.cacheDir, "ocr_images").apply { mkdirs() }
                        val file = File.createTempFile("price_board_", ".jpg", folder)
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.station_ocr_provider",
                            file
                        )
                        pendingCameraFile = file
                        pendingCameraUri = uri
                        cameraLauncher.launch(uri)
                    } catch (e: Exception) {
                        status = "Neizdevās atvērt kameru: ${e.localizedMessage ?: "kļūda"}"
                    }
                }
            ) { Text("Fotografēt") }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                enabled = !isReading && !isSaving,
                onClick = { galleryLauncher.launch("image/*") }
            ) { Text("No galerijas") }
        }

        if (isReading || isSaving) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(status, style = MaterialTheme.typography.bodyMedium)
        photoPreview?.let { preview ->
            Image(
                bitmap = preview.asImageBitmap(),
                contentDescription = "Degvielas cenu stenda fotogrāfija",
                modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                contentScale = ContentScale.Fit
            )
        }

        HorizontalDivider()
        Text("Pārbaudiet cenas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

        if (stationFuels.isEmpty()) {
            Text("Šai DUS nav ielādēts degvielas saraksts. Atgriezieties kartē un mēģiniet vēlreiz.")
        }

        stationFuels.forEach { fuel ->
            val value = entered[fuel.id].orEmpty()
            val isChecked = checked[fuel.id] == true
            val numericValue = value.trim().replace(',', '.').toDoubleOrNull()
            val invalid = isChecked && (
                numericValue == null || !numericValue.isFinite() || numericValue !in 0.30..5.00
            )

            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked[fuel.id] = it },
                            enabled = !isReading && !isSaving
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fuel.displayName, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (recognized[fuel.id] == true) "Atpazīts no foto" else "Manuāla ievade",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { text ->
                            entered[fuel.id] = text
                            recognized[fuel.id] = false
                            ocrWarning.remove(fuel.id)
                            // Manual edits also require an explicit check.
                            checked[fuel.id] = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Cena (€/L)") },
                        placeholder = { Text("1.579") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = invalid,
                        enabled = !isReading && !isSaving
                    )
                    if (ocrWarning[fuel.id] != null) {
                        Text(
                            ocrWarning[fuel.id].orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (invalid) {
                        Text("Ievadiet cenu robežās 0.30–5.00 €", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Text(
            "Cenas var saglabāt tikai pēc pieslēgšanās, atrodoties ne tālāk par 300 m no DUS " +
                "ar GPS precizitāti līdz 100 m.",
            style = MaterialTheme.typography.bodySmall
        )

        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = validSelection && !isReading && !isSaving,
            onClick = {
                scope.launch {
                    isSaving = true
                    status = "Saglabā cenas..."
                    try {
                        val result = onSave(parsedRows)
                        result.savedFuelIds.forEach { id ->
                            checked[id] = false
                            entered[id] = ""
                            recognized.remove(id)
                            ocrWarning.remove(id)
                        }
                        if (result.errorMessage == null) {
                            status = "Cenas saglabātas!"
                            onClose()
                        } else {
                            status = if (result.savedFuelIds.isEmpty()) {
                                result.errorMessage
                            } else {
                                "Saglabātas ${result.savedFuelIds.size} cenas. ${result.errorMessage}"
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        status = "Neizdevās saglabāt: ${e.localizedMessage ?: "kļūda"}"
                    } finally {
                        isSaving = false
                    }
                }
            }
        ) { Text("Apstiprināt un saglabāt (${selectedFuels.size})") }
    }
}

/**
 * Finds a confidently formatted number on the very same horizontal row
 * as a recognized fuel name. Uses full-image OCR bounding boxes,
 * rather than guessing from the textual order of unrelated blocks.
 *
 * A number without a decimal separator must contain FOUR digits:
 * e.g. "I567" -> "1.567". Three digits alone are often a partial
 * LED read (e.g. "156" instead of "1567") and are discarded here.
 */
/**
 * Read a three-digit price tail from the ORIGINAL full-image OCR line,
 * e.g. "95 674". Do not treat this fragment as a complete price.
 * It is only supporting evidence for a price crop that agrees on its
 * final two digits.
 */
private fun partialDigitsOnOriginalFuelRow(
    original: MlText?,
    anchor: FuelAnchor
): String? {
    if (original == null || anchor.key !in setOf("95", "98", "D")) return null
    val tolerance = maxOf(anchor.rect.height() * 0.70f, 12f)
    val pattern = when (anchor.key) {
        "95" -> Regex("""\b95\s+([0-9]{3})(?![0-9])""")
        "98" -> Regex("""\b98\s+([0-9]{3})(?![0-9])""")
        else -> Regex("""\b(?:DIZELIS|DIESEL|DD|D)\s+([0-9]{3})(?![0-9])""")
    }
    for (block in original.textBlocks) {
        for (line in block.lines) {
            val box = line.boundingBox ?: continue
            if (kotlin.math.abs(box.centerY() - anchor.rect.centerY()) > tolerance) continue
            if (box.right <= anchor.rect.right) continue
            val normalized = line.text.uppercase().replace('Ī', 'I')
            val match = pattern.find(normalized) ?: continue
            return match.groupValues[1]
        }
    }
    return null
}

/**
 * A tentative suggestion only. If the original row reads "95 674" and
 * the crop reads "1.574", agree-on-suffix evidence suggests "1.674".
 * The result is displayed WITH A WARNING and remains unchecked.
 */
private fun priceSuggestedByFragment(
    fragment: String?,
    cropPrice: String?
): String? {
    if (fragment == null || cropPrice == null) return null
    if (!Regex("""[0-9]{3}""").matches(fragment)) return null
    val parts = cropPrice.split('.')
    if (parts.size != 2 || parts[1].length != 3) return null
    if (parts[1] == fragment) return null
    if (parts[1].takeLast(2) != fragment.takeLast(2)) return null
    val suggested = "${parts[0]}.$fragment"
    return suggested.takeIf(::isPlausibleFuelPrice)
}

private fun priceOnFuelRow(
    results: List<MlText>,
    anchor: FuelAnchor
): String? {
    val rowTolerance = maxOf(anchor.rect.height() * 0.70f, 12f)
    val separated = Regex("""(?<!\d)([0-3])\s*[.,]\s*(\d{2,3})(?!\d)""")
    val fourDigits = Regex("""(?<!\d)[0-3]\d{3}(?!\d)""")

    // Prefer original-photo recognition over the contrast-enhanced pass.
    for (result in results) {
        val candidates = mutableListOf<String>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                if (kotlin.math.abs(box.centerY() - anchor.rect.centerY()) > rowTolerance) continue
                if (box.right <= anchor.rect.right) continue

                val normalized = line.text.uppercase()
                    .replace('I', '1')
                    .replace('L', '1')
                    .replace('|', '1')
                    .replace('O', '0')
                    .replace('Q', '0')

                separated.findAll(normalized).forEach { match ->
                    val candidate = "${match.groupValues[1]}.${match.groupValues[2]}"
                    if (isPlausibleFuelPrice(candidate)) candidates.add(candidate)
                }
                fourDigits.findAll(normalized).forEach { match ->
                    val raw = match.value
                    val candidate = "${raw[0]}.${raw.substring(1)}"
                    if (isPlausibleFuelPrice(candidate)) candidates.add(candidate)
                }
            }
        }
        val distinct = candidates.distinct()
        if (distinct.size == 1) return distinct.single()
    }
    return null
}

private fun decodeOcrBitmap(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 2600) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, opts)
    } ?: return null
    return createReasonableScaledBitmap(bitmap)
}

private fun android.graphics.Rect.toPriceBox() = PriceBox(left, top, right, bottom)

// Keep the established anchors and add DD when the older helper misses it.
// A PRO / D label on the same row must not become ordinary diesel.
private fun stationOrderedAnchors(results: List<MlText>, imageWidth: Int): List<FuelAnchor> {
    val base = findFuelAnchors(results, imageWidth).toMutableList()
    val premium = base.firstOrNull { it.key == "PRO" }
    fun isPremiumRow(rect: android.graphics.Rect): Boolean = premium?.let {
        kotlin.math.abs(rect.centerY() - it.rect.centerY()) <= maxOf(rect.height(), it.rect.height()) * .9
    } ?: false
    base.removeAll { it.key == "D" && isPremiumRow(it.rect) }
    if (base.none { it.key == "D" }) {
        val diesel = results.asSequence().flatMap { it.textBlocks.asSequence() }
            .flatMap { it.lines.asSequence() }.flatMap { it.elements.asSequence() }
            .firstOrNull { element ->
                val box = element.boundingBox
                val name = element.text.trim().uppercase()
                box != null && box.centerX() <= imageWidth * .55 && !isPremiumRow(box) &&
                    (name == "DD" || name == "D" || name.startsWith("DĪZEL") || name.startsWith("DIZEL") || name.startsWith("DIESEL"))
            }
        diesel?.boundingBox?.let { base.add(FuelAnchor("D", "Dīzelis", android.graphics.Rect(it))) }
    }
    return base.sortedBy { it.rect.centerY() }
}

// ML Kit corner points retain the local text angle. Use only recognized fuel labels,
// never arbitrary text or a station logo. A modest rotation is handled geometrically.
private fun stationLabelSlope(results: List<MlText>, anchors: List<FuelAnchor>): Double? {
    val slopes = results.flatMap { it.textBlocks }.flatMap { it.lines }.flatMap { it.elements }
        .mapNotNull { element ->
            val box = element.boundingBox ?: return@mapNotNull null
            val pts = element.cornerPoints ?: return@mapNotNull null
            if (pts.size < 2 || anchors.none { a ->
                    val label = element.text.trim().uppercase()
                    val matches = when (a.key) {
                        "95", "98" -> label == a.key
                        "D" -> label == "D" || label == "DD" || label.startsWith("DĪZEL") || label.startsWith("DIZEL") || label.startsWith("DIESEL")
                        "PRO" -> label == "PRO"
                        else -> false
                    }
                    matches && kotlin.math.abs(box.centerX() - a.rect.centerX()) <= a.rect.width() * .5 &&
                        kotlin.math.abs(box.centerY() - a.rect.centerY()) <= a.rect.height() * .5
                }) return@mapNotNull null
            val dx = pts[1].x - pts[0].x
            if (dx <= 0) return@mapNotNull null
            ((pts[1].y - pts[0].y).toDouble() / dx).takeIf { kotlin.math.abs(it) <= .27 }
        }.sorted()
    return if (slopes.isEmpty()) null else slopes[slopes.size / 2]
}

// Extract numeric text with its own rectangle, not the bounding rectangle of a
// fuel-name-plus-price line. Adjacent OCR fragments can form one complete number.
private fun stationTextPrices(result: MlText, anchors: List<FuelAnchor>): List<BoardPrice> {
    val candidates = mutableListOf<BoardPrice>()
    val numeric = Regex("""[0-9IL|O.,\s]+""")
    fun isLabel(box: android.graphics.Rect): Boolean = anchors.any { a ->
        box.centerX() >= a.rect.left && box.centerX() <= a.rect.right &&
            box.centerY() >= a.rect.top && box.centerY() <= a.rect.bottom
    }
    fun add(raw: String, box: android.graphics.Rect) {
        val price = parseOrderedPrice(raw) ?: return
        if (!isLabel(box)) candidates.add(BoardPrice(price, box.toPriceBox()))
    }
    for (block in result.textBlocks) for (line in block.lines) {
        val elements = line.elements.mapNotNull { e -> e.boundingBox?.let { e.text to it } }.sortedBy { it.second.left }
        if (elements.isEmpty()) {
            line.boundingBox?.let { add(line.text, it) }
            continue
        }
        val run = mutableListOf<Pair<String, android.graphics.Rect>>()
        fun flush() {
            if (run.isEmpty()) return
            val union = android.graphics.Rect(run.first().second)
            run.drop(1).forEach { union.union(it.second) }
            val raw = run.joinToString("") { it.first }
            if (parseOrderedPrice(raw) != null) add(raw, union)
            else run.forEach { (text, box) -> add(text, box) }
            run.clear()
        }
        for ((text, box) in elements) {
            if (isLabel(box) || !numeric.matches(text.uppercase())) {
                flush()
                continue
            }
            val previous = run.lastOrNull()?.second
            if (previous != null && (box.left - previous.right > maxOf(box.height(), previous.height()) * .65 ||
                    kotlin.math.abs(box.centerY() - previous.centerY()) > maxOf(box.height(), previous.height()) * .55)) flush()
            run.add(text to box)
        }
        flush()
    }
    return candidates.distinct()
}

// Alternative contrast image for faded red/green displays. Used only when all
// ordinary OCR and the existing strict mask leave a supported row empty.
// Output dimensions remain identical, so ML Kit rectangles need no rescaling.
private fun stationSoftTextMask(bitmap: Bitmap): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) {
        val p = pixels[i]
        val r = (p ushr 16) and 255
        val g = (p ushr 8) and 255
        val b = p and 255
        val red = r >= 85 && r - maxOf(g, b) >= 18 && r >= maxOf(g, b) * 1.10
        val green = g >= 85 && g - maxOf(r, b) >= 18 && g >= maxOf(r, b) * 1.10
        pixels[i] = if (red || green) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    val thick = thickenBlackPixels(pixels, w, h)
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        setPixels(thick, 0, w, 0, 0, w, h)
    }
}
