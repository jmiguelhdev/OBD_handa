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
    isNavBarVisible: Boolean,
    onToggleNavBar: () -> Unit,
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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            horizontal = if (isLandscape) 12.dp else 16.dp,
            vertical = if (isLandscape) 8.dp else 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 12.dp),
    ) {
        item {
            DashboardHeader(
                connectionState = connectionState,
                isNavBarVisible = isNavBarVisible,
                isLandscape = isLandscape,
                onToggleNavBar = onToggleNavBar,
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
                        modifier = Modifier.padding(if (isLandscape) 14.dp else 20.dp),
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

        if (isLandscape) {
            // Landscape: all 3 circular gauges fit side by side above the fold.
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RpmGauge(dashboardState = dashboardState, compact = true, modifier = Modifier.weight(1f))
                    SpeedGauge(dashboardState = dashboardState, compact = true, modifier = Modifier.weight(1f))
                    CoolantGauge(dashboardState = dashboardState, compact = true, modifier = Modifier.weight(1f))
                }
            }

            item {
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
        } else {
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
        }

        item {
            Spacer(Modifier.height(if (isNavBarVisible) 4.dp else 44.dp))
        }
    }
}

@Composable
private fun RpmGauge(
    dashboardState: ObdDashboardState,
    compact: Boolean,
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
        modifier = modifier,
    )
}

@Composable
private fun SpeedGauge(
    dashboardState: ObdDashboardState,
    compact: Boolean,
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
        modifier = modifier,
    )
}

@Composable
private fun CoolantGauge(
    dashboardState: ObdDashboardState,
    compact: Boolean,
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
        modifier = modifier,
    )
}

@Composable
private fun DashboardHeader(
    connectionState: ConnectionState,
    isNavBarVisible: Boolean,
    isLandscape: Boolean,
    onToggleNavBar: () -> Unit,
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Tablero en vivo",
                style = if (isLandscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onToggleNavBar) {
                Icon(
                    painter = painterResource(
                        if (isNavBarVisible) R.drawable.ic_visibility_off else R.drawable.ic_menu
                    ),
                    contentDescription = if (isNavBarVisible) "Ocultar barra de navegación" else "Mostrar barra de navegación",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (connectionState is ConnectionState.Connected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    contentPadding = if (isLandscape) PaddingValues(horizontal = 12.dp, vertical = 4.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("Desconectar")
                }
            } else {
                OutlinedButton(
                    onClick = onGoToConnection,
                    contentPadding = if (isLandscape) PaddingValues(horizontal = 12.dp, vertical = 4.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("Conectar")
                }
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
