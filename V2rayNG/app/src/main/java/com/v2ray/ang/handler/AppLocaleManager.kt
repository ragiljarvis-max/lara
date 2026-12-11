package net.ragiljarvis.lara.handler

import android.content.Context

/**
 * English-only build: no translations are shipped, so locale handling is a no-op.
 * Kept as a thin indirection so callers that resolve localized resources keep compiling.
 */
object AppLocaleManager {

    fun initialize(context: Context) {
        // no-op: single language (English)
    }

    fun onActivityCreated(context: Context) {
        // no-op: single language (English)
    }

    fun setApplicationLanguage(languageCode: String) {
        // no-op: single language (English)
    }

    /**
     * Returns the base context unchanged; there are no alternate locales to apply.
     */
    fun localizedContext(context: Context): Context = context
}
