package dev.hivens.android.context

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri

/**
 * Takes the application's context as its process starts, before the application's own code runs. A content provider in name
 * only, since that is what the system makes first: it answers nothing.
 */
class AppContext : ContentProvider() {
    override fun onCreate(): Boolean {
        held = context?.applicationContext as Application?
        return true
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0

    companion object {
        @Volatile
        private var held: Application? = null

        /** The application's context. Throws in a process the system made no provider in. */
        val application: Context get() = checkNotNull(held) { "the application's context is asked before its process has started" }
    }
}
