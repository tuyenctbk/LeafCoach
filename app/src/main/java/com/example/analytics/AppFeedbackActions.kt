package com.example.analytics

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "AppFeedbackActions"

data class UpdateCheckResult(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val releaseNotes: String,
    val isUpdateAvailable: Boolean,
    val statusMessage: String
)

enum class UrlLaunchOutcome {
    OPENED_EXTERNAL,
    COPIED_CLIPBOARD_FALLBACK,
    FAILED
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object AppFeedbackActions {

    fun copyToClipboard(context: Context, label: String, text: String): Boolean {
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.onFailure {
            Log.w(TAG, "Clipboard copy failed", it)
        }.getOrDefault(false)
    }

    fun openExternalUrlWithFallback(
        context: Context,
        url: String,
        clipboardLabel: String
    ): UrlLaunchOutcome {
        val activity = context.findActivity()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            if (activity == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val launched = runCatching {
            (activity ?: context).startActivity(intent)
            true
        }.onFailure {
            Log.w(TAG, "No handler for URL $url; falling back to clipboard", it)
        }.getOrDefault(false)

        if (launched) return UrlLaunchOutcome.OPENED_EXTERNAL
        return if (copyToClipboard(context, clipboardLabel, url)) {
            UrlLaunchOutcome.COPIED_CLIPBOARD_FALLBACK
        } else {
            UrlLaunchOutcome.FAILED
        }
    }

    fun shareText(context: Context, subject: String, body: String, chooserTitle: String): Boolean {
        val activity = context.findActivity()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return runCatching {
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                if (activity == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            (activity ?: context).startActivity(chooser)
            true
        }.onFailure {
            Log.w(TAG, "Unable to open share sheet", it)
        }.getOrDefault(false)
    }

    fun shareApp(context: Context): Boolean {
        val appName = context.getString(R.string.app_name)
        val playUrl = "https://play.google.com/store/apps/details?id=${context.packageName}"
        val shareText = "I've been keeping my houseplants healthier with $appName — adaptive soil check-backs, ASPCA pet safety, and AI leaf triage. Check it out: $playUrl"
        return shareText(
            context = context,
            subject = "Try $appName for happier houseplants",
            body = shareText,
            chooserTitle = "Share $appName"
        )
    }

    fun shareDonationLink(context: Context, url: String): Boolean {
        val appName = context.getString(R.string.app_name)
        return shareText(
            context = context,
            subject = "Support $appName",
            body = "Support independent, 100% offline & ad-free development of $appName: $url",
            chooserTitle = "Share Support Link"
        )
    }

    fun openPlayStoreListing(context: Context): Boolean {
        val pkg = context.packageName
        val activity = context.findActivity()
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMarket = runCatching {
            (activity ?: context).startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (openedMarket) return true

        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
        ).apply {
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            (activity ?: context).startActivity(webIntent)
            true
        }.onFailure {
            Log.w(TAG, "Unable to open Play Store listing", it)
        }.getOrDefault(false)
    }

    /**
     * Checks an optional configured version manifest or Google Play metadata.
     * Never invents fake updates when offline or when no remote release feed is configured.
     */
    suspend fun checkForAppUpdate(
        context: Context,
        manifestUrl: String? = null
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentCode = BuildConfig.VERSION_CODE
        val currentName = BuildConfig.VERSION_NAME

        if (manifestUrl.isNullOrBlank()) {
            return@withContext UpdateCheckResult(
                latestVersionCode = currentCode,
                latestVersionName = currentName,
                releaseNotes = "",
                isUpdateAvailable = false,
                statusMessage = "You're on the latest release (v$currentName · build $currentCode)."
            )
        }

        val fetched = runCatching {
            val conn = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
            }
            try {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val code = json.optInt("versionCode", currentCode)
                    val name = json.optString("versionName", currentName)
                    val notes = json.optString("releaseNotes", "")
                    Triple(code, name, notes)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        if (fetched == null) {
            return@withContext UpdateCheckResult(
                latestVersionCode = currentCode,
                latestVersionName = currentName,
                releaseNotes = "",
                isUpdateAvailable = false,
                statusMessage = "Running v$currentName. Could not reach update feed right now."
            )
        }

        val (remoteCode, remoteName, notes) = fetched
        val hasUpdate = remoteCode > currentCode
        UpdateCheckResult(
            latestVersionCode = remoteCode,
            latestVersionName = remoteName,
            releaseNotes = notes,
            isUpdateAvailable = hasUpdate,
            statusMessage = if (hasUpdate) {
                "LeafCoach v$remoteName is available!"
            } else {
                "You're up to date (v$currentName)."
            }
        )
    }
}
