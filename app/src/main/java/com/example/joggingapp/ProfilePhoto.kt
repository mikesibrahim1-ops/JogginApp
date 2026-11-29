package com.example.joggingapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayOutputStream

/** The user's profile picture, and the small copy of it that accepted buddies can be shown. */
object ProfilePhoto {

    /** Bumped whenever the picture file changes, so the map redraws it. */
    var version by mutableStateOf(0)

    /** Side of the square thumbnail sent to buddies; keeps it to a few kilobytes. */
    private const val SHARE_PX = 128

    /** The picture as a centred square of about [px] pixels, or null when there is none. */
    fun load(context: Context, px: Int): Bitmap? {
        val path = context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
            .getString("profile_pic_path", null) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
        val full = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val side = minOf(full.width, full.height)
        val square = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
        return Bitmap.createScaledBitmap(square, px, px, true)
    }

    /** The thumbnail as base64 JPEG (re-encoded, so no photo metadata goes with it). */
    fun thumbnail(context: Context): String? {
        val bitmap = load(context, SHARE_PX) ?: return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** A buddy's thumbnail, or null if it isn't a usable small image. */
    fun decode(base64: String): Bitmap? = try {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        // A small file can still declare a huge image, so check before decoding it.
        if (bounds.outWidth in 1..512 && bounds.outHeight in 1..512)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
    } catch (_: IllegalArgumentException) {
        null
    }
}
