package com.example.service

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.SafeHerApplication
import com.example.media.ScanMediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Watches new images and videos added to MediaStore (when user explicitly consents and grants
 * media access) so saved WhatsApp/Telegram/TikTok/Screenshot files are screened once locally.
 */
class GalleryMediaWatcher(
    private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handler = Handler(Looper.getMainLooper())
    private val processedIds = LinkedHashMap<String, Long>(128, 0.75f, true)
    private var startedAtSec: Long = System.currentTimeMillis() / 1000L
    private var registered = false

    private val imageObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            handleChange(uri, isVideo = false)
        }
    }

    private val videoObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            handleChange(uri, isVideo = true)
        }
    }

    fun start() {
        if (registered || !hasMediaReadPermission(context)) return
        startedAtSec = (System.currentTimeMillis() / 1000L) - 10L
        runCatching {
            val resolver = context.contentResolver
            resolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                imageObserver
            )
            resolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                videoObserver
            )
            registered = true
        }
    }

    fun stop() {
        if (!registered) return
        runCatching {
            context.contentResolver.unregisterContentObserver(imageObserver)
            context.contentResolver.unregisterContentObserver(videoObserver)
        }
        registered = false
    }

    fun destroy() {
        stop()
        runCatching { scope.cancel() }
    }

    private fun handleChange(changedUri: Uri?, isVideo: Boolean) {
        if (!hasMediaReadPermission(context)) return
        scope.launch {
            runCatching {
                val resolver = context.contentResolver
                val collection = if (isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val item = queryLatestMediaItem(resolver, collection, changedUri, isVideo) ?: return@runCatching
                val dedupKey = "${if (isVideo) "V" else "I"}_${item.id}"
                val shouldAnalyze = synchronized(processedIds) {
                    if (processedIds.containsKey(dedupKey)) {
                        false
                    } else {
                        processedIds[dedupKey] = System.currentTimeMillis()
                        if (processedIds.size > 160) {
                            val eldest = processedIds.entries.firstOrNull()?.key
                            if (eldest != null) processedIds.remove(eldest)
                        }
                        true
                    }
                }
                if (!shouldAnalyze) return@runCatching

                val app = context.applicationContext as? SafeHerApplication ?: return@runCatching
                app.container.protectionAgentController.processGalleryMedia(
                    mediaUri = item.contentUri,
                    mediaType = if (isVideo) ScanMediaType.VIDEO else ScanMediaType.IMAGE,
                    sourcePackage = item.inferredSourcePackage,
                    displayName = item.displayName
                )
            }
        }
    }

    private data class ObservedMediaItem(
        val id: Long,
        val contentUri: Uri,
        val displayName: String,
        val inferredSourcePackage: String
    )

    private fun queryLatestMediaItem(
        resolver: ContentResolver,
        collection: Uri,
        changedUri: Uri?,
        isVideo: Boolean
    ): ObservedMediaItem? {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATE_ADDED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.MediaColumns.DATA)
            }
        }.toTypedArray()

        val targetUri = if (changedUri != null && changedUri.lastPathSegment?.toLongOrNull() != null) {
            changedUri
        } else {
            collection
        }

        val cursor = resolver.query(
            targetUri,
            projection,
            "${MediaStore.MediaColumns.DATE_ADDED} >= ?",
            arrayOf(startedAtSec.toString()),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        ) ?: return null

        cursor.use { c ->
            if (!c.moveToFirst()) return null
            val idIdx = c.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.MediaColumns.RELATIVE_PATH
            } else {
                @Suppress("DEPRECATION")
                MediaStore.MediaColumns.DATA
            }
            val pathIdx = c.getColumnIndex(pathCol)
            if (idIdx < 0) return null

            val id = c.getLong(idIdx)
            val displayName = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else "media"
            val path = if (pathIdx >= 0) c.getString(pathIdx).orEmpty() else ""
            val contentUri = ContentUris.withAppendedId(collection, id)
            val sourcePkg = inferSourcePackageFromPath(path, displayName, isVideo)
            return ObservedMediaItem(
                id = id,
                contentUri = contentUri,
                displayName = displayName,
                inferredSourcePackage = sourcePkg
            )
        }
    }

    companion object {
        fun inferSourcePackageFromPath(
            relativePathOrData: String,
            displayName: String,
            isVideo: Boolean
        ): String {
            val combined = "$relativePathOrData $displayName".lowercase()
            return when {
                combined.contains("whatsapp") -> "com.whatsapp"
                combined.contains("telegram") -> "org.telegram.messenger"
                combined.contains("instagram") -> "com.instagram.android"
                combined.contains("tiktok") || combined.contains("musically") -> "com.zhiliaoapp.musically"
                combined.contains("messenger") -> "com.facebook.orca"
                else -> if (isVideo) "com.safeher.compatible.other" else "com.safeher.compatible.other"
            }
        }

        fun hasMediaReadPermission(context: Context): Boolean {
            return when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                }
                else -> {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
    }
}
