package com.example.obdhanda

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import com.example.obdhanda.data.ObdRepository
import com.example.obdhanda.obd.model.ConnectionState
import com.example.obdhanda.ui.MainViewModel
import com.example.obdhanda.ui.connection.ConnectionScreen
import com.example.obdhanda.ui.dashboard.DashboardScreen
import com.example.obdhanda.ui.diagnostics.DiagnosticsScreen
import com.example.obdhanda.ui.theme.OBDHandaTheme
import com.example.obdhanda.ui.theme.ObdAmber
import com.example.obdhanda.ui.theme.ObdCyan
import com.example.obdhanda.ui.theme.ObdGreen
import com.example.obdhanda.ui.theme.ObdRed
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = ObdRepository(applicationContext)
        viewModel = ViewModelProvider(this, MainViewModel.Factory(repository))[MainViewModel::class.java]

        enableEdgeToEdge()
        setContent {
            OBDHandaTheme {
                OBDHandaApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) {
            viewModel.refreshBluetoothState(hasBluetoothConnectPermission(this))
        }
    }
}

enum class AppDestinations(
    val label: String,
    val iconRes: Int,
) {
    CONNECTION("Conexión", R.drawable.ic_bluetooth),
    DASHBOARD("Tablero", R.drawable.ic_dashboard),
    DIAGNOSTICS("Diagnóstico", R.drawable.ic_diagnostics),
}

@Composable
fun OBDHandaApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.CONNECTION) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val openDrawer: () -> Unit = {
        coroutineScope.launch { drawerState.open() }
    }

    val connectionState by viewModel.connectionState.collectAsState()
    val dashboardState by viewModel.dashboardState.collectAsState()
    val dtcs by viewModel.dtcs.collectAsState()
    val hasReadDtcs by viewModel.hasReadDtcs.collectAsState()
    val discoveredDevices by viewModel.discoveredDevices.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val connectGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            grants[Manifest.permission.BLUETOOTH_CONNECT] == true ||
                hasBluetoothConnectPermission(context)
        } else {
            true
        }
        viewModel.refreshBluetoothState(connectGranted)
    }

    val scanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        val hasConnect = hasBluetoothConnectPermission(context)
        viewModel.refreshBluetoothState(hasConnect)
        if (hasConnect && hasBluetoothScanPermission(context)) {
            viewModel.startDiscovery()
        } else {
            viewModel.showStatusMessage(
                "Se necesitan permisos de búsqueda Bluetooth para detectar el escáner.",
            )
        }
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshBluetoothState(hasBluetoothConnectPermission(context))
    }

    LaunchedEffect(Unit) {
        viewModel.refreshBluetoothState(hasBluetoothConnectPermission(context))
    }

    // Keep the screen awake while actively monitoring the vehicle.
    DisposableEffect(connectionState is ConnectionState.Connected) {
        val window = activity?.window
        if (connectionState is ConnectionState.Connected) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Use immersive fullscreen in landscape so the car stereo maximizes usable screen space.
    DisposableEffect(isLandscape) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isLandscape) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    val (statusColor, statusLabel) = when (val state = connectionState) {
        is ConnectionState.Connected -> {
            val label = if (state.isDemo) "MODO DEMO" else state.deviceName
            ObdGreen to label
        }
        is ConnectionState.Connecting -> ObdAmber to "Conectando..."
        is ConnectionState.Error -> ObdRed to "Error de conexión"
        ConnectionState.Disconnected -> MaterialTheme.colorScheme.onSurfaceVariant to "Desconectado"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(260.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "OBD handa",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(statusColor, CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(8.dp))

                AppDestinations.entries.forEach { destination ->
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                painter = painterResource(destination.iconRes),
                                contentDescription = destination.label,
                            )
                        },
                        label = { Text(destination.label) },
                        selected = destination == currentDestination,
                        onClick = {
                            currentDestination = destination
                            coroutineScope.launch { drawerState.close() }
                        },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = ObdCyan.copy(alpha = 0.16f),
                            selectedIconColor = ObdCyan,
                            selectedTextColor = ObdCyan,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }

                if (connectionState is ConnectionState.Connected) {
                    Spacer(Modifier.weight(1f))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    OutlinedButton(
                        onClick = {
                            viewModel.disconnect()
                            coroutineScope.launch { drawerState.close() }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Text("Desconectar")
                    }
                }
            }
        },
    ) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (currentDestination) {
                    AppDestinations.CONNECTION -> ConnectionScreen(
                        uiState = uiState,
                        connectionState = connectionState,
                        discoveredDevices = discoveredDevices,
                        isScanning = isScanning,
                        onOpenMenu = openDrawer,
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.BLUETOOTH_SCAN,
                                    ),
                                )
                            } else {
                                viewModel.refreshBluetoothState(true)
                            }
                        },
                        onEnableBluetooth = {
                            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        },
                        onOpenBluetoothSettings = {
                            val opened = openBluetoothSettings(context)
                            if (!opened) {
                                viewModel.showStatusMessage(
                                    "Este estéreo no tiene la pantalla estándar de Ajustes Bluetooth. Usá \"Buscar dispositivos\" aquí mismo.",
                                )
                            }
                        },
                        onStartScan = {
                            if (hasBluetoothConnectPermission(context) && hasBluetoothScanPermission(context)) {
                                viewModel.startDiscovery()
                            } else {
                                scanPermissionLauncher.launch(requiredScanPermissions())
                            }
                        },
                        onStopScan = { viewModel.stopDiscovery() },
                        onPairDevice = { device -> viewModel.pairDevice(device) },
                        onRefresh = {
                            viewModel.refreshBluetoothState(
                                hasPermission = hasBluetoothConnectPermission(context),
                                isManualRefresh = true,
                            )
                        },
                        onConnectDevice = { device ->
                            viewModel.stopDiscovery()
                            viewModel.connectToDevice(device) {
                                currentDestination = AppDestinations.DASHBOARD
                            }
                        },
                        onStartDemo = {
                            viewModel.stopDiscovery()
                            viewModel.startDemoMode {
                                currentDestination = AppDestinations.DASHBOARD
                            }
                        },
                        onDisconnect = { viewModel.disconnect() },
                    )

                    AppDestinations.DASHBOARD -> DashboardScreen(
                        connectionState = connectionState,
                        dashboardState = dashboardState,
                        onOpenMenu = openDrawer,
                        onGoToConnection = { currentDestination = AppDestinations.CONNECTION },
                        onDisconnect = { viewModel.disconnect() },
                    )

                    AppDestinations.DIAGNOSTICS -> DiagnosticsScreen(
                        connectionState = connectionState,
                        uiState = uiState,
                        dtcs = dtcs,
                        hasReadDtcs = hasReadDtcs,
                        onOpenMenu = openDrawer,
                        onReadDtcs = { viewModel.readDtcs() },
                        onClearDtcs = { viewModel.clearDtcs() },
                        onGoToConnection = { currentDestination = AppDestinations.CONNECTION },
                    )
                }
            }
        }
    }
}

private fun hasBluetoothConnectPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun hasBluetoothScanPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_SCAN,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }
}

private fun requiredScanPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
}

private fun openBluetoothSettings(context: android.content.Context): Boolean {
    val intents = listOf(
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
        Intent().setComponent(
            ComponentName(
                "com.android.settings",
                "com.android.settings.bluetooth.BluetoothSettings",
            ),
        ),
    )
    for (intent in intents) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try fallback component
        } catch (_: SecurityException) {
            // Try fallback component
        }
    }
    return false
}
