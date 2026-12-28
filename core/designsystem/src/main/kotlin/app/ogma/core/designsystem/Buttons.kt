package app.ogma.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** An icon and a word on one line, without a box around them. */
@Composable
fun QuietButton(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    TextButton(onClick, modifier, contentPadding = PaddingValues(horizontal = 8.dp)) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), color)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** An icon with its word below. For the main things to do with what is on screen. */
@Composable
fun StackedButton(text: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .widthIn(min = 72.dp)
            .heightIn(min = 60.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(24.dp), color)
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Only for icons everybody knows, like going back. */
@Composable
fun PlainIconButton(label: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick, modifier) { Icon(icon, label, Modifier.size(24.dp), color) }
}
