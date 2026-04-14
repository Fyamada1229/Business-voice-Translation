package com.mukuil.voicerecognition.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mukuil.voicerecognition.R
import com.mukuil.voicerecognition.model.UiMode
import com.mukuil.voicerecognition.model.UiState

@Composable
fun MainScreen(
    uiState: UiState,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    val scrollState = rememberScrollState()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Mukuil Voice Recognition",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "日本語音声入力 MVP",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStartClick,
                    enabled = uiState.mode != UiMode.Listening,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(R.string.start_recognition), fontSize = 18.sp)
                }

                OutlinedButton(
                    onClick = onStopClick,
                    enabled = uiState.mode == UiMode.Listening,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(R.string.stop_recognition), fontSize = 18.sp)
                }

                OutlinedButton(
                    onClick = onCancelClick,
                    enabled = uiState.mode == UiMode.Listening,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(R.string.cancel_recognition), fontSize = 18.sp)
                }
            }

            StatusCard(mode = uiState.mode)
            SectionCard(title = "partial") {
                Text(text = uiState.partialResult.ifBlank { "(未取得)" }, fontSize = 18.sp)
            }
            SectionCard(title = "final") {
                Text(text = uiState.finalResult.ifBlank { "(未取得)" }, fontSize = 20.sp)
            }
            SectionCard(title = "エラーメッセージ") {
                Text(
                    text = uiState.errorMessage ?: "(なし)",
                    fontSize = 16.sp,
                    color = if (uiState.errorMessage == null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
            SectionCard(title = "最終結果履歴 (最新5件)") {
                if (uiState.history.isEmpty()) {
                    Text(text = "(履歴なし)", fontSize = 16.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.history.forEachIndexed { index, item ->
                            Text(text = "${index + 1}. $item", fontSize = 16.sp)
                        }
                    }
                }
            }

            if (!uiState.hasAudioPermission) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.grant_microphone_permission_for_recognition),
                        modifier = Modifier.padding(14.dp),
                        fontSize = 16.sp,
                        color = Color(0xFF8A4B08)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusCard(mode: UiMode) {
    val (text, color) = when (mode) {
        UiMode.Idle -> "Idle" to Color(0xFF616161)
        UiMode.Listening -> "Listening" to Color(0xFF00695C)
        UiMode.Result -> "Result" to Color(0xFF1B5E20)
        UiMode.Error -> "Error" to Color(0xFFB71C1C)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = "現在状態", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text = text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}
