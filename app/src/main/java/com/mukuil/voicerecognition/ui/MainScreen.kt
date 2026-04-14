package com.mukuil.voicerecognition.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mukuil.voicerecognition.R
import com.mukuil.voicerecognition.model.UiMode
import com.mukuil.voicerecognition.model.UiState

@Composable
fun MainScreen(
    uiState: UiState,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit
) {
    val isPreparing = uiState.mode == UiMode.PreparingEngine || uiState.mode == UiMode.PreparingTranslation
    val canStart = uiState.mode != UiMode.Listening && !isPreparing
    val canStop = uiState.mode == UiMode.Listening || isPreparing

    val recognizedText = when {
        uiState.partialResult.isNotBlank() -> uiState.partialResult
        uiState.finalResult.isNotBlank() -> uiState.finalResult
        else -> stringResource(R.string.recognition_text_placeholder)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onStartClick,
                    enabled = canStart,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(R.string.start_recognition))
                }

                Button(
                    onClick = onStopClick,
                    enabled = canStop,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(R.string.stop_recognition))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            uiState.preparingMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Text(
                text = stringResource(R.string.recognition_text_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = recognizedText,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
