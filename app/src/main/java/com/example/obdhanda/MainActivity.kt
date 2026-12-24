package com.example.obdhanda

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.example.obdhanda.data.ObdRepository
import com.example.obdhanda.obd.model.ConnectionState
import com.example.obdhanda.ui.MainViewModel
import com.example.obdhanda.ui.connection.ConnectionScreen
import com.example.obdhanda.ui.dashboard.DashboardScreen
import com.example.obdhanda.ui.diagnostics.DiagnosticsScreen
import com.example.obdhanda.ui.theme.OBDHandaTheme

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
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.CONNECTION) }
    var isNavBarVisible by rememberSaveable { mutableStateOf(true) }
    val defaultLayoutType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(
        currentWindowAdaptiveInfo()
    )

    val connectionState by viewModel.connectionState.collectAsState()
    val dashboardState by viewModel.dashboardState.collectAsState()
    val dtcs by viewModel.dtcs.collectAsState()
    val hasReadDtcs by viewModel.hasReadDtcs.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshBluetoothState(granted || Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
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

    NavigationSuiteScaffold(
        layoutType = if (isNavBarVisible) defaultLayoutType else NavigationSuiteType.None,
        navigationSuiteItems = {
            AppDestinations.entries.forEach { destination ->
                item(
                    icon = {
                        Icon(
                            painter = painterResource(destination.iconRes),
                            contentDescription = destination.label,
                        )
                    },
                    label = { Text(destination.label) },
                    selected = destination == currentDestination,
                    onClick = { currentDestination = destination },
                )
            }
        }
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
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                viewModel.refreshBluetoothState(true)
                            }
                        },
                        onEnableBluetooth = {
                            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        },
                        onRefresh = {
                            viewModel.refreshBluetoothState(
                                hasPermission = hasBluetoothConnectPermission(context),
                                isManualRefresh = true,
                            )
                        },
                        onConnectDevice = { device ->
                            viewModel.connectToDevice(device) {
                                currentDestination = AppDestinations.DASHBOARD
                            }
                        },
                        onStartDemo = {
                            viewModel.startDemoMode {
                                currentDestination = AppDestinations.DASHBOARD
                            }
                        },
                        onDisconnect = { viewModel.disconnect() },
                    )

                    AppDestinations.DASHBOARD -> DashboardScreen(
                        connectionState = connectionState,
                        dashboardState = dashboardState,
                        isNavBarVisible = isNavBarVisible,
                        onToggleNavBar = { isNavBarVisible = !isNavBarVisible },
                        onGoToConnection = { currentDestination = AppDestinations.CONNECTION },
                        onDisconnect = { viewModel.disconnect() },
                    )

                    AppDestinations.DIAGNOSTICS -> DiagnosticsScreen(
                        connectionState = connectionState,
                        uiState = uiState,
                        dtcs = dtcs,
                        hasReadDtcs = hasReadDtcs,
                        onReadDtcs = { viewModel.readDtcs() },
                        onClearDtcs = { viewModel.clearDtcs() },
                        onGoToConnection = { currentDestination = AppDestinations.CONNECTION },
                    )
                }

                if (!isNavBarVisible) {
                    SmallFloatingActionButton(
                        onClick = { isNavBarVisible = true },
                        shape = RoundedCornerShape(14.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_menu),
                            contentDescription = "Mostrar barra de navegación",
                            modifier = Modifier.size(20.dp),
                        )
                    }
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
