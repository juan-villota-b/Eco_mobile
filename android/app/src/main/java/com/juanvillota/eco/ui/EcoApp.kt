package com.juanvillota.eco.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.UiState

/**
 * Root composable. It only routes between the two screens and applies the
 * theme stored in settings; no ViewModel, stores or business logic live here.
 */
@Composable
fun EcoApp(
    state: UiState,
    actions: EcoActions,
    modifier: Modifier = Modifier,
) {
    EcoTheme(
        darkTheme = !state.settings.theme.equals("light", ignoreCase = true),
        textScale = state.settings.textScale,
    ) {
        if (state.advanced) {
            AdvancedScreen(state = state, actions = actions, modifier = modifier)
        } else {
            NowScreen(state = state, actions = actions, modifier = modifier)
        }
    }
}

@Preview(name = "Eco · Ahora", showBackground = true, heightDp = 1100)
@Composable
private fun EcoAppNowPreview() {
    EcoApp(state = PreviewNowState, actions = PreviewEcoActions)
}

@Preview(name = "Eco · Avanzado", showBackground = true, heightDp = 1600)
@Composable
private fun EcoAppAdvancedPreview() {
    EcoApp(state = PreviewAdvancedState, actions = PreviewEcoActions)
}
