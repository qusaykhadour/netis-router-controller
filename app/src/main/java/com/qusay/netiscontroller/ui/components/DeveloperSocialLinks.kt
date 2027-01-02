package com.qusay.netiscontroller.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R

private const val PrivacyPolicyUrl = "https://qusaykhadour.github.io/netis-router-controller/privacy.html"

private enum class DeveloperProfile(val label: Int, val icon: Int, val url: String) {
    FACEBOOK(R.string.developer_facebook, R.drawable.ic_facebook, "https://www.facebook.com/QUSAY.KHADOUR"),
    GITHUB(R.string.developer_github, R.drawable.ic_github, "https://github.com/qusaykhadour"),
}

@Composable
internal fun DeveloperSocialButtons(enabled: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val name = stringResource(R.string.developer_name)
        val color = MaterialTheme.colorScheme.secondary
        DeveloperProfile.entries.forEach { profile ->
            val open = openBrowserLink(profile.url)
            Box(
                modifier = Modifier.size(48.dp).pulseGlassSurface(14.dp).clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = PulsePressIndication,
                    role = Role.Button,
                    onClick = open,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(profile.icon),
                    contentDescription = stringResource(R.string.developer_profile, name, stringResource(profile.label)),
                    modifier = Modifier.size(21.dp),
                    tint = if (enabled) color else color.copy(alpha = .38f),
                )
            }
        }
    }
}

// Keep all About links together so demo mode can omit the entire group.
@Composable
internal fun DeveloperSocialRows() {
    AboutLinkRow(stringResource(R.string.settings_privacy_policy), PrivacyPolicyUrl) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(20.dp), MaterialTheme.colorScheme.secondary)
    }
    val name = stringResource(R.string.developer_name)
    DeveloperProfile.entries.forEach { profile ->
        AboutLinkRow(name, profile.url, stringResource(profile.label)) {
            Icon(painterResource(profile.icon), null, Modifier.size(20.dp), MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun AboutLinkRow(title: String, url: String, detail: String? = null, leading: @Composable () -> Unit) {
    PulseSettingsRow(
        title = title,
        detail = detail,
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = PulsePressIndication,
            role = Role.Button,
            onClick = openBrowserLink(url),
        ),
        leading = leading,
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
    )
}

@Composable
private fun openBrowserLink(url: String): () -> Unit {
    val context = LocalContext.current
    val unavailable = stringResource(R.string.developer_browser_unavailable)
    return {
        // Match a generic HTTPS handler instead of a Facebook or GitHub app-link handler.
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            selector = Intent(Intent.ACTION_VIEW, Uri.parse("https:"))
                .addCategory(Intent.CATEGORY_BROWSABLE)
        }
        if (!tryOpenBrowser { context.startActivity(intent) }) {
            Toast.makeText(context, unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun tryOpenBrowser(launch: () -> Unit): Boolean = try {
    launch()
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
