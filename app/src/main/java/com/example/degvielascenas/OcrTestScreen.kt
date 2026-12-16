package com.example.degvielascenas

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions


// ======================================================
// Найденный вид топлива и его координаты
// ======================================================

data class FuelAnchor(
    val key: String,
    val title: String,
    val rect: Rect
)


// ======================================================
// Главный экран
// ======================================================

@Composable
fun OcrTestScreen() {

    val context = LocalContext.current

    var price95 by remember {
        mutableStateOf("")
    }

    var price98 by remember {
        mutableStateOf("")
    }

    var priceDiesel by remember {
        mutableStateOf("")
    }

    var priceProDiesel by remember {
        mutableStateOf("")
    }

    var rawText by remember {
        mutableStateOf("")
    }

    var diagnostics by remember {
        mutableStateOf("")
    }

    var statusText by remember {
        mutableStateOf(
            "Izvēlieties degvielas cenu tablo fotogrāfiju."
        )
    }

    var isLoading by remember {
        mutableStateOf(false)
    }


    val recognizer = remember {
        TextRecognition.getClient(
            TextRecognizerOptions.DEFAULT_OPTIONS
        )
    }


    DisposableEffect(Unit) {

        onDispose {
            recognizer.close()
        }
    }


    // ==================================================
    // Фото из галереи
    // ==================================================

    val photoPicker =
        rememberLauncherForActivityResult(
            contract =
                ActivityResultContracts.GetContent()
        ) { uri ->

            if (uri != null) {

                isLoading = true

                price95 = ""
                price98 = ""
                priceDiesel = ""
                priceProDiesel = ""

                rawText = ""
                diagnostics = ""

                statusText =
                    "Notiek attēla analīze..."


                try {

                    val inputStream =
                        context.contentResolver
                            .openInputStream(uri)


                    val originalBitmap =
                        BitmapFactory.decodeStream(
                            inputStream
                        )


                    inputStream?.close()


                    if (originalBitmap == null) {

                        statusText =
                            "Neizdevās ielādēt attēlu."

                        isLoading = false

                    } else {

                        // ==================================
                        // Увеличиваем фотографию
                        // ==================================

                        val scaledBitmap =
                            createReasonableScaledBitmap(
                                originalBitmap
                            )


                        val originalImage =
                            InputImage.fromBitmap(
                                scaledBitmap,
                                0
                            )


                        // ==================================
                        // Второй вариант всей картинки
                        // ==================================

                        val processedFullBitmap =
                            improveImageForOcr(
                                scaledBitmap
                            )


                        val processedFullImage =
                            InputImage.fromBitmap(
                                processedFullBitmap,
                                0
                            )


                        // ==================================
                        // OCR всей картинки №1
                        // ==================================

                        processImageText(
                            recognizer,
                            originalImage
                        ) { originalText, originalResult ->


                            // ==============================
                            // OCR всей картинки №2
                            // ==============================

                            processImageText(
                                recognizer,
                                processedFullImage
                            ) { processedText, processedResult ->


                                rawText =
                                    mergeOcrResults(
                                        originalText,
                                        processedText
                                    )


                                val results =
                                    mutableListOf<Text>()


                                if (originalResult != null) {
                                    results.add(
                                        originalResult
                                    )
                                }


                                if (processedResult != null) {
                                    results.add(
                                        processedResult
                                    )
                                }


                                // ==========================
                                // Ищем 95 / 98 / D / PRO
                                // ==========================

                                val anchors =
                                    findFuelAnchors(
                                        results =
                                            results,

                                        imageWidth =
                                            scaledBitmap.width
                                    )


                                if (anchors.isEmpty()) {

                                    statusText =
                                        "Neizdevās atrast degvielas veidus 95, 98, D vai PRO."

                                    isLoading = false

                                    return@processImageText
                                }


                                statusText =
                                    "Atrasti ${anchors.size} degvielas veidi. Notiek cenu nolasīšana..."


                                // ==========================
                                // Делаем отдельный crop
                                // для каждой цены
                                // ==========================

                                val crops =
                                    createFuelPriceCrops(
                                        bitmap =
                                            scaledBitmap,

                                        anchors =
                                            anchors
                                    )


                                if (crops.isEmpty()) {

                                    statusText =
                                        "Neizdevās izveidot cenu apgabalus."

                                    isLoading = false

                                    return@processImageText
                                }


                                var completed = 0

                                var foundPrices = 0

                                val diagnosticBuilder =
                                    StringBuilder()


                                crops.forEach { pair ->

                                    val anchor =
                                        pair.first

                                    val cropBitmap =
                                        pair.second


                                    recognizePriceFromCrop(
                                        recognizer =
                                            recognizer,

                                        bitmap =
                                            cropBitmap

                                    ) { price, debug ->


                                        if (price != null) {

                                            foundPrices++

                                            when (anchor.key) {

                                                "95" ->
                                                    price95 =
                                                        price

                                                "98" ->
                                                    price98 =
                                                        price

                                                "D" ->
                                                    priceDiesel =
                                                        price

                                                "PRO" ->
                                                    priceProDiesel =
                                                        price
                                            }
                                        }


                                        diagnosticBuilder
                                            .append(
                                                anchor.title
                                            )
                                            .append("\n")
                                            .append(debug)
                                            .append("\n\n")


                                        completed++


                                        if (
                                            completed ==
                                            crops.size
                                        ) {

                                            diagnostics =
                                                diagnosticBuilder
                                                    .toString()


                                            statusText =
                                                "Atpazīšana pabeigta. Atrastas $foundPrices no ${crops.size} cenām. Pārbaudiet rezultātu."


                                            isLoading =
                                                false
                                        }
                                    }
                                }
                            }
                        }
                    }

                } catch (
                    exception: Exception
                ) {

                    statusText =
                        "Kļūda: ${exception.message}"

                    isLoading =
                        false
                }
            }
        }


    // ==================================================
    // UI
    // ==================================================

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(
                    rememberScrollState()
                )
                .padding(24.dp)
    ) {

        Text(
            text =
                "Pievienot cenu",

            style =
                MaterialTheme
                    .typography
                    .headlineMedium
        )


        Spacer(
            modifier =
                Modifier.height(20.dp)
        )


        Button(
            enabled =
                !isLoading,

            onClick = {

                photoPicker.launch(
                    "image/*"
                )
            }
        ) {

            Text(
                "Izvēlēties foto"
            )
        }


        Spacer(
            modifier =
                Modifier.height(20.dp)
        )


        if (isLoading) {

            CircularProgressIndicator()

            Spacer(
                modifier =
                    Modifier.height(16.dp)
            )
        }


        Text(
            text =
                statusText
        )


        Spacer(
            modifier =
                Modifier.height(24.dp)
        )


        Text(
            text =
                "Atpazītās cenas",

            style =
                MaterialTheme
                    .typography
                    .titleLarge
        )


        Spacer(
            modifier =
                Modifier.height(16.dp)
        )


        // ==================================================
        // 95
        // ==================================================

        OutlinedTextField(
            value =
                price95,

            onValueChange = {
                price95 = it
            },

            modifier =
                Modifier.fillMaxWidth(),

            label = {
                Text(
                    "95 benzīns"
                )
            },

            placeholder = {
                Text(
                    "Piemēram: 1.577"
                )
            },

            singleLine =
                true
        )


        Spacer(
            modifier =
                Modifier.height(12.dp)
        )


        // ==================================================
        // 98
        // ==================================================

        OutlinedTextField(
            value =
                price98,

            onValueChange = {
                price98 = it
            },

            modifier =
                Modifier.fillMaxWidth(),

            label = {
                Text(
                    "98 benzīns"
                )
            },

            placeholder = {
                Text(
                    "Piemēram: 1.567"
                )
            },

            singleLine =
                true
        )


        Spacer(
            modifier =
                Modifier.height(12.dp)
        )


        // ==================================================
        // Diesel
        // ==================================================

        OutlinedTextField(
            value =
                priceDiesel,

            onValueChange = {
                priceDiesel = it
            },

            modifier =
                Modifier.fillMaxWidth(),

            label = {
                Text(
                    "Dīzelis"
                )
            },

            placeholder = {
                Text(
                    "Piemēram: 1.477"
                )
            },

            singleLine =
                true
        )


        Spacer(
            modifier =
                Modifier.height(12.dp)
        )


        // ==================================================
        // Pro Diesel
        // ==================================================

        OutlinedTextField(
            value =
                priceProDiesel,

            onValueChange = {
                priceProDiesel = it
            },

            modifier =
                Modifier.fillMaxWidth(),

            label = {
                Text(
                    "Pro Diesel"
                )
            },

            placeholder = {
                Text(
                    "Piemēram: 1.587"
                )
            },

            singleLine =
                true
        )


        Spacer(
            modifier =
                Modifier.height(24.dp)
        )


        Button(
            enabled =
                price95.isNotBlank() ||
                        price98.isNotBlank() ||
                        priceDiesel.isNotBlank() ||
                        priceProDiesel.isNotBlank(),

            modifier =
                Modifier.fillMaxWidth(),

            onClick = {

                statusText =
                    "Cenas apstiprinātas. Saglabāšana serverī tiks pievienota vēlāk."
            }
        ) {

            Text(
                "Apstiprināt"
            )
        }


        // ==================================================
        // Диагностика
        // ==================================================

        if (diagnostics.isNotBlank()) {

            Spacer(
                modifier =
                    Modifier.height(32.dp)
            )


            Text(
                text =
                    "Cenu OCR diagnostika:",

                style =
                    MaterialTheme
                        .typography
                        .titleMedium
            )


            Spacer(
                modifier =
                    Modifier.height(8.dp)
            )


            Text(
                text =
                    diagnostics,

                style =
                    MaterialTheme
                        .typography
                        .bodySmall
            )
        }


        if (rawText.isNotBlank()) {

            Spacer(
                modifier =
                    Modifier.height(32.dp)
            )


            Text(
                text =
                    "Pilna attēla OCR diagnostika:",

                style =
                    MaterialTheme
                        .typography
                        .titleMedium
            )


            Spacer(
                modifier =
                    Modifier.height(8.dp)
            )


            Text(
                text =
                    rawText,

                style =
                    MaterialTheme
                        .typography
                        .bodySmall
            )
        }


        Spacer(
            modifier =
                Modifier.height(100.dp)
        )
    }
}


