package com.appautomation.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast

/**
 * Opens URLs / store pages from the UI without crashing on bad input (B2).
 * An empty URL or a missing handler shows a toast instead of throwing.
 */
object UrlOpener {
    private const val TAG = "UrlOpener"
    private const val PLAY_STORE_PACKAGE = "com.android.vending"

    /** True when [url] is a non-blank http(s) link. */
    fun isValidHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try { Uri.parse(url.trim()) } catch (e: Exception) { return false }
        return uri.scheme == "http" || uri.scheme == "https"
    }

    /** Open a web link in the default browser. Returns false when nothing was opened. */
    fun openUrl(context: Context, url: String?, emptyMessage: String = "Link kosong"): Boolean {
        if (!isValidHttpUrl(url)) {
            Toast.makeText(context, emptyMessage, Toast.LENGTH_SHORT).show()
            return false
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url!!.trim())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(context, intent)
    }

    /** Open an app's Play Store page: Play Store app first, browser as fallback. */
    fun openPlayStore(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) {
            Toast.makeText(context, "Package kosong", Toast.LENGTH_SHORT).show()
            return false
        }
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
            .setPackage(PLAY_STORE_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (start(context, market, quiet = true)) return true
        return openUrl(context, "https://play.google.com/store/apps/details?id=$packageName")
    }

    private fun start(context: Context, intent: Intent, quiet: Boolean = false): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No activity for ${intent.data}")
        if (!quiet) Toast.makeText(context, "Tidak ada aplikasi untuk membuka link", Toast.LENGTH_SHORT).show()
        false
    } catch (e: Exception) {
        Log.e(TAG, "Failed to open ${intent.data}", e)
        if (!quiet) Toast.makeText(context, "Gagal membuka link", Toast.LENGTH_SHORT).show()
        false
    }
}
