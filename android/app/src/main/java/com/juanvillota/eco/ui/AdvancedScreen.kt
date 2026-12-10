package com.juanvillota.eco.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.ChatUi
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.MetricsUi
import com.juanvillota.eco.contract.ModelFileUi
import com.juanvillota.eco.contract.ModelsUi
import com.juanvillota.eco.contract.ReminderUi
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.core.AgentToolCatalog
import com.juanvillota.eco.core.ToolTrace
import com.juanvillota.eco.core.ToolSpec
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Hidden "Avanzado" screen for the team: settings, metrics, model management,
 * reminders, history, diagnostics and build information. Everything is
 * scrollable and every control keeps a target of at least 56 dp.
 */
@Composable
fun AdvancedScreen(
    state: UiState,
    actions: EcoActions,
    modifier: Modifier = Modifier,
) {
    val backDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
    if (backDispatcherOwner != null) {
        BackHandler(onBack = actions::onCloseAdvanced)
    }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("advanced_screen")
            .imePadding(),
        contentPadding = PaddingValues(
            start = EcoDimens.ScreenPadding,
            end = EcoDimens.ScreenPadding,
            top = 12.dp,
            bottom = 40.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { AdvancedHeader(actions = actions) }
        item { SettingsSection(state = state, actions = actions) }
        item { MetricsSection(metrics = state.metrics, lastAction = state.lastAction) }
        item { ModelsSection(state = state) }
        item { ToolsSection(state = state) }
        item { RemindersSection(reminders = state.reminders, actions = actions) }
        item { HistorySection(chats = state.chats) }
        item { DiagnosticsSection(selfTest = state.selfTest, actions = actions) }
        item { AboutSection(appVersion = state.appVersion) }
    }
}

