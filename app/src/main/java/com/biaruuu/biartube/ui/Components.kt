package com.biaruuu.biartube.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Zinc50 = Color(0xFFFAFAFA)
private val Zinc100 = Color(0xFFF4F4F5)
private val Zinc200 = Color(0xFFE4E4E7)
private val Zinc400 = Color(0xFFA1A1AA)
private val Zinc500 = Color(0xFF71717A)
private val Zinc800 = Color(0xFF27272A)
private val Zinc900 = Color(0xFF18181B)
private val Zinc950 = Color(0xFF09090B)

private val Light = lightColorScheme(
    primary = Zinc900, onPrimary = Zinc50,
    secondaryContainer = Zinc100, onSecondaryContainer = Zinc900,
    background = Color.White, onBackground = Zinc950,
    surface = Color.White, onSurface = Zinc950,
    surfaceVariant = Zinc100, onSurfaceVariant = Zinc500,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    outline = Zinc200, outlineVariant = Zinc200,
    error = Color(0xFFDC2626), onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Zinc50, onPrimary = Zinc900,
    secondaryContainer = Zinc800, onSecondaryContainer = Zinc50,
    background = Zinc950, onBackground = Zinc50,
    surface = Zinc950, onSurface = Zinc50,
    surfaceVariant = Zinc800, onSurfaceVariant = Zinc400,
    surfaceContainer = Zinc950, surfaceContainerHigh = Zinc900,
    outline = Zinc800, outlineVariant = Zinc800,
    error = Color(0xFFEF4444), onError = Color.White,
)

@Composable
fun isDark(theme: String) = when (theme) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun BiartubeTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}

private val Corner = RoundedCornerShape(8.dp)

@Composable
fun Panel(modifier: Modifier = Modifier, danger: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val border = if (danger) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
    else MaterialTheme.colorScheme.outline
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, border),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun Title(text: String) = Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)

@Composable
fun SectionLabel(text: String) = Text(
    text, Modifier.padding(top = 8.dp), fontWeight = FontWeight.Medium, fontSize = 13.sp,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, destructive: Boolean = false, onClick: () -> Unit) {
    val colors = if (destructive) ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError,
    ) else ButtonDefaults.buttonColors()
    Button(onClick, modifier.defaultMinSize(minHeight = 40.dp), enabled, shape = Corner, colors = colors) {
        Text(text)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick, modifier.defaultMinSize(minHeight = 36.dp), enabled, shape = Corner,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    ) { Text(text, fontSize = 13.sp) }
}

@Composable
fun Toggle(checked: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Switch(
        checked, onChange, modifier, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary,
            uncheckedThumbColor = c.onSurfaceVariant, uncheckedTrackColor = c.surfaceVariant,
            uncheckedBorderColor = c.outline,
        ),
    )
}
