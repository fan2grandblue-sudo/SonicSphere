package com.sonicsphere.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

/**
 * Saves an instrumented-test bitmap as PNG into the emulator gallery
 * (Pictures/SonicSphereV020/<name>) so it can be pulled with adb for the v0.20 UI report.
 * Falls back to the app-specific external files dir when MediaStore is unavailable.
 */
fun saveScreenshotPng(context: Context, bitmap: Bitmap, name: String) {
    runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SonicSphereV020")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching
        resolver.openOutputStream(uri)?.use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return
    }
    runCatching {
        val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, name)).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }
}
