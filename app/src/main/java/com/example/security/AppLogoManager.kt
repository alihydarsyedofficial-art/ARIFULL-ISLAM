package com.example.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import com.example.R
import java.io.File
import java.io.FileOutputStream

enum class AppLogoPreset(
    val id: String,
    val label: String,
    val aliasClassName: String,
    @DrawableRes val previewDrawable: Int
) {
    DEFAULT(
        id = "default",
        label = "Crimson Classic",
        aliasClassName = "com.example.LauncherDefault",
        previewDrawable = R.drawable.img_launcher_icon
    ),
    CYBER_CYAN(
        id = "cyber_cyan",
        label = "Cyber Cyan",
        aliasClassName = "com.example.LauncherCyberCyan",
        previewDrawable = R.drawable.ic_logo_cyber_cyan
    ),
    STEALTH_GOLD(
        id = "stealth_gold",
        label = "Stealth Gold",
        aliasClassName = "com.example.LauncherStealthGold",
        previewDrawable = R.drawable.ic_logo_stealth_gold
    ),
    MATRIX_GREEN(
        id = "matrix_green",
        label = "Matrix Green",
        aliasClassName = "com.example.LauncherMatrixGreen",
        previewDrawable = R.drawable.ic_logo_matrix_green
    );

    companion object {
        fun fromId(id: String?): AppLogoPreset {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT
        }
    }
}

object AppLogoManager {
    private const val PREFS_NAME = "tricka4if_logo_prefs"
    private const val KEY_ACTIVE_LOGO = "active_logo_id"
    private const val KEY_CUSTOM_LOGO_VER = "custom_logo_version"
    private const val CUSTOM_LOGO_FILE = "custom_app_logo.png"

    fun getActivePreset(context: Context): AppLogoPreset {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLogoPreset.fromId(prefs.getString(KEY_ACTIVE_LOGO, AppLogoPreset.DEFAULT.id))
    }

    fun getCustomLogoVersion(context: Context): Long {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_CUSTOM_LOGO_VER, 0L)
    }

    fun getCustomLogoFile(context: Context): File? {
        val f = File(context.filesDir, CUSTOM_LOGO_FILE)
        return if (f.exists() && f.length() > 0L) f else null
    }

    /**
     * Safely downsamples and saves a user-picked image from the Android Photo Picker
     * into app-private internal storage as a crisp 256x256 PNG (zero storage permissions).
     */
    fun saveCustomLogoFromUri(context: Context, uri: Uri): File? {
        return runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxDim / sampleSize > 512) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val targetSize = 256
            val minSide = minOf(decoded.width, decoded.height)
            val cropX = ((decoded.width - minSide) / 2).coerceAtLeast(0)
            val cropY = ((decoded.height - minSide) / 2).coerceAtLeast(0)
            val square = Bitmap.createBitmap(decoded, cropX, cropY, minSide, minSide)
            val scaled = Bitmap.createScaledBitmap(square, targetSize, targetSize, true)

            val outFile = File(context.filesDir, CUSTOM_LOGO_FILE)
            try {
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
            } finally {
                if (!scaled.isRecycled && scaled !== square && scaled !== decoded) scaled.recycle()
                if (!square.isRecycled && square !== decoded) square.recycle()
                if (!decoded.isRecycled) decoded.recycle()
            }

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_CUSTOM_LOGO_VER, System.currentTimeMillis())
                .apply()
            outFile
        }.getOrNull()
    }

    fun clearCustomLogo(context: Context) {
        runCatching {
            val f = File(context.filesDir, CUSTOM_LOGO_FILE)
            if (f.exists()) f.delete()
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_CUSTOM_LOGO_VER, System.currentTimeMillis())
                .apply()
        }
    }

    /**
     * Switches the Android home-screen launcher icon by enabling the chosen
     * <activity-alias> and disabling the others without killing the active app process.
     */
    fun applyLogoPreset(context: Context, preset: AppLogoPreset): Boolean {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            pm.setComponentEnabledSetting(
                ComponentName(pkg, preset.aliasClassName),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            AppLogoPreset.entries.forEach { entry ->
                if (entry != preset) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, entry.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ACTIVE_LOGO, preset.id)
                .apply()
            true
        }.getOrDefault(false)
    }
}