// ======================================================
// Безопасное увеличение фотографии
// ======================================================

fun createReasonableScaledBitmap(
    source: Bitmap
): Bitmap {

    var newWidth =
        source.width * 2

    var newHeight =
        source.height * 2


    val maxDimension =
        2600


    if (
        newWidth > maxDimension ||
        newHeight > maxDimension
    ) {

        val ratio =
            minOf(
                maxDimension.toFloat() /
                        newWidth,

                maxDimension.toFloat() /
                        newHeight
            )


        newWidth =
            (
                    newWidth *
                            ratio
                    ).toInt()


        newHeight =
            (
                    newHeight *
                            ratio
                    ).toInt()
    }


    return Bitmap.createScaledBitmap(
        source,
        newWidth,
        newHeight,
        true
    )
}


// ======================================================
// OCR изображения с безопасной обработкой ошибки
// ======================================================

fun processImageText(
    recognizer: TextRecognizer,
    image: InputImage,
    onResult: (
        String,
        Text?
    ) -> Unit
) {

    recognizer.process(
        image
    )
        .addOnSuccessListener { result ->

            onResult(
                result.text,
                result
            )
        }
        .addOnFailureListener {

            onResult(
                "",
                null
            )
        }
}


// ======================================================
// Ищем 95 / 98 / D / PRO
// ======================================================

