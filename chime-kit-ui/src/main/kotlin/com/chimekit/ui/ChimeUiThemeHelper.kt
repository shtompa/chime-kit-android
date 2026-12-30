package com.chimekit.ui

import android.content.Context
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.LayoutInflater

/**
 * Ensures `:chime-kit-ui` layouts referencing `?attr/chimeCall*` never crash when embedded
 * inside a host Activity that does not inherit from `Theme.ChimeKit.Call`.
 */
internal object ChimeUiThemeHelper {

    fun ensureTheme(inflater: LayoutInflater, context: Context): LayoutInflater {
        val outValue = TypedValue()
        val hasThemeAttr = context.theme.resolveAttribute(R.attr.chimeCallBackground, outValue, true)
        return if (hasThemeAttr) {
            inflater
        } else {
            inflater.cloneInContext(ContextThemeWrapper(context, R.style.Theme_ChimeKit_Call))
        }
    }
}
