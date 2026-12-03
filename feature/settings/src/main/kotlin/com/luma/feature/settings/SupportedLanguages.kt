package com.luma.feature.settings

import android.content.Context
import android.content.res.XmlResourceParser
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/**
 * One UI language the app ships. The list comes from the app's res/xml/locales_config.xml, so adding a
 * language (ja, hi, ...) means adding its values-xx strings and one `<locale>` line there; no code changes.
 */
internal data class AppLanguageOption(val tag: String) {
    private val locale: Locale = Locale.forLanguageTag(tag)

    /** The language's name in itself, e.g. 日本語, हिन्दी, English. */
    val nativeName: String = locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }

    /** The language's name in the current UI language, e.g. "Japanese" while the app is in English. */
    fun nameIn(uiLocale: Locale): String = locale.getDisplayName(uiLocale).replaceFirstChar { it.titlecase(uiLocale) }

    fun matches(language: String?): Boolean = language != null && Locale.forLanguageTag(language).language == locale.language
}

internal object SupportedLanguages {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    fun load(context: Context): List<AppLanguageOption> {
        // locales_config lives in :app; look it up by name so this feature module stays independent.
        @Suppress("DiscouragedApi")
        val id = context.resources.getIdentifier("locales_config", "xml", context.packageName)
        if (id == 0) return listOf(AppLanguageOption("en"))
        val tags = mutableListOf<String>()
        context.resources.getXml(id).use { parser -> parser.collectLocales(tags) }
        return tags.distinct().map(::AppLanguageOption)
    }

    private fun XmlResourceParser.collectLocales(into: MutableList<String>) {
        while (next() != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && name == "locale") {
                getAttributeValue(ANDROID_NS, "name")?.takeIf(String::isNotBlank)?.let(into::add)
            }
        }
    }
}