fun findFuelAnchors(
    results: List<Text>,
    imageWidth: Int
): List<FuelAnchor> {

    val anchors =
        mutableMapOf<
                String,
                FuelAnchor
                >()


    results.forEach { result ->

        result
            .textBlocks
            .forEach { block ->

                block
                    .lines
                    .forEach { line ->

                        line
                            .elements
                            .forEach { element ->

                                val rect =
                                    element.boundingBox
                                        ?: return@forEach


                                // Метки топлива должны находиться
                                // примерно в левой половине картинки

                                val maximumX =
                                    (
                                            imageWidth *
                                                    0.55f
                                            ).toInt()


                                if (
                                    rect.centerX() >
                                    maximumX
                                ) {

                                    return@forEach
                                }


                                val text =
                                    element
                                        .text
                                        .trim()
                                        .uppercase()
                                        .replace(
                                            " ",
                                            ""
                                        )


                                when {

                                    text ==
                                            "95" -> {

                                        if (
                                            !anchors
                                                .containsKey(
                                                    "95"
                                                )
                                        ) {

                                            anchors["95"] =
                                                FuelAnchor(
                                                    key =
                                                        "95",

                                                    title =
                                                        "95 benzīns",

                                                    rect =
                                                        Rect(
                                                            rect
                                                        )
                                                )
                                        }
                                    }


                                    text ==
                                            "98" -> {

                                        if (
                                            !anchors
                                                .containsKey(
                                                    "98"
                                                )
                                        ) {

                                            anchors["98"] =
                                                FuelAnchor(
                                                    key =
                                                        "98",

                                                    title =
                                                        "98 benzīns",

                                                    rect =
                                                        Rect(
                                                            rect
                                                        )
                                                )
                                        }
                                    }


                                    (
                                            text == "D" ||
                                                    text.startsWith("DĪZEL") ||
                                                    text.startsWith("DIZEL") ||
                                                    text.startsWith("DIESEL")
                                            ) -> {

                                        if (
                                            !anchors
                                                .containsKey(
                                                    "D"
                                                )
                                        ) {

                                            anchors["D"] =
                                                FuelAnchor(
                                                    key =
                                                        "D",

                                                    title =
                                                        "Dīzelis",

                                                    rect =
                                                        Rect(
                                                            rect
                                                        )
                                                )
                                        }
                                    }


                                    text.contains(
                                        "PRO"
                                    ) -> {

                                        if (
                                            !anchors
                                                .containsKey(
                                                    "PRO"
                                                )
                                        ) {

                                            anchors["PRO"] =
                                                FuelAnchor(
                                                    key =
                                                        "PRO",

                                                    title =
                                                        "Pro Diesel",

                                                    rect =
                                                        Rect(
                                                            rect
                                                        )
                                                )
                                        }
                                    }
                                }
                            }
                    }
            }
    }


    return anchors
        .values
        .sortedBy {
            it.rect.centerY()
        }
}


