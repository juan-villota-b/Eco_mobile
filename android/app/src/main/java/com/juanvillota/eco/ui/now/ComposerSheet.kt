package com.juanvillota.eco.ui.now

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoType
import com.juanvillota.eco.ui.NowDimens
import kotlinx.coroutines.delay

/**
 * Composer sheet: the same command box as before, opened from the dock instead
 * of occupying the conversation. The column scrolls so large text and the IME
 * never hide the field or the send button.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComposerSheet(
    actions: EcoActions,
    onDismiss: () -> Unit,
) {
    val palette = EcoColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf("") }
    val sendDescription = stringResource(R.string.now_send_description)
    val example1 = stringResource(R.string.now_compose_example_1)
    val example2 = stringResource(R.string.now_compose_example_2)
    val example3 = stringResource(R.string.now_compose_example_3)
    val send: () -> Unit = {
        val command = text.trim()
        if (command.isNotEmpty()) {
            actions.onTextCommand(command)
            text = ""
            keyboard?.hide()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(
            topStart = NowDimens.SheetCorner,
            topEnd = NowDimens.SheetCorner,
        ),
        containerColor = palette.ink900,
        contentColor = palette.paper,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.now_composer_title),
                modifier = Modifier.semantics { heading() },
                style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                color = palette.paper,
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = NowDimens.ComposerFieldMinHeight)
                    .testTag("command_input")
                    .focusRequester(focusRequester),
                label = {
                    Text(
                        text = stringResource(R.string.now_command_label),
                        style = EcoType.stateWord,
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.now_command_placeholder),
                        style = EcoType.stateWord,
                    )
                },
                textStyle = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.amber,
                    unfocusedBorderColor = palette.border,
                    cursorColor = palette.amber,
                    focusedLabelColor = palette.amber,
                    unfocusedLabelColor = palette.paperDim,
                    focusedPlaceholderColor = palette.paperMute,
                    unfocusedPlaceholderColor = palette.paperMute,
                    focusedTextColor = palette.paper,
                    unfocusedTextColor = palette.paper,
                ),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExampleChip(
                    label = example1,
                    onClick = { text = example1 },
                )
                ExampleChip(
                    label = example2,
                    onClick = { text = example2 },
                )
                ExampleChip(
                    label = example3,
                    onClick = { text = example3 },
                )
            }
            Button(
                onClick = send,
                enabled = text.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(NowDimens.ComposerSendHeight)
                    .testTag("send_button")
                    .semantics { contentDescription = sendDescription },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.amber,
                    contentColor = palette.onAmber,
                    disabledContainerColor = palette.paper.copy(alpha = 0.18f),
                    disabledContentColor = palette.paper.copy(alpha = 0.45f),
                ),
            ) {
                Icon(
                    imageVector = EcoGlyphs.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.now_send),
                    style = EcoType.stateWord.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            Text(
                text = stringResource(R.string.now_composer_hint),
                style = EcoType.stateWord,
                color = palette.paperMute,
            )
        }
        LaunchedEffect(Unit) {
            delay(200)
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
}

@Composable
private fun ExampleChip(label: String, onClick: () -> Unit) {
    val palette = EcoColors
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, palette.border),
    ) {
        Text(
            text = label,
            style = EcoType.stateWord,
            color = palette.paperDim,
        )
    }
}
