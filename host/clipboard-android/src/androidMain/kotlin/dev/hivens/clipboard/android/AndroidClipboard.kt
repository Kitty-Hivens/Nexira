package dev.hivens.clipboard.android

import android.content.ClipData
import android.content.ClipboardManager
import dev.hivens.android.context.AppContext
import dev.hivens.clipboard.api.Clipboard

/** The phone's clipboard. The system shows it to an application only while that has the focus, and to others it is empty. */
class AndroidClipboard : Clipboard {
    private val context = AppContext.application
    private val system = checkNotNull(context.getSystemService(ClipboardManager::class.java)) { "the phone has no clipboard" }

    override fun text(): String? = system.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.ifEmpty { null }

    override fun put(text: String) = system.setPrimaryClip(ClipData.newPlainText(null, text))

    override fun hasText(): Boolean = system.hasPrimaryClip() && system.primaryClipDescription?.hasMimeType("text/*") == true
}
