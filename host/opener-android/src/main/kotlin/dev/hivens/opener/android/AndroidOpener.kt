package dev.hivens.opener.android

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import dev.hivens.android.context.AppContext
import dev.hivens.opener.api.Opener
import org.slf4j.LoggerFactory

/** Hands an address to whichever application the phone opens it with. Files are not offered: they are private to this one. */
class AndroidOpener : Opener {

    override val opensFiles: Boolean = false

    override fun open(url: String) {
        try {
            AppContext.application.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            LoggerFactory.getLogger(AndroidOpener::class.java).info("The phone has nothing that opens an address: {}", e.toString())
        }
    }
}
