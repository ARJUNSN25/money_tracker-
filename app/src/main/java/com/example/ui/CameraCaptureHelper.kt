package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

private const val CAMERA_DIR_NAME = "camera_photos"
private const val STALE_TEMP_AGE_MS = 24L * 60L * 60L * 1000L

/**
 * Creates a temporary app-private FileProvider URI for capturing product/receipt photos
 * without requesting broad external storage permissions.
 */
fun createTempCameraPhotoUri(context: Context): Uri? {
    return try {
        val dir = File(context.cacheDir, CAMERA_DIR_NAME)
        if (!dir.exists() && !dir.mkdirs()) {
            Log.e("CameraCapture", "Unable to create camera cache directory")
            return null
        }

        // Remove stale temp captures to keep cache lean
        val cutoff = System.currentTimeMillis() - STALE_TEMP_AGE_MS
        dir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile && oldFile.lastModified() < cutoff) {
                oldFile.delete()
            }
        }

        val photoFile = File(
            dir,
            "product_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg",
        )
        photoFile.createNewFile()
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile,
        )
    } catch (e: Exception) {
        Log.e("CameraCapture", "Failed to create temp camera URI", e)
        null
    }
}

/**
 * Deletes an unused temp capture file strictly inside app cache/camera_photos.
 */
fun deleteTempCameraPhotoIfOwned(context: Context, uri: Uri?) {
    if (uri == null || uri.scheme != "content") return
    if (uri.authority != "${context.packageName}.fileprovider") return
    try {
        val name = uri.lastPathSegment ?: return
        if (name.contains('/') || name.contains('\\') || name.contains("..")) return
        val dir = File(context.cacheDir, CAMERA_DIR_NAME).canonicalFile
        val target = File(dir, name).canonicalFile
        if (target.path.startsWith(dir.path + File.separator) && target.exists()) {
            target.delete()
        }
    } catch (e: Exception) {
        Log.w("CameraCapture", "Could not clean up temp photo: ${e.message}")
    }
}
