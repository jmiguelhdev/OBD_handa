# OBDhanda MVP — Diseño Técnico

**Fecha:** 2026-12-23  
**Plataforma:** Android (Kotlin 2.2.10, AGP 9.5.3, Jetpack Compose + Material 3, `minSdk = 29`, `targetSdk = 37`)  
**Paquete base:** `com.example.obdhanda`

## 1. Objetivo y Alcance (MVP)

OBDhanda es una aplicación Android para conectarse a un escáner automotriz OBD-II Bluetooth Clásico (SPP/RFCOMM, compatible con ELM327/Torque — específicamente el dispositivo `"handa"` del usuario) y mostrar lecturas del vehículo en tiempo real junto con diagnóstico básico de códigos de falla (DTC).

### Incluido en MVP
- Conexión mediante Bluetooth Clásico (SPP/RFCOMM) a dispositivos previamente emparejados en Android (resaltando coincidencias con `"handa"`).
- **Modo Demo simulado** para probar dashboard y diagnóstico sin estar conectado a un vehículo.
- Dashboard en vivo en tema oscuro automotriz (unidades métricas: `km/h`, `°C`, `kPa`, `%`, `V`):
  - Medidores circulares (`Canvas`): **RPM** y **Velocidad (`km/h`)**.
  - Tarjetas numéricas: **Temperatura de refrigerante (`°C`)**, **Carga del motor (`%`)**, **Posición del acelerador (`%`)**, **Voltaje de batería (`V`)**, **Temperatura de aire de admisión (`°C`)** y **Presión absoluta del múltiple / MAP (`kPa`)**.
- Diagnóstico DTC:
  - Lectura de códigos almacenados (OBD Mode `03`) con descripción en español para los códigos más comunes y descripción genérica por prefijo (`P`, `C`, `B`, `U`).
  - Borrado de códigos de falla (OBD Mode `04`) protegido con diálogo de confirmación explícito.
- Mantener la pantalla encendida (`FLAG_KEEP_SCREEN_ON`) mientras la sesión OBD esté activa.

### Fuera de alcance (iteraciones futuras)
- Soporte Bluetooth Low Energy (BLE).
- Servicio en segundo plano (`ForegroundService`) para mantener la conexión con la app minimizada.
- Historial/registro de viajes y exportación CSV.
- Descubrimiento activo de dispositivos Bluetooth nuevos (se seleccionan dispositivos ya emparejados en los ajustes del sistema).

## 2. Arquitectura y Estructura de Paquetes

Enfoque **MVVM** con cliente ELM327 propio en Kotlin puro, Coroutines y `StateFlow`, sin frameworks de inyección de dependencias externos ni librerías OBD heredadas.

```text
app/src/main/java/com/example/obdhanda/
├── MainActivity.kt
├── obd/
│   ├── model/
│   │   ├── ConnectionState.kt      # Disconnected, Connecting, Connected, Error
│   │   ├── DtcCode.kt              # Código + descripción + categoría
│   │   ├── ObdDashboardState.kt    # Últimas lecturas + timestamp
│   │   └── PairedDevice.kt         # name, address, isSuggested ("handa")
│   ├── protocol/
│   │   ├── DtcCatalog.kt           # Catálogo local en español + fallback por prefijo
│   │   ├── Elm327Client.kt         # Init AT, cola secuencial con Mutex, polling PIDs y DTC
│   │   ├── ObdParser.kt            # Parsing puro de respuestas Mode 01, ATRV y Mode 03
│   │   ├── ObdPid.kt               # Definición de PIDs soportados (comando, unidad, rango)
│   │   └── ObdTransport.kt         # Interfaz suspendible de transporte
│   └── transport/
│       ├── BluetoothSppTransport.kt # RFCOMM SPP en Dispatchers.IO
│       └── SimulatedObdTransport.kt # Simulador realista de motor y DTCs
├── data/
│   └── ObdRepository.kt            # Orquesta transporte activo, polling y reconexión
└── ui/
    ├── theme/                      # Tema oscuro automotriz (Color, Theme, Type)
    ├── MainViewModel.kt            # StateFlow unificado y acciones de UI
    ├── connection/
    │   └── ConnectionScreen.kt     # Estado BT, permisos, lista emparejados, botón Modo Demo
    ├── dashboard/
    │   ├── DashboardScreen.kt      # Gauges + tarjetas numéricas + estado de conexión
    │   └── GaugeCard.kt            # Medidor circular reutilizable con Compose Canvas
    └── diagnostics/
        └── DiagnosticsScreen.kt    # Lista DTC, Leer códigos, Borrar códigos con confirmación
```

## 3. Protocolo ELM327 y Parsing

### Secuencia de inicialización
1. `ATZ` (timeout `5s`) — reinicio del adaptador.
2. `ATE0` (timeout `3s`) — desactivar eco.
3. `ATL0` (timeout `3s`) — sin saltos de línea extra.
4. `ATS0` (timeout `3s`) — sin espacios en respuestas hex (tolerando igualmente adaptadores que los mantengan).
5. `ATH0` (timeout `3s`) — ocultar headers.
6. `ATSP0` (timeout `5s`) — autodetección de protocolo OBD-II.

