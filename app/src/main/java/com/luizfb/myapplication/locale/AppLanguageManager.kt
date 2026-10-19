package com.luizfb.myapplication.locale

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * Idiomas oferecidos pelo app. [tag] é uma tag BCP 47; `null` segue o idioma do sistema.
 *
 * Para adicionar um idioma: crie `res/values-<código>/strings.xml`, inclua o
 * código em `androidResources.localeFilters` no build.gradle.kts e acrescente
 * uma entrada aqui (com o nome nativo em `strings.xml`).
 */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    PORTUGUESE("pt-BR"),
    ENGLISH("en"),
    SPANISH("es"),
}

/**
 * Troca de idioma por app (Android 13+ nativo; versões anteriores via AppCompat,
 * que persiste a escolha com `autoStoreLocales` declarado no manifesto).
 */
object AppLanguageManager {

    fun current(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return AppLanguage.SYSTEM
        val language = locales[0]?.language ?: return AppLanguage.SYSTEM
        return AppLanguage.entries.firstOrNull { lang ->
            lang.tag != null && lang.tag.substringBefore('-') == language
        } ?: AppLanguage.SYSTEM
    }

    /** Aplica o idioma; o AppCompat recria as Activities automaticamente. */
    fun apply(language: AppLanguage) {
        val locales = language.tag?.let(LocaleListCompat::forLanguageTags)
            ?: LocaleListCompat.getEmptyLocaleList()
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