@Composable
private fun AdvancedHeader(actions: EcoActions) {
    val backDescription = stringResource(R.string.advanced_back_description)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = actions::onCloseAdvanced,
            modifier = Modifier
                .heightIn(min = EcoDimens.AdvancedTouchTarget)
                .semantics {
                    contentDescription = backDescription
                },
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        ) {
            Text(
                text = stringResource(R.string.advanced_back),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Text(
            text = stringResource(R.string.advanced_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun SettingsSection(
    state: UiState,
    actions: EcoActions,
) {
    val thresholdTitle = stringResource(R.string.advanced_threshold_title)
    val settings = state.settings
    val isLight = settings.theme.equals("light", ignoreCase = true)

    AdvancedSection(title = stringResource(R.string.advanced_settings_title)) {
        Text(text = thresholdTitle, style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.advanced_threshold_body),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.advanced_threshold_value,
                    formatDecimal(settings.confidenceThreshold, 3),
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = settings.confidenceThreshold,
            onValueChange = actions::onSetThreshold,
            valueRange = 0.50f..0.995f,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.AdvancedTouchTarget)
                .semantics { contentDescription = thresholdTitle },
        )

        Text(
            text = stringResource(R.string.advanced_fps_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(2, 4, 6, 8).forEach { fps ->
                EcoChoice(
                    label = fps.toString(),
                    selected = settings.cameraFps == fps,
                    onClick = { actions.onSetCameraFps(fps) },
                    modifier = Modifier.weight(1f),
                    contentDescription = stringResource(R.string.advanced_fps_option, fps),
                )
            }
        }

        EcoToggleRow(
            title = stringResource(R.string.advanced_announce_title),
            checked = settings.announceDetections,
            onCheckedChange = { actions.onAnnounceToggle(!settings.announceDetections) },
            body = stringResource(R.string.advanced_announce_body),
            minHeight = EcoDimens.AdvancedTouchTarget,
        )
        EcoToggleRow(
            title = stringResource(R.string.advanced_interface_voice_title),
            checked = settings.interfaceVoice,
            onCheckedChange = { actions.onInterfaceVoiceToggle(!settings.interfaceVoice) },
            body = stringResource(R.string.advanced_interface_voice_body),
            minHeight = EcoDimens.AdvancedTouchTarget,
        )
        EcoToggleRow(
            title = stringResource(R.string.advanced_low_power_title),
            checked = settings.lowPower,
            onCheckedChange = { actions.onLowPowerToggle(!settings.lowPower) },
            body = stringResource(R.string.advanced_low_power_body),
            minHeight = EcoDimens.AdvancedTouchTarget,
        )

        Text(
            text = stringResource(R.string.advanced_asr_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EcoChoice(
                label = stringResource(R.string.advanced_asr_moonshine),
                selected = settings.asrModel == "moonshine",
                onClick = { actions.onAsrModelChange("moonshine") },
                modifier = Modifier.weight(1f),
                contentDescription = stringResource(R.string.advanced_asr_moonshine_body),
            )
            EcoChoice(
                label = stringResource(R.string.advanced_asr_vosk),
                selected = settings.asrModel == "vosk",
                onClick = { actions.onAsrModelChange("vosk") },
                modifier = Modifier.weight(1f),
                contentDescription = stringResource(R.string.advanced_asr_vosk_body),
            )
        }
        Text(
            text = if (settings.asrModel == "vosk") {
                stringResource(R.string.advanced_asr_vosk_body)
            } else {
                stringResource(R.string.advanced_asr_moonshine_body)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        EcoToggleRow(
            title = stringResource(R.string.advanced_llm_title),
            checked = settings.llmEnabled,
            onCheckedChange = { actions.onLlmToggle(!settings.llmEnabled) },
            body = stringResource(R.string.advanced_llm_body),
            minHeight = EcoDimens.AdvancedTouchTarget,
        )
        if (settings.llmEnabled) {
            OutlinedTextField(
                value = settings.llmBaseUrl,
                onValueChange = actions::onLlmBaseUrlChange,
                label = { Text(stringResource(R.string.advanced_llm_url)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = settings.llmModel,
                onValueChange = actions::onLlmModelChange,
                label = { Text(stringResource(R.string.advanced_llm_model)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Text(
            text = stringResource(R.string.advanced_theme_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EcoChoice(
                label = stringResource(R.string.advanced_theme_dark),
                selected = !isLight,
                onClick = { actions.onThemeChange("dark") },
                modifier = Modifier.weight(1f),
            )
            EcoChoice(
                label = stringResource(R.string.advanced_theme_light),
                selected = isLight,
                onClick = { actions.onThemeChange("light") },
                modifier = Modifier.weight(1f),
            )
        }

        Text(
            text = stringResource(R.string.advanced_text_scale_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val options = listOf(
                1.0f to R.string.advanced_text_scale_normal,
                1.15f to R.string.advanced_text_scale_large,
                1.3f to R.string.advanced_text_scale_xlarge,
            )
            options.forEach { (value, labelRes) ->
                val label = stringResource(labelRes)
                EcoChoice(
                    label = label,
                    selected = abs(settings.textScale - value) < 0.01f,
                    onClick = { actions.onTextScale(value) },
                    modifier = Modifier.weight(1f),
                    contentDescription = stringResource(
                        R.string.advanced_text_scale_option,
                        label,
                    ),
                )
            }
        }
    }
}

@Composable
private fun MetricsSection(
    metrics: MetricsUi,
    lastAction: String,
) {
    AdvancedSection(title = stringResource(R.string.advanced_metrics_title)) {
        val noData = stringResource(R.string.metric_unknown)
        InfoRow(
            label = stringResource(R.string.metric_vision),
            value = if (metrics.visionMs <= 0f && metrics.visionMedianMs <= 0f) {
                noData
            } else {
                stringResource(
                    R.string.metric_vision_value,
                    formatMs(metrics.visionMs),
                    formatMs(metrics.visionMedianMs),
                )
            },
        )
        InfoRow(
            label = stringResource(R.string.metric_asr),
            value = readinessLabel(metrics.asrReady),
        )
        InfoRow(
            label = stringResource(R.string.metric_tts),
            value = readinessLabel(metrics.ttsReady),
        )
        InfoRow(
            label = stringResource(R.string.metric_ram),
            value = if (metrics.ramTotalMb <= 0L) {
                noData
            } else {
                stringResource(
                    R.string.metric_ram_value,
                    formatInteger(metrics.ramUsedMb),
                    formatInteger(metrics.ramTotalMb),
                )
            },
        )
        InfoRow(
            label = stringResource(R.string.metric_battery),
            value = when {
                metrics.batteryPercent < 0 -> noData
                metrics.batteryTempC > 0f -> stringResource(
                    R.string.metric_battery_value,
                    metrics.batteryPercent,
                    formatDecimal(metrics.batteryTempC, 1),
                )
                else -> stringResource(
                    R.string.metric_battery_percent,
                    metrics.batteryPercent,
                )
            },
        )
        if (lastAction.isNotBlank()) {
            InfoRow(
                label = stringResource(R.string.metric_last_action),
                value = lastAction,
            )
        }

        Text(
            text = stringResource(R.string.metrics_recent_events_title),
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        if (metrics.recentEvents.isEmpty()) {
            Text(
                text = stringResource(R.string.metrics_no_events),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            metrics.recentEvents.forEach { event ->
                Text(
                    text = event,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun readinessLabel(ready: Boolean): String {
    return stringResource(if (ready) R.string.metric_ready else R.string.metric_not_ready)
}

@Composable
private fun ModelsSection(
    state: UiState,
) {
    val models: ModelsUi = state.models
    AdvancedSection(title = stringResource(R.string.advanced_models_title)) {
        ModelFileRow(
            title = stringResource(R.string.model_detector),
            model = models.detector,
        )
        ModelFileRow(
            title = stringResource(R.string.model_classifier),
            model = models.classifier,
        )
        ModelFileRow(
            title = stringResource(R.string.model_asr),
            model = models.asr,
        )
    }
}

@Composable
private fun ModelFileRow(
    title: String,
    model: ModelFileUi,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            ReadyBadge(ready = model.ready)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = model.name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = modelSizeLabel(model.sizeBytes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (model.path.isNotBlank()) {
            Text(
                text = stringResource(R.string.model_path) + ": " + model.path,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ToolsSection(state: UiState) {
    AdvancedSection(title = stringResource(R.string.advanced_tools_title)) {
        Text(
            text = stringResource(R.string.advanced_tools_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AgentToolCatalog.skills.forEach { skill ->
            Text(
                text = skill.name,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = skill.whenToUse,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            skill.tools.forEach { tool ->
                ToolRow(tool = tool, traces = state.toolTraces)
            }
        }
    }
}

@Composable
private fun ToolRow(tool: ToolSpec, traces: List<ToolTrace>) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tool_" + tool.name),
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceVariant,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_wrench),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.height(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = tool.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(
                        if (expanded) {
                            R.string.advanced_tools_collapse
                        } else {
                            R.string.advanced_tools_expand
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(
                        start = 12.dp,
                        end = 12.dp,
                        bottom = 12.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Lo más importante: " + AgentToolCatalog.hint(tool.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.primary,
                    )
                    Text(
                        text = tool.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (tool.parameters.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.advanced_tools_parameters),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurface,
                        )
                        tool.parameters.forEach { parameter ->
                            Text(
                                text = buildString {
                                    append(parameter.name)
                                    append(": ")
                                    append(parameter.type)
                                    if (parameter.required) append(" · requerido")
                                    if (parameter.description.isNotBlank()) {
                                        append(" — ")
                                        append(parameter.description)
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    ToolCodeBlock(
                        label = stringResource(R.string.advanced_tools_query),
                        code = tool.query,
                    )
                    ToolCodeBlock(
                        label = stringResource(R.string.advanced_tools_implementation),
                        code = tool.implementation,
                    )
                    val trace = traces.firstOrNull { it.tool == tool.name }
                    Text(
                        text = "Última llamada",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurface,
                    )
                    if (trace == null) {
                        Text(
                            text = "Aún no se ha llamado esta tool.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Argumentos detectados",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurface,
                        )
                        if (trace.arguments.isEmpty()) {
                            Text(
                                text = "Sin argumentos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        } else {
                            trace.arguments.forEach { (key, value) ->
                                Text(
                                    text = "$key = $value",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = scheme.primary,
                                )
                            }
                        }
                        Text(
                            text = "Función ejecutada: " + trace.route,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        ToolCodeBlock(label = "Entrada", code = trace.input)
                        ToolCodeBlock(label = "Salida", code = trace.output)
                        Text(
                            text = buildString {
                                append("ruta: ")
                                append(trace.route)
                                if (trace.confidence != null) {
                                    append(" · confianza: ")
                                    append("%.0f".format(trace.confidence * 100))
                                    append(" %")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolCodeBlock(label: String, code: String) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurface,
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = scheme.surface,
            border = BorderStroke(1.dp, scheme.outlineVariant),
        ) {
            SelectionContainer {
                Text(
                    text = code,
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RemindersSection(
    reminders: List<ReminderUi>,
    actions: EcoActions,
) {
    AdvancedSection(title = stringResource(R.string.advanced_reminders_title)) {
        if (reminders.isEmpty()) {
            Text(
                text = stringResource(R.string.reminders_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            reminders.forEach { reminder ->
                ReminderRow(reminder = reminder, actions = actions)
            }
            OutlinedButton(
                onClick = actions::onClearReminders,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = EcoDimens.AdvancedTouchTarget),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.error),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(
                    text = stringResource(R.string.reminders_clear_all),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ReminderRow(
    reminder: ReminderUi,
    actions: EcoActions,
) {
    val due = formatShortDate(reminder.dueAt)
    val cancelDescription = stringResource(
        R.string.reminder_cancel_description,
        reminder.text,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = reminder.text, style = MaterialTheme.typography.bodyLarge)
        if (due.isNotBlank()) {
            Text(
                text = stringResource(R.string.reminder_due, due),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = { actions.onCancelReminder(reminder.id) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.AdvancedTouchTarget)
                .semantics {
                    contentDescription = cancelDescription
                },
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        ) {
            Text(
                text = stringResource(R.string.reminder_cancel),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun HistorySection(chats: List<ChatUi>) {
    AdvancedSection(title = stringResource(R.string.advanced_history_title)) {
        val recent = chats.sortedByDescending { chat -> chat.updatedAt }.take(10)
        if (recent.isEmpty()) {
            Text(
                text = stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            recent.forEach { chat ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(text = chat.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = chat.preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val date = formatShortDate(chat.updatedAt)
                    if (date.isNotBlank()) {
                        Text(
                            text = date,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(
    selfTest: String,
    actions: EcoActions,
) {
    val exportDescription = stringResource(R.string.diagnostics_export_description)
    AdvancedSection(title = stringResource(R.string.advanced_diagnostics_title)) {
        Button(
            onClick = actions::onSelfTest,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.AdvancedTouchTarget),
        ) {
            Text(
                text = stringResource(R.string.diagnostics_self_test),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        OutlinedButton(
            onClick = actions::onExportDiagnostics,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.AdvancedTouchTarget)
                .semantics {
                    contentDescription = exportDescription
                },
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        ) {
            Text(
                text = stringResource(R.string.diagnostics_export),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (selfTest.isBlank()) {
            Text(
                text = stringResource(R.string.diagnostics_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(EcoDimens.CardCorner),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                SelectionContainer {
                    Text(
                        text = selfTest,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutSection(appVersion: String) {
    AdvancedSection(title = stringResource(R.string.advanced_about_title)) {
        Text(
            text = stringResource(
                R.string.about_version,
                appVersion.ifBlank { stringResource(R.string.value_none) },
            ),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = stringResource(R.string.about_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_architecture),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_models),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AdvancedSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            modifier = Modifier.padding(top = 16.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Text(
            text = title,
            modifier = Modifier
                .padding(top = 16.dp, bottom = 8.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Preview(name = "Avanzado", showBackground = true, heightDp = 1600)
@Composable
private fun AdvancedPreview() {
    EcoTheme(darkTheme = true, textScale = 1.15f) {
        AdvancedScreen(state = PreviewAdvancedState, actions = PreviewEcoActions)
    }
}
