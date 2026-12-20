package com.example.logematic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.logematic.ui.CircuitScreen
import com.example.logematic.ui.state.CircuitViewModel
import com.example.logematic.ui.theme.LogematicTheme

class MainActivity : ComponentActivity() {
    private val viewModel: CircuitViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // Получение состояния темы из модели представления.
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            // Применение выбранной темы к экрану.
            LogematicTheme(darkTheme = state.isDarkTheme) {
                CircuitScreen(viewModel)
            }
        }
    }
}