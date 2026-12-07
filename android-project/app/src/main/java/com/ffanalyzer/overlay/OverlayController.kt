package com.ffanalyzer.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class OverlayUiState(
    val isVisible: Boolean = false,
    val isMinimized: Boolean = false,
    val opacity: Float = 0.88f,
    val scale: Float = 1.0f
)

class OverlayController {
    private val _state = MutableStateFlow(OverlayUiState())
    val state: StateFlow<OverlayUiState> = _state.asStateFlow()

    fun setVisible(visible: Boolean) {
        _state.update { it.copy(isVisible = visible) }
    }

    fun toggleMinimized() {
        _state.update { it.copy(isMinimized = !it.isMinimized) }
    }

    fun updateAppearance(opacity: Float, scale: Float) {
        _state.update {
            it.copy(
                opacity = opacity.coerceIn(0.35f, 1.0f),
                scale = scale.coerceIn(0.75f, 1.35f)
            )
        }
    }
}