// ======================================================
// Вырезаем область цены справа от топлива
// ======================================================

fun createFuelPriceCrops(
    bitmap: Bitmap,
    anchors: List<FuelAnchor>
): List<
        Pair<
                FuelAnchor,
                Bitmap
                >
        > {

    if (anchors.isEmpty()) {
        return emptyList()
    }


    val sorted =
        anchors.sortedBy {
            it.rect.centerY()
        }


    val centers =
        sorted.map {
            it.rect.centerY()
        }


    val distances =
        mutableListOf<Int>()


    for (
    i in
    0 until centers.size - 1
    ) {

        distances.add(
            centers[i + 1] -
                    centers[i]
        )
    }


    val averageSpacing =
        if (
            distances.isNotEmpty()
        ) {

            distances
                .average()
                .toInt()

        } else {

            bitmap.height /
                    4
        }


    val output =
        mutableListOf<
                Pair<
                        FuelAnchor,
                        Bitmap
                        >
                >()


    sorted.forEachIndexed {
            index,
            anchor ->


        val centerY =
            anchor.rect.centerY()


        var top =
            if (index > 0) {

                (
                        centers[index - 1] +
                                centerY
                        ) / 2

            } else {

                centerY -
                        averageSpacing /
                        2
            }


        var bottom =
            if (
                index <
                sorted.size - 1
            ) {

                (
                        centerY +
                                centers[index + 1]
                        ) / 2

            } else {

                centerY +
                        averageSpacing /
                        2
            }


        // Чуть расширяем строку вверх и вниз

        val padding =
            (
                    averageSpacing *
                            0.12f
                    ).toInt()


        top -=
            padding

        bottom +=
            padding


        top =
            top.coerceAtLeast(
                0
            )


        bottom =
            bottom.coerceAtMost(
                bitmap.height
            )


        // Цена находится справа от названия топлива

        val leftByPercent =
            (
                    bitmap.width *
                            0.27f
                    ).toInt()


        val leftByAnchor =
            anchor.rect.right +
                    (
                            bitmap.width *
                                    0.01f
                            ).toInt()


        val left =
            maxOf(
                leftByPercent,
                leftByAnchor
            )
                .coerceAtMost(
                    bitmap.width - 1
                )


        val right =
            bitmap.width


        val width =
            right - left

        val height =
            bottom - top


        if (
            width > 20 &&
            height > 20
        ) {

            try {

                val crop =
                    Bitmap.createBitmap(
                        bitmap,
                        left,
                        top,
                        width,
                        height
                    )


                output.add(
                    anchor to crop
                )

            } catch (
                exception: Exception
            ) {

                // Просто пропускаем невалидный crop
            }
        }
    }


    return output
}


