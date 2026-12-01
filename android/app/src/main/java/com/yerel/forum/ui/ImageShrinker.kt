package com.yerel.forum.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Galeriden seçilen resmi yüklemeye hazırlar: büyükse küçültür ve JPEG'e çevirir (en fazla ~5 MB). */
object ImageShrinker {
    private const val MAX_BYTES = 5 * 1024 * 1024
    private const val KEEP_UNDER = 1_500_000      // bu boyutun altındaki PNG/JPEG/WEBP olduğu gibi gider
    private const val MAX_SIDE = 1920

    fun prepare(ctx: Context, uri: Uri): Triple<ByteArray, String, String> {
        val cr = ctx.contentResolver
        val mime = cr.getType(uri)?.lowercase() ?: "image/jpeg"
        val raw = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Resim okunamadı")
        val ext = mapOf("image/png" to "png", "image/gif" to "gif", "image/webp" to "webp")[mime] ?: "jpg"

        // GIF animasyonu bozulmasın diye küçültülmez
        if (mime == "image/gif") {
            if (raw.size > MAX_BYTES) throw IOException("GIF en fazla 5 MB olabilir")
            return Triple(raw, mime, "resim.gif")
        }
        if (raw.size <= KEEP_UNDER && mime in setOf("image/jpeg", "image/png", "image/webp")) return Triple(raw, mime, "resim.$ext")

        // Boyutları oku, uygun örnekleme ile çöz
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0) throw IOException("Bu dosya bir resim değil")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Resim açılamadı")
        val scale = MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
        val sized = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp

        var quality = 85
        var out: ByteArray
        do {
            out = ByteArrayOutputStream().use { sized.compress(Bitmap.CompressFormat.JPEG, quality, it); it.toByteArray() }
            quality -= 10
        } while (out.size > MAX_BYTES && quality >= 40)
        if (sized !== bmp) sized.recycle()
        bmp.recycle()
        if (out.size > MAX_BYTES) throw IOException("Resim çok büyük")
        return Triple(out, "image/jpeg", "resim.jpg")
    }
}
