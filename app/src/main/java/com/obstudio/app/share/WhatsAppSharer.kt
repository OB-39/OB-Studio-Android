package com.obstudio.app.share

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.obstudio.app.R
import com.obstudio.app.media.OptimizedOutputFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class WhatsAppAvailability(
    val isWhatsAppInstalled: Boolean = false,
    val isWhatsAppBusinessInstalled: Boolean = false
)

sealed interface ShareOutcome {
    data object Launched : ShareOutcome
    data class NotInstalled(val packageName: String, val message: String) : ShareOutcome
    data class Failed(val message: String) : ShareOutcome
}

sealed interface GallerySaveOutcome {
    data class Saved(val count: Int) : GallerySaveOutcome
    data object PermissionRequired : GallerySaveOutcome
    data class Failed(val message: String) : GallerySaveOutcome
}

/**
 * Gère le partage sécurisé via FileProvider vers WhatsApp, WhatsApp Business ou le sélecteur
 * Android, ainsi que l'enregistrement optionnel dans la galerie (album "OB Studio").
 */
class WhatsAppSharer(private val context: Context) {

    companion object {
        const val PACKAGE_WHATSAPP = "com.whatsapp"
        const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        const val GALLERY_ALBUM_NAME = "OB Studio"
    }

    fun checkAvailability(): WhatsAppAvailability {
        return WhatsAppAvailability(
            isWhatsAppInstalled = isPackageInstalled(PACKAGE_WHATSAPP),
            isWhatsAppBusinessInstalled = isPackageInstalled(PACKAGE_WHATSAPP_BUSINESS)
        )
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun getContentUri(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun shareToWhatsApp(
        activityContext: Context,
        outputs: List<OptimizedOutputFile>,
        business: Boolean
    ): ShareOutcome {
        val targetPackage = if (business) PACKAGE_WHATSAPP_BUSINESS else PACKAGE_WHATSAPP
        if (!isPackageInstalled(targetPackage)) {
            val msg = if (business) {
                context.getString(R.string.whatsapp_business_not_installed)
            } else {
                context.getString(R.string.whatsapp_not_installed)
            }
            return ShareOutcome.NotInstalled(targetPackage, msg)
        }

        val intent = buildShareIntent(outputs).apply {
            setPackage(targetPackage)
        }

        return try {
            activityContext.startActivity(intent)
            ShareOutcome.Launched
        } catch (_: ActivityNotFoundException) {
            val msg = if (business) {
                context.getString(R.string.whatsapp_business_not_installed)
            } else {
                context.getString(R.string.whatsapp_not_installed)
            }
            ShareOutcome.NotInstalled(targetPackage, msg)
        } catch (t: Throwable) {
            ShareOutcome.Failed(t.localizedMessage ?: t.javaClass.simpleName)
        }
    }

    fun shareWithChooser(
        activityContext: Context,
        outputs: List<OptimizedOutputFile>
    ): ShareOutcome {
        return try {
            val baseIntent = buildShareIntent(outputs)
            val chooser = Intent.createChooser(
                baseIntent,
                context.getString(R.string.share_chooser_title)
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(chooser)
            ShareOutcome.Launched
        } catch (t: Throwable) {
            ShareOutcome.Failed(t.localizedMessage ?: t.javaClass.simpleName)
        }
    }

    private fun buildShareIntent(outputs: List<OptimizedOutputFile>): Intent {
        require(outputs.isNotEmpty()) { "Aucun fichier à partager." }
        val mimeType = outputs.first().mimeType

        return if (outputs.size == 1) {
            val file = outputs.first().file
            val uri = getContentUri(file)
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList<Uri>(outputs.size)
            var clipData: ClipData? = null
            outputs.forEach { output ->
                val uri = getContentUri(output.file)
                uris.add(uri)
                clipData = if (clipData == null) {
                    ClipData.newUri(context.contentResolver, output.file.name, uri)
                } else {
                    clipData?.apply { addItem(ClipData.Item(uri)) }
                }
            }
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun needsLegacyGalleryPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != PackageManager.PERMISSION_GRANTED
    }

    /**
     * Enregistre le ou les fichiers optimisés dans la galerie système :
     * - Vidéos : Movies/OB Studio
     * - Photos : Pictures/OB Studio
     */
    suspend fun saveToGallery(outputs: List<OptimizedOutputFile>): GallerySaveOutcome =
        withContext(Dispatchers.IO) {
            if (needsLegacyGalleryPermission()) {
                return@withContext GallerySaveOutcome.PermissionRequired
            }

            try {
                var savedCount = 0
                outputs.forEach { output ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        saveWithMediaStoreQ(output)
                    } else {
                        saveWithLegacyPublicDir(output)
                    }
                    savedCount++
                }
                GallerySaveOutcome.Saved(savedCount)
            } catch (t: Throwable) {
                GallerySaveOutcome.Failed(
                    context.getString(
                        R.string.gallery_save_error,
                        t.localizedMessage ?: t.javaClass.simpleName
                    )
                )
            }
        }

    private fun saveWithMediaStoreQ(output: OptimizedOutputFile) {
        val isVideo = output.mimeType.startsWith("video/")
        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val relativeRoot = if (isVideo) {
            Environment.DIRECTORY_MOVIES
        } else {
            Environment.DIRECTORY_PICTURES
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, output.file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, output.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$relativeRoot/$GALLERY_ALBUM_NAME")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val insertedUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Insertion MediaStore refusée.")

        try {
            resolver.openOutputStream(insertedUri)?.use { outStream ->
                FileInputStream(output.file).use { inStream ->
                    inStream.copyTo(outStream, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Flux d'écriture MediaStore indisponible.")

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(insertedUri, values, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveWithLegacyPublicDir(output: OptimizedOutputFile) {
        val isVideo = output.mimeType.startsWith("video/")
        val baseDir = Environment.getExternalStoragePublicDirectory(
            if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        )
        val albumDir = File(baseDir, GALLERY_ALBUM_NAME)
        if (!albumDir.exists()) {
            albumDir.mkdirs()
        }
        val destFile = File(albumDir, output.file.name)
        FileInputStream(output.file).use { input ->
            FileOutputStream(destFile).use { out ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(destFile.absolutePath),
            arrayOf(output.mimeType),
            null
        )
    }
}