// ======================================================
// Распознаём цену тремя разными методами
// ======================================================

fun recognizePriceFromCrop(
    recognizer: TextRecognizer,
    bitmap: Bitmap,
    onResult: (
        String?,
        String
    ) -> Unit
) {

    val scaled =
        scalePriceBitmap(
            bitmap
        )


    // ==================================================
    // 1. Original
    // ==================================================

    val originalImage =
        InputImage.fromBitmap(
            scaled,
            0
        )


    // ==================================================
    // 2. Grayscale + contrast
    // ==================================================

    val grayBitmap =
        improveImageForOcr(
            scaled
        )


    val grayImage =
        InputImage.fromBitmap(
            grayBitmap,
            0
        )


    // ==================================================
    // 3. LED color mask
    // ==================================================

    val ledBitmap =
        createLedMask(
            scaled
        )


    val ledImage =
        InputImage.fromBitmap(
            ledBitmap,
            0
        )


    processImageText(
        recognizer,
        originalImage
    ) { originalText, _ ->


        processImageText(
            recognizer,
            grayImage
        ) { grayText, _ ->


            processImageText(
                recognizer,
                ledImage
            ) { ledText, _ ->


                val bestPrice =
                    chooseBestPrice(
                        originalText =
                            originalText,

                        grayText =
                            grayText,

                        ledText =
                            ledText
                    )


                val debug =
                    buildString {

                        append(
                            "Original: "
                        )

                        append(
                            if (
                                originalText.isBlank()
                            ) {
                                "-"
                            } else {
                                originalText
                                    .replace(
                                        "\n",
                                        " | "
                                    )
                            }
                        )


                        append(
                            "\nGray: "
                        )


                        append(
                            if (
                                grayText.isBlank()
                            ) {
                                "-"
                            } else {
                                grayText
                                    .replace(
                                        "\n",
                                        " | "
                                    )
                            }
                        )


                        append(
                            "\nLED mask: "
                        )


                        append(
                            if (
                                ledText.isBlank()
                            ) {
                                "-"
                            } else {
                                ledText
                                    .replace(
                                        "\n",
                                        " | "
                                    )
                            }
                        )


                        append(
                            "\nIzvēlēts: "
                        )


                        append(
                            bestPrice
                                ?: "-"
                        )
                    }


                onResult(
                    bestPrice,
                    debug
                )
            }
        }
    }
}


