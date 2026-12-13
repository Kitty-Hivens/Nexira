package dev.hivens.settings.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import dev.hivens.core.diag.ActionRing
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.puppet.PuppetClick
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import dev.hivens.ui.theme.NxInk

/**
 * Network controls -- the SSL-bypass entries, as a live list with revoke. One
 * section for "things that affect how Nexira talks to the network" so users have
 * one place to look when networking misbehaves.
 */
@Composable
internal fun NetworkSection() {
    val s = strings(SettingsPageModule.ID)
    val bypassStore = settingsParts()?.bypasses ?: return

    // The store publishes its grants, so the list follows a revoke made from
    // anywhere -- this section used to re-read a snapshot once a second, which
    // is a poll for state that changes on the scale of days.
    val bypasses by bypassStore.bypasses.collectAsState()
    val dateFormatter = DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withZone(java.time.ZoneId.systemDefault())

    NxSection(s.text("settingsSectionNetwork")) {
        NxText(s.text("sslBypassListTitle"), color = NxInk.main, fontWeight = FontWeight.Bold)
        if (bypasses.isEmpty()) {
            NxText(s.text("sslBypassNoEntries"), style = NxType.bodySmall, color = NxInk.quiet)
        } else {
            bypasses.forEach { entry ->
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        NxText(entry.host, color = NxInk.main, fontWeight = FontWeight.SemiBold)
                        // Parsing a stored string during composition: a damaged
                        // timestamp threw out of the render pass and took the
                        // settings screen with it, over one unreadable field of
                        // one row. The raw value is shown instead -- it is what
                        // the file says, and it can be read by whoever has to fix
                        // it.
                        val expires = runCatching { dateFormatter.format(java.time.Instant.parse(entry.expiresAt)) }
                            .getOrDefault(entry.expiresAt)
                        NxText(
                            text  = s.text("sslBypassExpiresAt", expires),
                            style = NxType.bodySmall,
                            color = NxInk.quiet,
                        )
                    }
                    NxButton(
                        label   = s.text("sslBypassRevoke"),
                        onClick = {
                            ActionRing.record("SSL bypass revoked by user from Settings: ${entry.host}")
                            bypassStore.revoke(entry.host)
                        },
                        style   = NxButtonStyle.Secondary,
                        compact = true,
                    )
                    PuppetClick("settings.sslBypass.revoke.${entry.host}") {
                        ActionRing.record("SSL bypass revoked by puppet driver: ${entry.host}")
                        bypassStore.revoke(entry.host)
                    }
                }
            }
        }
    }
}
