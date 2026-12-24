package dev.hivens.playback.media3

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri

/** Takes the application's context as the process starts, before anything asks for the engine. A provider in name only. */
class EngineContext : ContentProvider() {
    override fun onCreate(): Boolean {
        application = context?.applicationContext
        return true
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0

    internal companion object {
        @Volatile
        var application: Context? = null
    }
}