### PIDs y comandos soportados
| Lectura | Comando | Fórmula | Unidad |
|---|---|---|---|
| RPM motor | `010C` | `((A * 256) + B) / 4` | `RPM` |
| Velocidad vehículo | `010D` | `A` | `km/h` |
| Temp. refrigerante | `0105` | `A - 40` | `°C` |
| Carga calculada | `0104` | `(A * 100) / 255` | `%` |
| Posición acelerador | `0111` | `(A * 100) / 255` | `%` |
| Temp. aire admisión | `010F` | `A - 40` | `°C` |
| Presión múltiple (MAP) | `010B` | `A` | `kPa` |
| Voltaje batería | `ATRV` | parse decimal (ej. `13.8V`) | `V` |
| Leer DTC | `03` | pares de 2 bytes → `P/C/B/U` + 4 hex | lista |
| Borrar DTC | `04` | espera `44` u `OK` | éxito/error |

### Normalización y resiliencia
- Cada lectura/comando pasa por un `Mutex` en `Elm327Client` para garantizar acceso secuencial estricto al stream ELM327.
- Se limpia la respuesta eliminando eco, `>`, espacios, `\r`, `\n` y líneas `SEARCHING...`.
- Respuestas `NO DATA`, `STOPPED` o `?` en un PID individual devuelven `null` para mostrar `--` en UI sin interrumpir el polling.
- Respuestas `UNABLE TO CONNECT`, `CAN ERROR` o excepciones de `IOException` transicionan el estado a `Error` y cierran el socket limpiamente.
- El polling solo corre mientras el usuario está conectado (pausándose automáticamente al leer/borrar DTCs gracias al `Mutex`).

### UUID SPP Bluetooth
- Estándar SPP: `00001101-0000-1000-8000-00805F9B34FB`.
- Lectura bloqueante hasta encontrar el delimitador `>` del ELM327, respetando timeout configurable y cancelación de coroutines.

## 4. Navegación y UX

Se reutiliza `material3-adaptive-navigation-suite` ya configurado en Gradle con 3 destinos principales:
1. **Conexión**: permisos Bluetooth, estado del adaptador del teléfono, lista de dispositivos emparejados (con insignia sugerida para `"handa"`), botón **Conectar** y botón **Probar en Modo Demo**. Al conectar correctamente, navega automáticamente a **Tablero**.
2. **Tablero**: barra superior con estado (`Conectado: handa` o `MODO DEMO`) y botón **Desconectar**; relojes circulares de RPM y Velocidad; grilla de 2 columnas con las 6 tarjetas numéricas restantes.
3. **Diagnóstico**: botón **Leer códigos**, lista de DTCs con descripción en español (o estado "Sin códigos de falla") y botón **Borrar códigos** que abre un `AlertDialog` advirtiendo que debe hacerse con el contacto puesto y el motor apagado.

### Tema oscuro automotriz
- Fondo principal grafito oscuro (`#0B0F14`), superficies elevadas (`#141B24`).
- Acento principal cian eléctrico (`#22D3EE`), advertencia ámbar (`#F59E0B`), zona roja/error (`#EF4444`), éxito verde (`#10B981`).

## 5. Permisos Android

En `AndroidManifest.xml`:
- `android.permission.BLUETOOTH` (`android:maxSdkVersion="30"`)
- `android.permission.BLUETOOTH_ADMIN` (`android:maxSdkVersion="30"`)
- `android.permission.BLUETOOTH_CONNECT` (API 31+)
- `android.permission.BLUETOOTH_SCAN` (`android:usesPermissionFlags="neverForLocation"`, reservado para compatibilidad sin solicitar ubicación)

El usuario siempre puede acceder al **Modo Demo** incluso sin conceder permisos Bluetooth ni tener Bluetooth activado.

## 6. Estrategia de Testing

Tests unitarios puros en JVM (`app/src/test/java/com/example/obdhanda/`):
- `ObdParserTest`: fórmulas de todos los PIDs, voltaje `ATRV`, respuestas con ruido (`SEARCHING...`, espacios, eco), `NO DATA` y decodificación de DTCs (`P`, `C`, `B`, `U`), incluyendo tramas múltiples y relleno `0000`.
- `Elm327ClientTest`: secuencia de inicialización, polling con PIDs faltantes, lectura/borrado de DTC y manejo de errores usando un `FakeObdTransport`.
- `SimulatedObdTransportTest`: rangos válidos de lecturas, presencia de DTCs iniciales y limpieza al ejecutar `04`.

Compilación y verificación:
- `./gradlew testDebugUnitTest assembleDebug`

## 7. Próximo Paso

Revisar esta especificación y, una vez aprobada, pasar a la planificación e implementación detallada del MVP.
