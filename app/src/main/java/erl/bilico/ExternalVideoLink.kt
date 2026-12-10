package erl.bilico

import android.content.Intent
import erl.bilico.ui.ExternalLink
import erl.bilico.ui.parseExternalLink

internal fun externalLinkFromIntent(intent: Intent?): ExternalLink? {
    if (intent?.action != Intent.ACTION_VIEW) return null
    if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
    val uri = intent.dataString ?: return null
    return parseExternalLink(uri)
}
