package com.example.obdhanda.ui.connection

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.obdhanda.R
import com.example.obdhanda.obd.model.ConnectionState
import com.example.obdhanda.obd.model.PairedDevice
import com.example.obdhanda.ui.MainUiState
import com.example.obdhanda.ui.theme.ObdAmber
import com.example.obdhanda.ui.theme.ObdCyan
import com.example.obdhanda.ui.theme.ObdGreen
import com.example.obdhanda.ui.theme.ObdRed

@Composable
fun ConnectionScreen(
    uiState: MainUiState,
    connectionState: ConnectionState,
    onRequestPermission: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onRefresh: () -> Unit,
    onConnectDevice: (PairedDevice) -> Unit,
    onStartDemo: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isConnecting = connectionState is ConnectionState.Connecting

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "OBD handa",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Conectá tu escáner Bluetooth ELM327 o probá el modo demo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            ConnectionStatusBanner(
                connectionState = connectionState,
                onDisconnect = onDisconnect,
            )
        }

        item {
            DemoModeCard(
                enabled = !isConnecting,
                isDemoConnected = connectionState is ConnectionState.Connected && connectionState.isDemo,
                onStartDemo = onStartDemo,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Dispositivos emparejados",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                OutlinedButton(
                    onClick = onRefresh,
                ) {
                    Text("Actualizar")
                }
            }
        }

        when {
            !uiState.bluetoothAvailable -> {
                item {
                    InfoCard(
                        title = "Bluetooth no disponible",
                        description = "Este dispositivo o emulador no cuenta con hardware Bluetooth. Podés usar el Modo Demo para probar toda la app.",
                    )
                }
            }

            !uiState.hasBluetoothPermission -> {
                item {
                    InfoCard(
                        title = "Permiso Bluetooth necesario",
                        description = "Para ver y conectar con el escáner \"handa\", otorgá el permiso de dispositivos cercanos.",
                        actionLabel = "Conceder permiso",
                        onAction = onRequestPermission,
                    )
                }
            }

            !uiState.bluetoothEnabled -> {
                item {
                    InfoCard(
                        title = "Bluetooth desactivado",
                        description = "Activá Bluetooth para conectarte a tu interfaz OBD-II emparejada.",
                        actionLabel = "Activar Bluetooth",
                        onAction = onEnableBluetooth,
                    )
                }
            }

            uiState.pairedDevices.isEmpty() -> {
                item {
                    InfoCard(
                        title = "No hay dispositivos emparejados",
                        description = "Emparejá primero tu escáner \"handa\" desde Ajustes > Bluetooth del teléfono (PIN habitual: 1234 o 0000) y luego tocá Actualizar.",
                    )
                }
            }

            else -> {
                items(
                    items = uiState.pairedDevices,
                    key = { it.address },
                ) { device ->
                    PairedDeviceCard(
                        device = device,
                        isConnecting = isConnecting,
                        isConnected = connectionState is ConnectionState.Connected &&
                            !connectionState.isDemo &&
                            connectionState.deviceName == device.name,
                        onConnect = { onConnectDevice(device) },
                    )
                }
            }
        }

        uiState.statusMessage?.let { msg ->
            item {
                val isInfoMessage = msg.startsWith("Lista actualizada")
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isInfoMessage) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        ObdAmber
                    },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ConnectionStatusBanner(
    connectionState: ConnectionState,
    onDisconnect: () -> Unit,
) {
    val (dotColor, title, subtitle) = when (connectionState) {
        ConnectionState.Disconnected -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Desconectado",
            "Seleccioná un dispositivo o iniciá el modo demo.",
        )
        is ConnectionState.Connecting -> Triple(
            ObdAmber,
            "Conectando a ${connectionState.deviceName}...",
            "Inicializando protocolo ELM327 (ATZ / ATSP0).",
        )
        is ConnectionState.Connected -> Triple(
            ObdGreen,
            if (connectionState.isDemo) "Modo Demo activo" else "Conectado a ${connectionState.deviceName}",
            "Recibiendo lecturas en tiempo real.",
        )
        is ConnectionState.Error -> Triple(
            ObdRed,
            "Error de conexión",
            connectionState.message,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (connectionState is ConnectionState.Connecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = ObdAmber,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(dotColor, CircleShape),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (connectionState) {
                is ConnectionState.Connecting -> {
                    OutlinedButton(onClick = onDisconnect) {
                        Text("Cancelar")
                    }
                }
                is ConnectionState.Connected -> {
                    OutlinedButton(onClick = onDisconnect) {
                        Text("Cortar")
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun DemoModeCard(
    enabled: Boolean,
    isDemoConnected: Boolean,
    onStartDemo: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, ObdCyan.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Probar sin el auto",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ObdCyan,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Simula RPM, velocidad, temperaturas, voltaje y códigos de falla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onStartDemo,
                enabled = enabled && !isDemoConnected,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ObdCyan,
                    contentColor = MaterialTheme.colorScheme.background,
                ),
            ) {
                Text(if (isDemoConnected) "Activo" else "Modo Demo")
            }
        }
    }
}

@Composable
private fun PairedDeviceCard(
    device: PairedDevice,
    isConnecting: Boolean,
    isConnected: Boolean,
    onConnect: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (device.isSuggested) {
            BorderStroke(1.dp, ObdCyan.copy(alpha = 0.7f))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        },
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_bluetooth),
                contentDescription = null,
                tint = if (device.isSuggested) ObdCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (device.isSuggested) {
                        Surface(
                            color = ObdCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = "OBD",
                                style = MaterialTheme.typography.labelSmall,
                                color = ObdCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = device.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onConnect,
                enabled = !isConnecting && !isConnected,
            ) {
                Text(if (isConnected) "Conectado" else "Conectar")
            }
        }
    }
}

@Composable
private fun InfoCard(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
