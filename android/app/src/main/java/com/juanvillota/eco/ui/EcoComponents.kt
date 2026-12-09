package com.juanvillota.eco.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoStatus
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Colombian Spanish locale used for every number and date shown by Eco. */
internal val EcoLocale: Locale = Locale.forLanguageTag("es-CO")

/**
 * Formats a peso amount the way a Colombian person reads it: "$ 20.000".
 * A fresh formatter per call keeps this safe from any thread.
 */
fun formatPesos(value: Long): String {
    val symbols = DecimalFormatSymbols(EcoLocale)
    val format = DecimalFormat("#,##0", symbols)
    return "$ " + format.format(value)
}

/** Formats a whole number with thousands separators, e.g. "1.850". */
fun formatInteger(value: Long): String {
    val symbols = DecimalFormatSymbols(EcoLocale)
    return DecimalFormat("#,##0", symbols).format(value)
}

/** Formats with a fixed number of decimals and a comma decimal separator. */
fun formatDecimal(value: Float, digits: Int = 1): String {
    val pattern = if (digits <= 0) "0" else "0." + "0".repeat(digits)
    val symbols = DecimalFormatSymbols(EcoLocale)
    return DecimalFormat(pattern, symbols).format(value)
}

/** Confidence 0..1 to a whole percentage 0..100. */
fun formatPercent(value: Float): Int = (value * 100f).roundToInt().coerceIn(0, 100)

/** Milliseconds as a whole, non-negative integer. */
fun formatMs(value: Float): Int = value.roundToInt().coerceAtLeast(0)

/** Short date and time for history and reminders; empty when there is none. */
fun formatShortDate(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val format = SimpleDateFormat("d MMM, HH:mm", EcoLocale)
    return format.format(Date(epochMillis))
}

/** Human readable model size, e.g. "9,4 MB" or "640 KB". */
@Composable
fun modelSizeLabel(bytes: Long): String {
    if (bytes <= 0L) return androidx.compose.ui.res.stringResource(R.string.value_none)
    return if (bytes < 1_048_576L) {
        val kb = bytes / 1024f
        androidx.compose.ui.res.stringResource(
            R.string.model_size_kb,
            formatDecimal(kb, 0),
        )
    } else {
        val mb = bytes / 1_048_576f
        androidx.compose.ui.res.stringResource(
            R.string.model_size_mb,
            formatDecimal(mb, if (mb < 10f) 1 else 0),
        )
    }
}

/** Localized label for the current Eco status. */
@Composable
fun statusLabel(status: EcoStatus): String {
    val res = when (status) {
        EcoStatus.READY -> R.string.status_ready
        EcoStatus.LISTENING -> R.string.status_listening
        EcoStatus.THINKING -> R.string.status_thinking
        EcoStatus.SPEAKING -> R.string.status_speaking
        EcoStatus.COUNTING -> R.string.status_counting
        EcoStatus.ERROR -> R.string.status_error
    }
    return androidx.compose.ui.res.stringResource(res)
}

/** Section heading used by both screens. TalkBack announces it as a heading. */
@Composable
fun EcoSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/**
 * Large radio-style choice. Used for FPS, theme and text scale so each option
 * keeps a target of at least [minHeight] and announces its selected state.
 */
@Composable
fun EcoChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = EcoDimens.AdvancedTouchTarget,
    contentDescription: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .heightIn(min = minHeight)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(EcoDimens.CardCorner),
        color = if (selected) scheme.primary else scheme.surface,
        contentColor = if (selected) scheme.onPrimary else scheme.onSurface,
        border = BorderStroke(
            width = 2.dp,
            color = if (selected) scheme.primary else scheme.outline,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Full-width switch row with a title and an optional explanation. */
@Composable
fun EcoToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: () -> Unit,
    modifier: Modifier = Modifier,
    body: String? = null,
    minHeight: Dp = 72.dp,
    testTag: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { onCheckedChange() },
            ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(EcoDimens.CardCorner),
        color = scheme.surface,
        contentColor = scheme.onSurface,
        border = BorderStroke(2.dp, scheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                if (body != null) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                modifier = Modifier.size(56.dp),
            )
        }
    }
}

/** Label/value line used by metrics. */
@Composable
fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
        )
    }
}

/** "Listo" / "Falta" badge for a model file. */
@Composable
fun ReadyBadge(
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val color: Color = if (ready) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = androidx.compose.ui.res.stringResource(
            if (ready) R.string.model_ready else R.string.model_missing,
        ),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = color,
    )
}

/**
 * Permission explanation with its own opt-in button. Permissions are never
 * required to keep using the rest of the app.
 */
@Composable
fun PermissionExplanation(
    title: String,
    body: String,
    buttonLabel: String,
    onRequest: () -> Unit,
    modifier: Modifier = Modifier,
    minButtonHeight: Dp = 72.dp,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onRequest,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minButtonHeight),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        ) {
            Text(
                text = buttonLabel,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
