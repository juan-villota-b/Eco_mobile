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
import com.juanvillota.eco.contract.LlmStatus
import com.juanvillota.eco.contract.MetricsUi
import com.juanvillota.eco.contract.ModelFileUi
import com.juanvillota.eco.contract.ModelsUi
import com.juanvillota.eco.contract.ReminderUi
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.core.AgentToolCatalog
import com.juanvillota.eco.core.ToolSpec
import com.juanvillota.eco.llm.LlmModels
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
        item { ModelsSection(state = state, actions = actions) }
        item { ToolsSection() }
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
            label = stringResource(R.string.metric_llm),
            value = metricsLlmLabel(metrics.llmStatus, noData),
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
    actions: EcoActions,
) {
    val models: ModelsUi = state.models
    val llm = state.models.llm
    val llmState = llm.state
    val download = llm.download
    val downloaded = llmState.isDownloaded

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
            title = stringResource(R.string.model_vosk),
            model = models.vosk,
        )

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        Text(
            text = stringResource(R.string.model_llm),
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LlmModels.all.forEach { option ->
                EcoChoice(
                    label = option.label,
                    selected = llm.selectedId == option.id,
                    onClick = { actions.onSelectLlmModel(option.id) },
                    modifier = Modifier.weight(1f),
                    minHeight = 48.dp,
                    contentDescription = option.label,
                )
            }
        }
        Text(
            text = stringResource(R.string.llm_mode_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = llmState.modelName,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = modelSizeLabel(llmState.sizeBytes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = llmStatusLabel(llmState.status),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (llmState.tokensPerSecond > 0f) {
                Text(
                    text = stringResource(
                        R.string.model_tokens_per_second,
                        formatDecimal(llmState.tokensPerSecond, 1),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        if (llmState.modelPath.isNotBlank()) {
            Text(
                text = stringResource(R.string.model_path) + ": " + llmState.modelPath,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (download.active) {
            LinearProgressIndicator(
                progress = { download.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
            )
            Text(
                text = stringResource(
                    R.string.llm_progress,
                    formatPercent(download.progress),
                ),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        if (download.message.isNotBlank()) {
            Text(
                text = download.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (download.error) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = actions::onDownloadLlm,
                enabled = !downloaded && !download.active,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = EcoDimens.AdvancedTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.llm_download),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            OutlinedButton(
                onClick = actions::onCancelDownload,
                enabled = download.active,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = EcoDimens.AdvancedTouchTarget),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
            ) {
                Text(
                    text = stringResource(R.string.llm_cancel_download),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = actions::onLoadLlm,
                enabled = downloaded && !llmState.isReady,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = EcoDimens.AdvancedTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.llm_load),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            OutlinedButton(
                onClick = actions::onUnloadLlm,
                enabled = llmState.isReady,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = EcoDimens.AdvancedTouchTarget),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
            ) {
                Text(
                    text = stringResource(R.string.llm_unload),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        OutlinedButton(
            onClick = actions::onDeleteLlm,
            enabled = downloaded && !download.active,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.AdvancedTouchTarget),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.error),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
            ),
        ) {
            Text(
                text = stringResource(R.string.llm_delete),
                style = MaterialTheme.typography.labelLarge,
            )
        }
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
private fun llmStatusLabel(status: LlmStatus): String {
    val res = when (status) {
        LlmStatus.NOT_INSTALLED -> R.string.llm_status_not_installed
        LlmStatus.LOADING -> R.string.llm_status_loading
        LlmStatus.READY -> R.string.llm_status_ready
        LlmStatus.GENERATING -> R.string.llm_status_generating
        LlmStatus.UNAVAILABLE -> R.string.llm_status_unavailable
        LlmStatus.ERROR -> R.string.llm_status_error
    }
    return stringResource(res)
}

@Composable
private fun ToolsSection() {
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
                ToolRow(tool = tool)
            }
        }
    }
}

@Composable
private fun ToolRow(tool: ToolSpec) {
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

@Composable
private fun metricsLlmLabel(raw: String, fallback: String): String {
    val normalized = raw.trim().lowercase()
    return when (normalized) {
        "ready" -> stringResource(R.string.llm_status_ready)
        "loading" -> stringResource(R.string.llm_status_loading)
        "generating" -> stringResource(R.string.llm_status_generating)
        "unavailable" -> stringResource(R.string.llm_status_unavailable)
        "error" -> stringResource(R.string.llm_status_error)
        "not_installed", "not installed" -> stringResource(R.string.llm_status_not_installed)
        "", "no" -> fallback
        else -> raw
    }
}

@Preview(name = "Avanzado", showBackground = true, heightDp = 1600)
@Composable
private fun AdvancedPreview() {
    EcoTheme(darkTheme = true, textScale = 1.15f) {
        AdvancedScreen(state = PreviewAdvancedState, actions = PreviewEcoActions)
    }
}