// ======================================================
// Увеличение отдельной области цены
// ======================================================

fun scalePriceBitmap(
    source: Bitmap
): Bitmap {

    var newWidth =
        source.width * 3

    var newHeight =
        source.height * 3


    val maxSize =
        2200


    if (
        newWidth > maxSize ||
        newHeight > maxSize
    ) {

        val ratio =
            minOf(
                maxSize.toFloat() /
                        newWidth,

                maxSize.toFloat() /
                        newHeight
            )


        newWidth =
            (
                    newWidth *
                            ratio
                    ).toInt()


        newHeight =
            (
                    newHeight *
                            ratio
                    ).toInt()
    }


    return Bitmap.createScaledBitmap(
        source,
        newWidth,
        newHeight,
        true
    )
}


// ======================================================
// Grayscale + contrast
// ======================================================

fun improveImageForOcr(
    source: Bitmap
): Bitmap {

    val result =
        Bitmap.createBitmap(
            source.width,
            source.height,
            Bitmap.Config.ARGB_8888
        )


    val canvas =
        Canvas(
            result
        )


    val paint =
        Paint().apply {

            isAntiAlias =
                true

            isFilterBitmap =
                true
        }


    val matrix =
        ColorMatrix()


    matrix.setSaturation(
        0f
    )


    val contrast =
        1.8f


    val translate =
        (
                -0.5f *
                        contrast +
                        0.5f
                ) * 255f


    val contrastMatrix =
        ColorMatrix(
            floatArrayOf(

                contrast,
                0f,
                0f,
                0f,
                translate,

                0f,
                contrast,
                0f,
                0f,
                translate,

                0f,
                0f,
                contrast,
                0f,
                translate,

                0f,
                0f,
                0f,
                1f,
                0f
            )
        )


    matrix.postConcat(
        contrastMatrix
    )


    paint.colorFilter =
        ColorMatrixColorFilter(
            matrix
        )


    canvas.drawBitmap(
        source,
        0f,
        0f,
        paint
    )


    return result
}


// ======================================================
// Специальная маска LED
//
// Красные и зелёные светящиеся пиксели
// превращаем в чёрные символы на белом фоне.
// ======================================================

fun createLedMask(
    source: Bitmap
): Bitmap {

    val width =
        source.width

    val height =
        source.height


    val inputPixels =
        IntArray(
            width * height
        )


    source.getPixels(
        inputPixels,
        0,
        width,
        0,
        0,
        width,
        height
    )


    val mask =
        IntArray(
            width * height
        ) {
            Color.WHITE
        }


    for (
    y in 0 until height
    ) {

        for (
        x in 0 until width
        ) {

            val index =
                y * width + x


            val pixel =
                inputPixels[index]


            val r =
                Color.red(
                    pixel
                )

            val g =
                Color.green(
                    pixel
                )

            val b =
                Color.blue(
                    pixel
                )


            // ==========================================
            // Красный LED
            // ==========================================

            val isRedLed =
                r > 130 &&
                        r > g * 1.30 &&
                        r > b * 1.20


            // ==========================================
            // Зелёный LED
            // ==========================================

            val isGreenLed =
                g > 115 &&
                        g > r * 1.15 &&
                        g > b * 1.10


            if (
                isRedLed ||
                isGreenLed
            ) {

                mask[index] =
                    Color.BLACK
            }
        }
    }


    // ==============================================
    // Немного утолщаем найденные LED сегменты
    // ==============================================

    val thickMask =
        thickenBlackPixels(
            mask =
                mask,

            width =
                width,

            height =
                height
        )


    val output =
        Bitmap.createBitmap(
            width,
            height,
            Bitmap.Config.ARGB_8888
        )


    output.setPixels(
        thickMask,
        0,
        width,
        0,
        0,
        width,
        height
    )


    return output
}


