package com.example.obdhanda.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.obdhanda.obd.model.ConnectionState
import com.example.obdhanda.obd.model.ObdDashboardState
import com.example.obdhanda.ui.theme.ObdAmber
import com.example.obdhanda.ui.theme.ObdCyan
import com.example.obdhanda.ui.theme.ObdGreen
import com.example.obdhanda.ui.theme.ObdRed
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    connectionState: ConnectionState,
    dashboardState: ObdDashboardState,
    onGoToConnection: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DashboardHeader(
                connectionState = connectionState,
                onGoToConnection = onGoToConnection,
                onDisconnect = onDisconnect,
            )
        }

        if (connectionState !is ConnectionState.Connected) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Sin conexión activa",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Conectate a tu escáner \"handa\" o iniciá el Modo Demo para visualizar las lecturas en tiempo real.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onGoToConnection) {
                            Text("Ir a Conexión")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GaugeCard(
                    title = "RPM",
                    value = dashboardState.rpm?.toFloat(),
                    displayValue = dashboardState.rpm?.roundToInt()?.toString() ?: "--",
                    unit = "rpm",
                    maxValue = 7000f,
                    warningFraction = 0.68f,
                    dangerFraction = 0.82f,
                    accentColor = ObdCyan,
                    modifier = Modifier.weight(1f),
                )
                GaugeCard(
                    title = "VELOCIDAD",
                    value = dashboardState.speedKmh?.toFloat(),
                    displayValue = dashboardState.speedKmh?.toString() ?: "--",
                    unit = "km/h",
                    maxValue = 220f,
                    warningFraction = 0.60f,
                    dangerFraction = 0.80f,
                    accentColor = ObdGreen,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val coolantColor = when {
                    dashboardState.coolantTempC == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    dashboardState.coolantTempC >= 102 -> ObdRed
                    dashboardState.coolantTempC >= 95 -> ObdAmber
                    else -> ObdCyan
                }
                MetricCard(
                    title = "Refrigerante",
                    value = dashboardState.coolantTempC?.toString() ?: "--",
                    unit = "°C",
                    accentColor = coolantColor,
                    modifier = Modifier.weight(1f),
                )

                val voltageColor = when {
                    dashboardState.batteryVoltage == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    dashboardState.batteryVoltage < 11.8 -> ObdRed
                    dashboardState.batteryVoltage < 12.6 -> ObdAmber
                    else -> ObdGreen
                }
                MetricCard(
                    title = "Voltaje batería",
                    value = dashboardState.batteryVoltage?.let {
                        String.format(Locale.US, "%.1f", it)
                    } ?: "--",
                    unit = "V",
                    accentColor = voltageColor,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricCard(
                    title = "Carga motor",
                    value = dashboardState.engineLoadPct?.toString() ?: "--",
                    unit = "%",
                    accentColor = ObdCyan,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = "Acelerador",
                    value = dashboardState.throttlePct?.toString() ?: "--",
                    unit = "%",
                    accentColor = ObdCyan,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricCard(
                    title = "Temp. admisión",
                    value = dashboardState.intakeAirTempC?.toString() ?: "--",
                    unit = "°C",
                    accentColor = ObdAmber,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = "Presión MAP",
                    value = dashboardState.mapKpa?.toString() ?: "--",
                    unit = "kPa",
                    accentColor = ObdGreen,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun DashboardHeader(
    connectionState: ConnectionState,
    onGoToConnection: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val (color, label) = when (connectionState) {
        is ConnectionState.Connected -> {
            val text = if (connectionState.isDemo) "MODO DEMO" else connectionState.deviceName
            ObdGreen to text
        }
        is ConnectionState.Connecting -> ObdAmber to "Conectando..."
        is ConnectionState.Error -> ObdRed to "Error de conexión"
        ConnectionState.Disconnected -> MaterialTheme.colorScheme.onSurfaceVariant to "Desconectado"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "Tablero en vivo",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(color, CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        if (connectionState is ConnectionState.Connected) {
            OutlinedButton(onClick = onDisconnect) {
                Text("Desconectar")
            }
        } else {
            OutlinedButton(onClick = onGoToConnection) {
                Text("Conectar")
            }
        }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    unit: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = value,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (value == "--") {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.titleSmall,
                    color = accentColor,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}
