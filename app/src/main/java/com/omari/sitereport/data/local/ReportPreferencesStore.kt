package com.omari.sitereport.data.local

import android.content.Context
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.pdf.ReportLocalizedStrings
import java.util.Locale

private const val REPORT_PREFS_NAME = "sitereport_app_preferences"
private const val KEY_REPORT_LANGUAGE = "report_language"

/**
 * Persists the user's single Report Language preference (French or English) locally on-device.
 */
class ReportPreferencesStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        REPORT_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadReportLanguage(): ReportLanguage {
        val stored = prefs.getString(KEY_REPORT_LANGUAGE, null)
        if (!stored.isNullOrBlank()) {
            val matched = ReportLanguage.entries.firstOrNull {
                it.name.equals(stored, ignoreCase = true)
            }
            if (matched != null) {
                return ReportLocalizedStrings.normalizeForReport(matched)
            }
        }
        return when {
            Locale.getDefault().language.equals("fr", ignoreCase = true) -> ReportLanguage.FRENCH
            Locale.getDefault().language.equals("ar", ignoreCase = true) -> ReportLanguage.ARABIC
            else -> ReportLanguage.ENGLISH
        }
    }

    fun saveReportLanguage(language: ReportLanguage): ReportLanguage {
        val normalized = ReportLocalizedStrings.normalizeForReport(language)
        prefs.edit().putString(KEY_REPORT_LANGUAGE, normalized.name).apply()
        return normalized
    }
}
