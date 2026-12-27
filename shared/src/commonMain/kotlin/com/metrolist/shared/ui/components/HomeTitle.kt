package com.metrolist.shared.ui.components

import com.metrolist.shared.ui.glyph.glyphEnter
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.app_name
import com.metrolist.shared.ui.glyph.GlyphMark
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeTitle(
    modifier: Modifier = Modifier,
    showName: Boolean = true,
) {
    val appName = stringResource(Res.string.app_name)
    Row(modifier = modifier.glyphEnter(), verticalAlignment = Alignment.CenterVertically) {
        GlyphMark(
            Modifier
                .padding(end = 10.dp)
                .size(28.dp)
                .then(if (showName) Modifier else Modifier.semantics { contentDescription = appName }),
        )
        if (showName) {
            Text(
                text = appName,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = LocalGlyphDisplayFont.current ?: FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}
