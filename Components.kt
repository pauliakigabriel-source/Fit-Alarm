package com.fitalarm.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitalarm.app.domain.Days
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.ui.theme.Fit

@Composable
fun ScreenFrame(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .background(Fit.Bg)
            .windowInsetsPadding(WindowInsets.systemBars),
        content = content,
    )
}

@Composable
fun FitTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onBack)
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = Fit.Text,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
        )
        actions()
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Fit.Text,
    background: Color = Fit.SurfaceHigh,
) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = if (enabled) tint else Fit.Muted.copy(alpha = 0.4f))
    }
}

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 60.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Fit.Neon,
            contentColor = Fit.OnNeon,
            disabledContainerColor = Fit.SurfaceHigh,
            disabledContentColor = Fit.Muted,
        ),
    ) {
        if (icon != null) {
            Icon(icon, null)
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Fit.Line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Fit.Text, disabledContentColor = Fit.Muted),
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun FitCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (accent) Fit.NeonDeep else Fit.Surface)
            .border(1.dp, if (accent) Fit.NeonDim else Fit.Line, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Fit.Muted,
        modifier = modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Fit.Text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Fit.Muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Fit.OnNeon,
                checkedTrackColor = Fit.Neon,
                uncheckedThumbColor = Fit.Muted,
                uncheckedTrackColor = Fit.SurfaceHigh,
                uncheckedBorderColor = Fit.Line,
            ),
        )
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Fit.Neon else Fit.SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Fit.OnNeon else Fit.Text,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            Pill(label(option), option == selected, { onSelect(option) }, Modifier.weight(1f))
        }
    }
}

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange, step: Int = 1, suffix: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(
            Icons.Filled.Remove, "Diminuir",
            onClick = { onChange((value - step).coerceAtLeast(range.first)) },
            enabled = value - step >= range.first,
        )
        Text(
            "$value$suffix",
            style = MaterialTheme.typography.headlineSmall,
            color = Fit.Text,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 76.dp),
        )
        RoundIconButton(
            Icons.Filled.Add, "Aumentar",
            onClick = { onChange((value + step).coerceAtMost(range.last)) },
            enabled = value + step <= range.last,
        )
    }
}

@Composable
fun DayChips(mask: Int, onChange: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Days.initials.forEachIndexed { index, initial ->
                val on = mask and (1 shl index) != 0
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (on) Fit.Neon else Fit.SurfaceHigh)
                        .clickable { onChange(mask xor (1 shl index)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        initial,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (on) Fit.OnNeon else Fit.Muted,
                    )
                }
            }
        }
        Spacer(Modifier.size(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Uma vez", mask == 0, { onChange(0) }, Modifier.weight(1f))
            Pill("Úteis", mask == Days.WEEKDAYS, { onChange(Days.WEEKDAYS) }, Modifier.weight(1f))
            Pill("Todos", mask == Days.ALL, { onChange(Days.ALL) }, Modifier.weight(1f))
        }
    }
}

private class Pose(val head: Offset, val bones: List<Pair<Offset, Offset>>, val ground: Float?)

private fun o(x: Float, y: Float) = Offset(x, y)

private val POSES: Map<Exercise, Pose> = mapOf(
    Exercise.PUSH_UP to Pose(
        head = o(0.13f, 0.40f),
        bones = listOf(
            o(0.23f, 0.47f) to o(0.60f, 0.55f),
            o(0.60f, 0.55f) to o(0.92f, 0.66f),
            o(0.23f, 0.47f) to o(0.30f, 0.66f),
            o(0.30f, 0.66f) to o(0.23f, 0.82f),
        ),
        ground = 0.84f,
    ),
    Exercise.SQUAT to Pose(
        head = o(0.50f, 0.15f),
        bones = listOf(
            o(0.47f, 0.28f) to o(0.35f, 0.56f),
            o(0.35f, 0.56f) to o(0.62f, 0.60f),
            o(0.62f, 0.60f) to o(0.47f, 0.86f),
            o(0.47f, 0.28f) to o(0.76f, 0.32f),
        ),
        ground = 0.88f,
    ),
    Exercise.JUMPING_JACK to Pose(
        head = o(0.50f, 0.13f),
        bones = listOf(
            o(0.50f, 0.25f) to o(0.50f, 0.54f),
            o(0.50f, 0.25f) to o(0.27f, 0.06f),
            o(0.50f, 0.25f) to o(0.73f, 0.06f),
            o(0.50f, 0.54f) to o(0.31f, 0.92f),
            o(0.50f, 0.54f) to o(0.69f, 0.92f),
        ),
        ground = null,
    ),
    Exercise.SIT_UP to Pose(
        head = o(0.21f, 0.33f),
        bones = listOf(
            o(0.29f, 0.45f) to o(0.52f, 0.72f),
            o(0.52f, 0.72f) to o(0.70f, 0.46f),
            o(0.70f, 0.46f) to o(0.86f, 0.74f),
            o(0.29f, 0.45f) to o(0.48f, 0.40f),
        ),
        ground = 0.80f,
    ),
    Exercise.PLANK to Pose(
        head = o(0.12f, 0.43f),
        bones = listOf(
            o(0.22f, 0.50f) to o(0.58f, 0.56f),
            o(0.58f, 0.56f) to o(0.92f, 0.65f),
            o(0.22f, 0.50f) to o(0.22f, 0.76f),
            o(0.22f, 0.76f) to o(0.08f, 0.76f),
        ),
        ground = 0.80f,
    ),
)

/** Boneco de palitos no mesmo estilo do esqueleto desenhado sobre a câmera. */
@Composable
fun ExercisePictogram(exercise: Exercise, modifier: Modifier = Modifier, color: Color = Fit.Neon) {
    Canvas(modifier) {
        val pose = POSES.getValue(exercise)
        val sw = size.minDimension * 0.06f
        fun p(point: Offset) = Offset(point.x * size.width, point.y * size.height)
        pose.ground?.let { g ->
            drawLine(
                Fit.Line,
                Offset(size.width * 0.04f, g * size.height),
                Offset(size.width * 0.96f, g * size.height),
                strokeWidth = sw * 0.6f,
                cap = StrokeCap.Round,
            )
        }
        pose.bones.forEach { (a, b) -> drawLine(color, p(a), p(b), strokeWidth = sw, cap = StrokeCap.Round) }
        drawCircle(color, radius = size.minDimension * 0.075f, center = p(pose.head), style = Stroke(width = sw))
    }
}

@Composable
fun FitSwitch(checked: Boolean, onChecked: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChecked,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Fit.OnNeon,
            checkedTrackColor = Fit.Neon,
            uncheckedThumbColor = Fit.Muted,
            uncheckedTrackColor = Fit.SurfaceHigh,
            uncheckedBorderColor = Fit.Line,
        ),
    )
}
