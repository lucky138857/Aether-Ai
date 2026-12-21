package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.AttachedDoc
import com.example.data.MERCHANT_UPI_ID
import com.example.data.MERCHANT_UPI_NAME
import com.example.data.PlanTier
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object FileHelper {

    fun loadBitmapScaled(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val largest = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (largest / sample > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment ?: "document"
        } catch (_: Exception) {
            "document"
        }
    }

    fun readDocument(context: Context, uri: Uri): AttachedDoc? {
        return try {
            val name = getDisplayName(context, uri)
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            if (mime.startsWith("image/")) {
                val bmp = loadBitmapScaled(context, uri) ?: return null
                AttachedDoc(name = name, mimeType = mime, bitmap = bmp)
            } else if (mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)) {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
                if (bytes.size > 18 * 1024 * 1024) {
                    AttachedDoc(name = name, mimeType = mime, textContent = null)
                } else {
                    AttachedDoc(name = name, mimeType = "application/pdf", pdfBytes = bytes)
                }
            } else {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    it.readText().take(35_000)
                } ?: return null
                AttachedDoc(name = name, mimeType = mime, textContent = text)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun saveImageInternal(context: Context, bitmap: Bitmap): String {
        val dir = File(context.filesDir, "generated_images").apply { mkdirs() }
        val file = File(dir, "aether_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return file.absolutePath
    }

    fun saveImageToGallery(context: Context, bitmap: Bitmap, title: String): Result<String> {
        return try {
            val filename = "AetherAI_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.DESCRIPTION, title.take(120))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AetherAI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return Result.failure(IllegalStateException("Could not create gallery entry."))
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            Result.success(filename)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun loadInternalBitmap(path: String): Bitmap? {
        return try {
            val file = File(path)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        } catch (_: Exception) {
            null
        }
    }

    fun buildUpiPaymentIntent(
        plan: PlanTier,
        userEmail: String,
        amountOverride: Long? = null,
        couponCode: String? = null
    ): Intent {
        val finalAmount = amountOverride ?: plan.priceInr.toLong()
        val noteSuffix = if (!couponCode.isNullOrBlank()) " [Coupon: $couponCode]" else ""
        val uri = Uri.parse("upi://pay").buildUpon()
            .appendQueryParameter("pa", MERCHANT_UPI_ID)
            .appendQueryParameter("pn", MERCHANT_UPI_NAME)
            .appendQueryParameter("am", finalAmount.toString())
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tn", "Aether AI ${plan.displayName} Plan ($userEmail)$noteSuffix")
            .build()
        return Intent(Intent.ACTION_VIEW, uri)
    }

    fun buildShareTextIntent(subject: String, body: String): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return Intent.createChooser(send, subject)
    }
}
