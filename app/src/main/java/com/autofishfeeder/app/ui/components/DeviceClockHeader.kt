package com.autofishfeeder.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.autofishfeeder.app.ui.shared.DeviceClockState
import com.autofishfeeder.app.ui.theme.Aqua
import com.autofishfeeder.app.ui.theme.DeepBlue
import com.autofishfeeder.app.ui.theme.OceanBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceClockHeader(
    clockState: DeviceClockState,
    modifier: Modifier = Modifier
) {
    CenterAlignedTopAppBar(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(OceanBlue, DeepBlue)
            )
        ),
        title = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = clockState.deviceTime ?: "--:--:--",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Text(
                    text = clockState.deviceDate ?: "Syncing from ESP32...",
                    style = MaterialTheme.typography.bodySmall,
                    color = Aqua.copy(alpha = 0.9f)
                )
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = OceanBlue,
            scrolledContainerColor = DeepBlue
        )
    )
}
