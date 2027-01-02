package com.set.app.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Fotos do perfil (avatar e banner): escolhidas pelo seletor do sistema, redimensionadas
 * e guardadas como JPEG dentro de filesDir/profile. O banco guarda apenas o caminho.
 * Nenhuma permissão de armazenamento é necessária.
 */
object ProfileImages {

    private const val DIR = "profile"
    const val AVATAR_FILE = "avatar.jpg"
    const val BANNER_FILE = "banner.jpg"

    private const val AVATAR_MAX_SIDE = 720
    private const val BANNER_MAX_SIDE = 1600

    fun saveAvatar(context: Context, uri: Uri): String? =
        save(context, uri, AVATAR_FILE, AVATAR_MAX_SIDE, 88)

    fun saveBanner(context: Context, uri: Uri): String? =
        save(context, uri, BANNER_FILE, BANNER_MAX_SIDE, 86)

    fun loadAvatar(path: String?): Bitmap? = load(path, AVATAR_MAX_SIDE)

    fun loadBanner(path: String?): Bitmap? = load(path, BANNER_MAX_SIDE)

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    private fun save(context: Context, uri: Uri, fileName: String, maxSide: Int, quality: Int): String? {
        val bitmap = decodeScaled(context, uri, maxSide) ?: return null
        try {
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val target = File(dir, fileName)
            val tmp = File(dir, "$fileName.tmp")
            FileOutputStream(tmp).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                    throw IOException("Não foi possível comprimir a imagem")
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            return target.absolutePath
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeScaled(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                if (w > 0 && h > 0) {
                    val scale = minOf(1f, maxSide.toFloat() / max(w, h).toFloat())
                    if (scale < 1f) {
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            val longest = max(w, h)
            while (longest / sample > maxSide) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null
            val longestDecoded = max(decoded.width, decoded.height)
            if (longestDecoded > maxSide) {
                val scale = maxSide.toFloat() / longestDecoded.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
                if (scaled != decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        }
    }

    private fun load(path: String?, maxSide: Int): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val longest = max(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return null
            var sample = 1
            while (longest / sample > maxSide * 2) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(path, options)
        }.getOrNull()
    }
}
