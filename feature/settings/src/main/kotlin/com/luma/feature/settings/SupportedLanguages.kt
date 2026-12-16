package com.luma.feature.settings

import android.content.Context
import android.content.res.XmlResourceParser
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/**
 * 应用内可选的界面语言项。语言列表直接从 `res/xml/locales_config.xml` 解析，
 * 因此新增语言（如 ja、hi 等）只需补全对应 `values-xx` 字符串并在 XML 中增加一行 `<locale>`，无需修改 Kotlin 代码。
 */
internal data class AppLanguageOption(val tag: String) {
    private val locale: Locale = Locale.forLanguageTag(tag)

    /** 该语言的本地化自称（例如：日本語、हिन्दी、English）。 */
    val nativeName: String = locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }

    /** 该语言在当前界面语言下的译名（例如中文界面下显示“日语”）。 */
    fun nameIn(uiLocale: Locale): String = locale.getDisplayName(uiLocale).replaceFirstChar { it.titlecase(uiLocale) }

    /** 判断给定语言标签是否与当前选项主语言代码匹配。 */
    fun matches(language: String?): Boolean = language != null && Locale.forLanguageTag(language).language == locale.language
}

/** 从 `:app` 模块的 `locales_config.xml` 读取应用支持的全部语言列表。 */
internal object SupportedLanguages {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    /** 加载所有已配置的语言选项；若未找到配置文件则回退为仅包含英文。 */
    fun load(context: Context): List<AppLanguageOption> {
        // locales_config 位于 :app 模块；按资源名动态查找以保持 feature 模块独立性
        @Suppress("DiscouragedApi")
        val id = context.resources.getIdentifier("locales_config", "xml", context.packageName)
        if (id == 0) return listOf(AppLanguageOption("en"))
        val tags = mutableListOf<String>()
        context.resources.getXml(id).use { parser -> parser.collectLocales(tags) }
        return tags.distinct().map(::AppLanguageOption)
    }

    /** 遍历 XML `<locale android:name="..."/>` 节点并收集语言标签。 */
    private fun XmlResourceParser.collectLocales(into: MutableList<String>) {
        while (next() != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && name == "locale") {
                getAttributeValue(ANDROID_NS, "name")?.takeIf(String::isNotBlank)?.let(into::add)
            }
        }
    }
}
