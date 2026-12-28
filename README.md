# OBDhanda

Aplicación Android nativa (Kotlin + Jetpack Compose) para conectarse a escáneres automotrices **OBD-II Bluetooth Clásico (SPP / ELM327)** y visualizar datos del motor en tiempo real junto con diagnóstico básico de códigos de falla (DTC).

Pensada especialmente para **estéreos Android apaisados** (como unidades Q9 / Android modificados) además de teléfonos: interfaz oscura de alto contraste, pantalla completa inmersiva en horizontal y menú lateral deslizable (`ModalNavigationDrawer`) sin barra inferior.

## Características principales

- **Tablero en vivo optimizado para apaisado:**
  - En orientación horizontal usa **pantalla completa inmersiva** y aprovecha toda la pantalla sin scroll: 3 relojes circulares dinámicos (**RPM**, **Velocidad**, **Temperatura del motor**) + franja inferior con 5 métricas (**Batería**, **Carga**, **Acelerador**, **Admisión**, **MAP**).
  - En orientación vertical distribuye los mismos medidores y tarjetas en un layout desplazable.
  - Mantiene la pantalla encendida (`FLAG_KEEP_SCREEN_ON`) mientras la sesión OBD está activa.
- **Conexión Bluetooth Clásico (SPP/RFCOMM) resiliente:**
  - Múltiples estrategias de conexión (`SPP secure` → `SPP insecure` → `RFCOMM ch1`) y cancelación segura de intentos en curso.
  - Inicialización ELM327 con reintento de `ATZ` y respaldo con `ATI`.
  - Polling tolerante a timeouts individuales de PID (si un comando se demora o no responde, conserva el último valor válido sin cortar la conexión; solo corta si cae el socket o hay 5 timeouts consecutivos).
- **Adaptada para estéreos Android modificados (sin Ajustes > Bluetooth):**
  - Búsqueda (`startDiscovery`) y emparejamiento (`createBond`) de dispositivos Bluetooth directamente dentro de la app.
  - Acceso directo **Ajustes BT** que intenta abrir la configuración nativa de Bluetooth oculta del sistema (con fallback seguro si el firmware la eliminó).
- **Diagnóstico de fallas (DTC):**
  - Lectura de códigos almacenados (**Modo 03**) con descripciones en español para códigos comunes y categoría por prefijo (`P`, `C`, `B`, `U`).
  - Borrado de códigos (**Modo 04**) protegido con diálogo de confirmación.
- **Modo Demo integrado:** probá el tablero y el diagnóstico simulado sin necesidad de conectar el vehículo.

## Lecturas y comandos soportados

| Lectura | Comando | Unidad |
| :--- | :--- | :--- |
| RPM del motor | `010C` | `rpm` |
| Velocidad del vehículo | `010D` | `km/h` |
| Temperatura de refrigerante | `0105` | `°C` |
| Carga calculada del motor | `0104` | `%` |
| Posición del acelerador | `0111` | `%` |
| Temperatura de aire de admisión | `010F` | `°C` |
| Presión absoluta del múltiple (MAP) | `010B` | `kPa` |
| Voltaje de batería | `ATRV` | `V` |
| Leer códigos de falla (DTC) | `03` | lista DTC |
| Borrar códigos de falla (DTC) | `04` | confirmación |

## Stack técnico

- **Lenguaje:** Kotlin
- **UI:** Jetpack Compose + Material 3 (tema oscuro automotriz)
- **Arquitectura:** MVVM con `StateFlow` y Kotlin Coroutines
- **Protocolo OBD:** cliente ELM327 propio en Kotlin puro (sin librerías OBD externas)
- **Requisitos Android:** `minSdk = 29` (Android 10) | `targetSdk = 37`

## Estructura del proyecto

```text
app/src/main/java/com/example/obdhanda/
├── MainActivity.kt              # Drawer lateral, permisos BT y pantalla inmersiva en apaisado
├── data/
│   └── ObdRepository.kt         # Orquesta conexión, polling, descubrimiento y emparejamiento BT
├── obd/
│   ├── model/                   # Estados de conexión, dashboard, DTC y dispositivos
│   ├── protocol/                # Elm327Client, ObdParser, ObdPid, DtcCatalog, ObdTransport
│   └── transport/               # BluetoothSppTransport (RFCOMM) y SimulatedObdTransport (Demo)
└── ui/
    ├── MainViewModel.kt         # Estado unificado y acciones de UI
    ├── connection/              # Conexión, búsqueda/emparejamiento BT y acceso a Modo Demo
    ├── dashboard/               # Tablero en vivo (apaisado pantalla completa + vertical) y GaugeCard
    ├── diagnostics/             # Lectura y borrado de códigos DTC
    └── theme/                   # Paleta oscura automotriz
```

## Compilar y ejecutar tests

```bash
# Ejecutar tests unitarios y compilar el APK debug
./gradlew testDebugUnitTest assembleDebug
```

El APK debug se genera en:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Permisos

- **Android 12+ (API 31+):** `BLUETOOTH_CONNECT` y `BLUETOOTH_SCAN` (`neverForLocation`).
- **Android 10–11 (API 29–30):** `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` y `ACCESS_COARSE_LOCATION` (requeridos por Android para descubrir dispositivos Bluetooth clásicos).

El **Modo Demo** funciona sin conceder permisos ni activar Bluetooth.

## Notas para estéreos Android (Q9 y similares)

- Algunos firmwares ocultaron `Ajustes > Bluetooth`. Podés intentar abrirlo con el botón **Ajustes BT** o usar **Buscar dispositivos** dentro de la app (PIN habitual de escáneres ELM327: `1234` o `0000`).
- Si el escáner es un clon económico y tarda en responder al inicializar, la app reintenta `ATZ` y hace fallback a `ATI` automáticamente.
- En estéreos donde el chip Bluetooth está gestionado únicamente por el MCU del fabricante y no por el stack estándar de Android, el descubrimiento o las conexiones SPP pueden quedar restringidas por el firmware.

## Aviso de uso

- Borrá códigos de falla (**Modo 04**) únicamente con el contacto puesto y el **motor apagado**.
- No interactúes con la pantalla ni operes la app mientras conducís.