// ======================================================
// Утолщение чёрных сегментов на 1 пиксель
// ======================================================

fun thickenBlackPixels(
    mask: IntArray,
    width: Int,
    height: Int
): IntArray {

    val result =
        mask.copyOf()


    for (
    y in 1 until height - 1
    ) {

        for (
        x in 1 until width - 1
        ) {

            val index =
                y * width + x


            if (
                mask[index] ==
                Color.BLACK
            ) {

                for (
                dy in -1..1
                ) {

                    for (
                    dx in -1..1
                    ) {

                        val neighbour =
                            (
                                    y + dy
                                    ) * width +
                                    (
                                            x + dx
                                            )


                        result[neighbour] =
                            Color.BLACK
                    }
                }
            }
        }
    }


    return result
}


// ======================================================
// Выбираем лучший результат трёх OCR
// ======================================================

fun chooseBestPrice(
    originalText: String,
    grayText: String,
    ledText: String
): String? {
    val original = extractPriceCandidates(originalText)
    val gray = extractPriceCandidates(grayText)
    val led = extractPriceCandidates(ledText)

    // When original and grayscale OCR agree, prefer that shared result.
    val agreedOriginalGray = original.firstOrNull { it in gray }
    if (agreedOriginalGray != null) return agreedOriginalGray

    // The original image is trustworthy only when there is a single
    // price candidate. An unreliable LED mask must not override it.
    if (original.size == 1) return original.single()

    // A gray/LED match provides another independent cross-check.
    val agreedGrayLed = gray.firstOrNull { it in led }
    if (agreedGrayLed != null) return agreedGrayLed

    // No reliable result: particularly NEVER accept LED-only numbers.
    return null
}


// ======================================================
// Получаем возможные цены из OCR текста
// ======================================================


fun extractPriceCandidates(text: String): List<String> {
    if (text.isBlank()) return emptyList()

    val prices = mutableListOf<String>()

    // 1.58, 1.580, 1,58, 1 . 58
    val priceWithSeparator = Regex(
        """(?<!\d)([0-5])\s*[.,]\s*(\d{2,3})(?!\d)"""
    )

    // 158 -> 1.58, 1580 -> 1.580
    val priceWithoutSeparator = Regex(
        """^[0-5]\d{2,3}$"""
    )

    text.lines().forEach { rawLine ->
        val corrected = rawLine
            .uppercase()
            .replace('O', '0')
            .replace('Q', '0')
            .replace('I', '1')
            .replace('L', '1')
            .replace('|', '1')
            .replace('!', '1')
            .replace('S', '5')
            .replace('B', '8')

        priceWithSeparator.findAll(corrected).forEach { match ->
            val value =
                "${match.groupValues[1]}.${match.groupValues[2]}"

            if (isPlausibleFuelPrice(value)) {
                prices.add(value)
            }
        }

        // Tikai tad, ja visa rinda sastāv no cipariem.
        val compact = corrected.filterNot { it.isWhitespace() }

        if (priceWithoutSeparator.matches(compact)) {
            val value = "${compact[0]}.${compact.substring(1)}"

            if (isPlausibleFuelPrice(value)) {
                prices.add(value)
            }
        }
    }

    return prices.distinct()
}


// ======================================================
// Проверка разумного диапазона цены
// ======================================================

fun isPlausibleFuelPrice(
    value: String
): Boolean {

    val number =
        value
            .toDoubleOrNull()
            ?: return false


    // Пока технический диапазон.
    // Потом перенесём нормальную проверку в backend.

    return number in
            0.40..3.50
}


// ======================================================
// Объединяем сырой OCR текст
// ======================================================

fun mergeOcrResults(
    first: String,
    second: String
): String {

    return (
            first.lines() +
                    second.lines()
            )
        .map {
            it.trim()
        }
        .filter {
            it.isNotBlank()
        }
        .distinct()
        .joinToString(
            "\n"
        )
}
