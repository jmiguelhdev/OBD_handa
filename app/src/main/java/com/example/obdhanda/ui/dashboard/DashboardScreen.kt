package com.example.obdhanda.ui.dashboard

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.obdhanda.R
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
    onOpenMenu: () -> Unit,
    onGoToConnection: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val voltageColor = when {
        dashboardState.batteryVoltage == null -> MaterialTheme.colorScheme.onSurfaceVariant
        dashboardState.batteryVoltage < 11.8 -> ObdRed
        dashboardState.batteryVoltage < 12.6 -> ObdAmber
        else -> ObdGreen
    }
    val voltageText = dashboardState.batteryVoltage?.let {
        String.format(Locale.US, "%.1f", it)
    } ?: "--"

    if (isLandscape) {
        // Fullscreen landscape cluster: zero scroll, gauges expand to fill available height.
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DashboardHeader(
                connectionState = connectionState,
                isLandscape = true,
                onOpenMenu = onOpenMenu,
                onGoToConnection = onGoToConnection,
                onDisconnect = onDisconnect,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RpmGauge(
                    dashboardState = dashboardState,
                    compact = true,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                SpeedGauge(
                    dashboardState = dashboardState,
                    compact = true,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                CoolantGauge(
                    dashboardState = dashboardState,
                    compact = true,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricCard(
                    title = "Batería",
                    value = voltageText,
                    unit = "V",
                    accentColor = voltageColor,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = "Carga",
                    value = dashboardState.engineLoadPct?.toString() ?: "--",
                    unit = "%",
                    accentColor = ObdCyan,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = "Acelerador",
                    value = dashboardState.throttlePct?.toString() ?: "--",
                    unit = "%",
                    accentColor = ObdCyan,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = "Admisión",
                    value = dashboardState.intakeAirTempC?.toString() ?: "--",
                    unit = "°C",
                    accentColor = ObdAmber,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = "MAP",
                    value = dashboardState.mapKpa?.toString() ?: "--",
                    unit = "kPa",
                    accentColor = ObdGreen,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DashboardHeader(
                connectionState = connectionState,
                isLandscape = false,
                onOpenMenu = onOpenMenu,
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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

        // Portrait: RPM + Velocidad gauges, then Refrigerante gauge paired with Voltaje & Carga.
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RpmGauge(dashboardState = dashboardState, compact = false, modifier = Modifier.weight(1f))
                SpeedGauge(dashboardState = dashboardState, compact = false, modifier = Modifier.weight(1f))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoolantGauge(dashboardState = dashboardState, compact = false, modifier = Modifier.weight(1f))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        title = "Voltaje batería",
                        value = voltageText,
                        unit = "V",
                        accentColor = voltageColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MetricCard(
                        title = "Carga motor",
                        value = dashboardState.engineLoadPct?.toString() ?: "--",
                        unit = "%",
                        accentColor = ObdCyan,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricCard(
                    title = "Acelerador",
                    value = dashboardState.throttlePct?.toString() ?: "--",
                    unit = "%",
                    accentColor = ObdCyan,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    title = "Temp. admisión",
                    value = dashboardState.intakeAirTempC?.toString() ?: "--",
                    unit = "°C",
                    accentColor = ObdAmber,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            MetricCard(
                title = "Presión MAP",
                value = dashboardState.mapKpa?.toString() ?: "--",
                unit = "kPa",
                accentColor = ObdGreen,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun RpmGauge(
    dashboardState: ObdDashboardState,
    compact: Boolean,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier,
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
        compact = compact,
        fillHeight = fillHeight,
        modifier = modifier,
    )
}

@Composable
private fun SpeedGauge(
    dashboardState: ObdDashboardState,
    compact: Boolean,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    GaugeCard(
        title = "VELOCIDAD",
        value = dashboardState.speedKmh?.toFloat(),
        displayValue = dashboardState.speedKmh?.toString() ?: "--",
        unit = "km/h",
        maxValue = 220f,
        warningFraction = 0.60f,
        dangerFraction = 0.80f,
        accentColor = ObdGreen,
        compact = compact,
        fillHeight = fillHeight,
        modifier = modifier,
    )
}

@Composable
private fun CoolantGauge(
    dashboardState: ObdDashboardState,
    compact: Boolean,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    GaugeCard(
        title = if (compact) "TEMP. MOTOR" else "REFRIGERANTE",
        value = dashboardState.coolantTempC?.toFloat(),
        displayValue = dashboardState.coolantTempC?.toString() ?: "--",
        unit = "°C",
        minValue = 40f,
        maxValue = 130f,
        warningFraction = 0.61f, // ~95°C
        dangerFraction = 0.72f,  // ~105°C
        accentColor = ObdCyan,
        compact = compact,
        fillHeight = fillHeight,
        modifier = modifier,
    )
}

@Composable
private fun DashboardHeader(
    connectionState: ConnectionState,
    isLandscape: Boolean,
    onOpenMenu: () -> Unit,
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
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onOpenMenu,
                modifier = if (isLandscape) Modifier.size(36.dp) else Modifier,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_menu),
                    contentDescription = "Abrir menú",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            if (isLandscape) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(color, CircleShape),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            } else {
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
            }
        }
        if (connectionState is ConnectionState.Connected) {
            OutlinedButton(
                onClick = onDisconnect,
                contentPadding = if (isLandscape) PaddingValues(horizontal = 12.dp, vertical = 2.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = if (isLandscape) Modifier.height(32.dp) else Modifier,
            ) {
                Text("Desconectar", maxLines = 1)
            }
        } else {
            OutlinedButton(
                onClick = onGoToConnection,
                contentPadding = if (isLandscape) PaddingValues(horizontal = 12.dp, vertical = 2.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = if (isLandscape) Modifier.height(32.dp) else Modifier,
            ) {
                Text("Conectar", maxLines = 1)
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
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(if (compact) 12.dp else 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 10.dp else 16.dp, vertical = if (compact) 8.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp),
        ) {
            Text(
                text = title,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = value,
                    fontSize = if (compact) 22.sp else 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (value == "--") {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = unit,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                    color = accentColor,
                    modifier = Modifier.padding(bottom = if (compact) 2.dp else 4.dp),
                )
            }
        }
    }
}
