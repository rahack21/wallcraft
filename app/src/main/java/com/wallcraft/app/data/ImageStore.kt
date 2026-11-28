package com.wallcraft.app.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Image files: offline copies, share/export files and the Coil caches. */
class ImageStore(
    private val context: Context,
    private val imageLoader: ImageLoader,
) {
    private val offlineDir: File get() = File(context.filesDir, "offline").apply { mkdirs() }
    private val shareDir: File get() = File(context.cacheDir, "shared").apply { mkdirs() }

    suspend fun loadBitmap(data: Any): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(data)
            .allowHardware(false)
            .size(Size.ORIGINAL)
            .build()
        return (imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
    }

    /** Warms the disk cache so the grid shows instantly next time, even offline. */
    suspend fun prefetch(url: String) {
        imageLoader.execute(
            ImageRequest.Builder(context)
                .data(url)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
        )
    }

    suspend fun saveOffline(id: String, url: String): File = withContext(Dispatchers.IO) {
        File(offlineDir, "${safeName(id)}.jpg").also { writeImage(url, it) }
    }

    suspend fun shareFile(id: String, localPath: String?, url: String): File =
        withContext(Dispatchers.IO) {
            val target = File(shareDir, "${safeName(id)}.jpg")
            val local = localPath?.let(::File)
            if (local != null && local.exists()) local.copyTo(target, overwrite = true)
            else writeImage(url, target)
            target
        }

    fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Exports to Pictures/WallCraft so the image shows up in the user's gallery. */
    suspend fun saveToGallery(file: File, displayName: String): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/WallCraft")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Couldn't create gallery entry")
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            ?: throw IOException("Couldn't write to gallery")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri
    }

    fun imageCacheBytes(): Long = imageLoader.diskCache?.size ?: 0L

    @OptIn(ExperimentalCoilApi::class)
    fun clearImageCache() {
        imageLoader.memoryCache?.clear()
        imageLoader.diskCache?.clear()
    }

    /** Copies the original bytes from Coil's disk cache (no re-encoding) when possible. */
    private suspend fun writeImage(url: String, target: File) {
        val result = imageLoader.execute(
            ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(Size.ORIGINAL)
                .build()
        )
        if (result !is SuccessResult) throw IOException("Couldn't download the image")
        val snapshot = result.diskCacheKey?.let { imageLoader.diskCache?.openSnapshot(it) }
        if (snapshot != null) {
            snapshot.use { it.data.toFile().copyTo(target, overwrite = true) }
        } else {
            val bitmap = result.drawable.toBitmap()
            FileOutputStream(target).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        }
    }

    private fun safeName(id: String) = id.replace(Regex("[^A-Za-z0-9._-]"), "_")
}
