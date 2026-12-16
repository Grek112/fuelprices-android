package com.example.degvielascenas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_IMAGE_BYTES = 512 * 1024
private const val MAX_SIDE = 1200

internal fun Modifier.promotionBannerFrame(): Modifier =
    fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF2F3F4))

internal fun hasUploadedPromotionImage(promotion: PromotionDto): Boolean =
    promotion.imageName?.startsWith("uploaded-") == true

internal suspend fun preparePromotionImage(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val w = info.size.width; val h = info.size.height
            require(w in 1..20000 && h in 1..20000)
            val factor = minOf(1.0, MAX_SIDE.toDouble() / maxOf(w, h))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(maxOf(1, (w * factor).toInt()), maxOf(1, (h * factor).toInt()))
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth in 1..20000 && bounds.outHeight in 1..20000)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Invalid image")
    }
    val opaque = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
    try {
        Canvas(opaque).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(decoded, 0f, 0f, null) }
        for (quality in listOf(85, 72, 60, 45, 30)) {
            val out = ByteArrayOutputStream()
            check(opaque.compress(Bitmap.CompressFormat.JPEG, quality, out))
            if (out.size() <= MAX_IMAGE_BYTES) return@withContext out.toByteArray()
        }
        error("Image too large")
    } finally { opaque.recycle(); decoded.recycle() }
}

@Composable
internal fun PromotionUploadedImage(
    promotion: PromotionDto,
    modifier: Modifier,
    admin: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit
) {
    if (!hasUploadedPromotionImage(promotion)) { fallback(); return }
    var bitmap by remember(promotion.id, promotion.imageName, admin) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(promotion.id, promotion.imageName, admin) {
        try {
            bitmap = withContext(Dispatchers.IO) {
                val api = ApiClient.stationApi
                val body = if (admin) api.adminPromotionImage(promotion.id) else api.promotionImage(promotion.id)
                body.use {
                    require(it.contentLength() <= MAX_IMAGE_BYTES)
                    val data = it.bytes()
                    require(data.size in 1..MAX_IMAGE_BYTES)
                    BitmapFactory.decodeByteArray(data, 0, data.size)
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { bitmap = null }
    }
    val value = bitmap
    if (value != null) {
        Image(value.asImageBitmap(), promotion.title, modifier, contentScale = contentScale)
    } else fallback()
}
