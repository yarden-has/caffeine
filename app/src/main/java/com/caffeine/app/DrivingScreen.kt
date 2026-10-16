package com.caffeine.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val OledBlack = Color(0xFF000000)
private val InRangeGreen = Color(0xFF00E676)
private val HighAmber = Color(0xFFFFD740)
private val UrgentLowRed = Color(0xFFFF5252)
private val StaleGray = Color(0xFF9E9E9E)
private val SubtleTextGray = Color(0xFFB0BEC5)

@Composable
fun DrivingScreen(
    reading: GlucoseReading?,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(reading, hasPermission) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            if (hasPermission) {
                onRefresh()
            }
            delay(15_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            !hasPermission -> PermissionPrompt(onRequestPermission = onRequestPermission)
            reading == null -> WaitingForReadingState()
            else -> ActiveGlucoseDisplay(reading = reading, nowMillis = nowMillis)
        }
    }
}

@Composable
private fun ActiveGlucoseDisplay(reading: GlucoseReading, nowMillis: Long) {
    val isStale = reading.isStale(nowMillis)
    val primaryColor = when {
        isStale -> StaleGray
        reading.mgDl < GlucoseReading.URGENT_LOW_THRESHOLD -> UrgentLowRed
        reading.mgDl > GlucoseReading.HIGH_THRESHOLD -> HighAmber
        else -> InRangeGreen
    }

    val elapsedMinutes = ((nowMillis - reading.timestampMillis) / 60_000L).coerceAtLeast(0L)
    val ageLabel = when {
        elapsedMinutes == 0L -> "Just now"
        elapsedMinutes == 1L -> "1 min ago"
        else -> "$elapsedMinutes min ago"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = reading.displayValue,
                color = primaryColor,
                fontSize = 148.sp,
                fontWeight = FontWeight.Black,
                textDecoration = if (isStale) TextDecoration.LineThrough else TextDecoration.None
            )
            if (reading.trend != TrendArrow.UNKNOWN) {
                Text(
                    text = " ${reading.trend.symbol}",
                    color = primaryColor,
                    fontSize = 112.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = "mg/dL  •  ${reading.trend.label}",
            color = SubtleTextGray,
            fontSize = 26.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = if (isStale) "STALE READING ($ageLabel)" else ageLabel,
            color = if (isStale) UrgentLowRed else SubtleTextGray,
            fontSize = 22.sp,
            fontWeight = if (isStale) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun WaitingForReadingState() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "---",
            color = StaleGray,
            fontSize = 136.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Waiting for Dexcom G7 notification…",
            color = SubtleTextGray,
            fontSize = 24.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Ensure the Dexcom G7 app is running and notifications are enabled.",
            color = StaleGray,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PermissionPrompt(onRequestPermission: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Dexcom G7 Access Needed",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Caffeine reads your live glucose level directly from the Dexcom G7 notification banner while you drive.",
            color = SubtleTextGray,
            fontSize = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = InRangeGreen,
                contentColor = OledBlack
            )
        ) {
            Text(
                text = "Grant Notification Access",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
