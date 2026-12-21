package com.buffy.photomusic.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

private const val MIME_VIDEO = "video/mp4"

private val GALLERY_PACKAGES = listOf(
    "com.google.android.apps.photos",
    "com.sec.android.gallery3d",
    "com.miui.gallery",
    "com.coloros.gallery3d",
    "com.oplus.gallery",
    "com.oneplus.gallery",
    "com.huawei.gallery",
    "com.android.gallery3d",
    "com.motorola.gallery",
    "com.transsionGallery",
)

/** Opens the exported video with the user's default player (or asks which app to use). */
fun openVideoExternally(context: Context, uri: Uri, type: String = MIME_VIDEO) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, type)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Videoyu aç").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        toast(context, "Videoyu açacak bir uygulama bulunamadı.")
    } catch (_: Exception) {
        toast(context, "Video açılamadı.")
    }
}

/** Shares the exported video through Android's share sheet. */
fun shareVideo(context: Context, uri: Uri, type: String = MIME_VIDEO) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        this.type = type
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        clipData = android.content.ClipData.newUri(context.contentResolver, "edited_video", uri)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Videoyu paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        toast(context, "Paylaşım yapılabilecek bir uygulama bulunamadı.")
    } catch (_: Exception) {
        toast(context, "Video paylaşılamadı.")
    }
}

/**
 * Tries to open the video directly in a known gallery app. Android has no public
 * "show this item in gallery" intent, so if no gallery app accepts ACTION_VIEW we fall back
 * to the normal app chooser.
 */
fun openInGallery(context: Context, uri: Uri, type: String = MIME_VIDEO) {
    val base = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, type)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val packageManager = context.packageManager
    val handlesView = packageManager.queryIntentActivities(base, 0).mapNotNull { it.activityInfo?.packageName }.toSet()
    for (gallery in GALLERY_PACKAGES) {
        if (gallery in handlesView) {
            val direct = Intent(base).setPackage(gallery)
            try {
                context.startActivity(direct)
                return
            } catch (_: Exception) {
                // Try the next gallery app.
            }
        }
    }
    try {
        context.startActivity(Intent.createChooser(base, "Galeride aç").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        toast(context, "Galeri uygulaması bulunamadı.")
    }
}

fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
