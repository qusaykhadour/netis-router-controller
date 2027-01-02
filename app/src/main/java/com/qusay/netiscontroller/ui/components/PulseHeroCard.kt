package com.qusay.netiscontroller.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.ui.screens.angled
import com.qusay.netiscontroller.ui.screens.pulseIn
import com.qusay.netiscontroller.ui.theme.LocalPulseColors

internal val PulseHeroGutter = 21.dp
private val heroShape = RoundedCornerShape(21.dp)

/** Shared frame from Home's live speed card. Screens only supply the content. */
@Composable
internal fun PulseHeroCard(content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val dark = LocalPulseColors.current.isDark
    CompositionLocalProvider(LocalContentColor provides c.onSurface) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 265.dp).pulseIn().clip(heroShape).drawWithCache {
                val fill = angled(155f, size.width, size.height,
                    0f to Color(0xb8193550), .67f to Color(0xa3102338), 1f to Color(0xbd112238))
                onDrawBehind { if (dark) drawRect(fill) else drawRect(c.surface) }
            }.border(1.dp, if (dark) Color(0x399ad6ff) else c.outlineVariant, heroShape)
                .padding(horizontal = 18.dp, vertical = 17.dp),
            content = content,
        )
    }
}
