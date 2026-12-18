package io.github.danzuep.usfmbible.infra

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import java.io.File
import java.lang.ref.WeakReference
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.DocumentReader
import io.github.danzuep.usfmbible.core.DocumentWriter
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.ui.PlatformUi
import io.github.danzuep.usfmbible.ui.StringKey
import io.github.danzuep.usfmbible.ui.StringResolver
import io.github.danzuep.usfmbible.ui.TextSizes
import io.github.danzuep.usfmbible.ui.getPrimaryTextSize
import io.github.danzuep.usfmbible.ui.getSecondaryTextSize
import io.github.danzuep.usfmbible.utils.OpenForMokkery
import io.github.danzuep.usfmbible.utils.appVersionName
import kotlin.math.roundToInt

class AndroidStringResolver(private val application: Application) : StringResolver {
    override fun get(key: StringKey): String = application.getString(
        when (key) {
            StringKey.HeaderAvailableTranslations -> R.string.header_available_translations
            StringKey.TranslationDetailId -> R.string.translation_detail_id
            StringKey.TranslationDetailTerritory -> R.string.translation_detail_territory
            StringKey.TranslationDetailLanguage -> R.string.translation_detail_language
            StringKey.TranslationDetailLanguageEnglish -> R.string.translation_detail_language_english
            StringKey.TranslationDetailVernacularTitle -> R.string.translation_detail_vernacular_title
            StringKey.TranslationDetailEnglishTitle -> R.string.translation_detail_english_title
            StringKey.SearchBookmarks -> R.string.title_bookmarks
            StringKey.SearchHighlights -> R.string.title_highlights
            StringKey.SearchNotes -> R.string.title_notes
        }
    )
}

@OpenForMokkery
class AndroidDocumentReader(private val application: Application) : DocumentReader, DocumentWriter {
    override fun readBytes(ref: String, limit: Int): ByteArray {
        val uri = Uri.parse(ref)
        val stream = if (uri.scheme == "file") {
            File(requireNotNull(uri.path) { "Cannot open $ref" }).inputStream()
        } else {
            requireNotNull(application.contentResolver.openInputStream(uri)) { "Cannot open $ref" }
        }
        return stream.use { if (limit == Int.MAX_VALUE) it.readBytes() else it.readNBytes(limit) }
    }

    override fun writeBytes(ref: String, bytes: ByteArray) {
        val stream = requireNotNull(application.contentResolver.openOutputStream(Uri.parse(ref))) { "Cannot open $ref" }
        stream.use { it.write(bytes) }
    }
}

@OpenForMokkery
class AndroidPlatformUi(private val application: Application) : PlatformUi {
    private var currentActivity: WeakReference<Activity>? = null

    init {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                currentActivity = WeakReference(activity)
            }

            override fun onActivityDestroyed(activity: Activity) {
                if (currentActivity?.get() === activity) currentActivity = null
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) = Unit
        })
    }

    override val appVersion: String get() = runCatching { application.appVersionName }.getOrDefault("")

    override fun textSizes(settings: Settings) = TextSizes(
        settings.getPrimaryTextSize(application.resources).roundToInt(),
        settings.getSecondaryTextSize(application.resources).roundToInt(),
    )

    override fun applyNightMode(nightMode: Int) {
        AppCompatDelegate.setDefaultNightMode(
            when (nightMode) {
                Settings.NIGHT_MODE_ON -> AppCompatDelegate.MODE_NIGHT_YES
                Settings.NIGHT_MODE_OFF -> AppCompatDelegate.MODE_NIGHT_NO
                Settings.NIGHT_MODE_FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                else -> throw IllegalArgumentException("Unsupported night mode - $nightMode")
            }
        )
        // Recreate the current activity so the new theme is applied to all views.
        currentActivity?.get()?.recreate()
    }
}
