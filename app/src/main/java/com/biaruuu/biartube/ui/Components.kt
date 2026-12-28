package com.biaruuu.biartube.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

// shadcn/ui "zinc" palette. Flat colours only.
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
    outline = Zinc200, outlineVariant = Zinc200,
    error = Color(0xFFDC2626), onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Zinc50, onPrimary = Zinc900,
    secondaryContainer = Zinc800, onSecondaryContainer = Zinc50,
    background = Zinc950, onBackground = Zinc50,
    surface = Zinc950, onSurface = Zinc50,
    surfaceVariant = Zinc800, onSurfaceVariant = Zinc400,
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

private val Radius = RoundedCornerShape(8.dp)
private val CardRadius = RoundedCornerShape(12.dp)

@Composable
fun Card(modifier: Modifier = Modifier, danger: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardRadius,
        border = BorderStroke(1.dp, if (danger) c.error.copy(alpha = 0.6f) else c.outline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun Title(text: String) = Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = (-0.2).sp)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp)

@Composable
fun CardHeader(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Title(title)
        Muted(description)
    }
}

@Composable
fun PageHeader(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.6).sp)
        Muted(description)
    }
}

@Composable
fun SectionLabel(text: String) = Text(
    text, Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
)

enum class Variant { Default, Secondary, Outline, Destructive }

@Composable
fun Button(
    text: String,
    modifier: Modifier = Modifier,
    variant: Variant = Variant.Default,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val (fill, ink) = when (variant) {
        Variant.Default -> c.primary to c.onPrimary
        Variant.Secondary -> c.secondaryContainer to c.onSecondaryContainer
        Variant.Outline -> c.background to c.onBackground
        Variant.Destructive -> c.error to c.onError
    }
    Surface(
        onClick = onClick,
        modifier = modifier.alpha(if (enabled) 1f else 0.5f),
        enabled = enabled,
        shape = Radius,
        color = fill,
        contentColor = ink,
        border = if (variant == Variant.Outline) BorderStroke(1.dp, c.outline) else null,
    ) {
        Box(Modifier.defaultMinSize(minHeight = 40.dp).padding(horizontal = 14.dp), Alignment.Center) {
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
fun Badge(text: String, destructive: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val ink = if (destructive) c.error else c.onSurface
    Text(
        text,
        Modifier.border(1.dp, if (destructive) c.error.copy(alpha = 0.5f) else c.outline, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
    )
}

@Composable
fun Alert(title: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    Card(danger = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Warning, null, Modifier.size(20.dp), MaterialTheme.colorScheme.error)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Title(title)
                Muted(description)
            }
        }
        content()
    }
}

/** Segmented control. Each option is (key, label). */
@Composable
fun Tabs(
    options: List<Pair<String, String>>,
    selected: String,
    tag: (String) -> Modifier = { Modifier },
    enabled: Boolean = true,
    onSelect: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(Radius).background(c.surfaceVariant).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                tag(key).weight(1f).clip(RoundedCornerShape(6.dp))
                    .background(if (on) c.background else Color.Transparent)
                    .clickable(enabled = enabled, role = Role.Tab) { if (!on) onSelect(key) }
                    .defaultMinSize(minHeight = 36.dp),
                Alignment.Center,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) c.onBackground else c.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun Toggle(checked: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, label = "thumb")
    Box(
        modifier.alpha(if (enabled) 1f else 0.5f)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
    ) {
        Box(
            Modifier.size(44.dp, 24.dp).clip(CircleShape).background(if (checked) c.primary else c.outline),
            Alignment.CenterStart,
        ) {
            Box(Modifier.offset(x = x).size(20.dp).clip(CircleShape).background(c.background))
        }
    }
}

@Composable
fun CheckBox(checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onChange).size(36.dp), Alignment.CenterStart) {
        val shape = RoundedCornerShape(4.dp)
        Box(
            Modifier.size(20.dp).clip(shape).background(if (checked) c.primary else c.background)
                .border(1.dp, if (checked) c.primary else c.onSurfaceVariant, shape),
            Alignment.Center,
        ) {
            if (checked) Icon(Icons.Filled.Check, null, Modifier.size(14.dp), c.onPrimary)
        }
    }
}

@Composable
fun Input(value: String, placeholder: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(), singleLine = true,
        textStyle = TextStyle(color = c.onBackground, fontSize = 14.sp),
        cursorBrush = SolidColor(c.onBackground),
        decorationBox = { field ->
            Row(
                Modifier.border(1.dp, c.outline, Radius).defaultMinSize(minHeight = 40.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(16.dp), c.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Muted(placeholder)
                    field()
                }
            }
        },
    )
}

@Composable
fun Progress(fraction: Float, alert: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.surfaceVariant)) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight()
                .background(if (alert) c.error else c.primary),
        )
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(onDismiss) {
        Card {
            CardHeader(title, text)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                Button("Cancel", variant = Variant.Outline, onClick = onDismiss)
                Button("Continue", onClick = onConfirm)
            }
        }
    }
}
