# Findly — Multi-Technology Android Device Finder

Findly is a privacy-first, multi-technology Android device-finding ecosystem designed to help users locate misplaced Android phones inside their homes and outdoors.

## Architecture Overview

Findly supports two cooperative roles (or both simultaneously):
- **Finder**: Discovers paired devices, monitors filtered BLE RSSI & trends, connects over local Wi-Fi/Nearby, views last-known location, and sends authenticated Play Sound requests.
- **Device**: Advertises its authenticated discovery identity over BLE, local Wi-Fi NSD/TCP, and Nearby Connections; shares telemetry (battery, connectivity, location) only when explicitly enabled; and responds to authorized sound requests while respecting Do Not Disturb.

### Package Structure (`app/src/main/java/com/findly/app/`)
- `designsystem/` — `FindlyTheme`, `FindlyThemeCatalog` (6 Light/Dark palettes), `FindlyTypography` (bundled OFL `DM Sans` & `DM Mono`), and reusable `CleanCard`, `OverlineLabel`, `StatusPill`, `PrimaryButton`, `SecondaryButton`, `FindlyPageHeader`.
- `security/` — `FindlyCrypto` (`AndroidKeyStore` + `EncryptedSharedPreferences`, `SecureRandom` 256-bit expiring QR pairing tokens, HMAC-SHA256 signed `FindlyPacket`s).
- `data/` — Room database (`FindlyDatabase`, `FindlyDao`, `PairedDeviceEntity`, `DiscoveryEventEntity`, `LocationRecordEntity`, `ConnectionTimelineEntity`) and `FindlyPreferences` (`DataStore`).
- `services/` — `DeviceDiscoveryEngine`, `FindlyForegroundService`, `LocationSyncWorker` (`WorkManager`), `FindlyCompanionService`, `FindlyWidgetProvider`, `FindlyTileService`.
- `features/` — Modular discovery managers (`bluetooth/`, `wifi/`, `uwb/`, `discovery/`, `location/`, `compatibility/`) and all 18 Jetpack Compose screens.

---

## Implemented Technologies & Hardware Requirements

| Technology | Implementation | Hardware / OS Requirement | Background Support |
|---|---|---|---|
| **Bluetooth LE** | `BleDiscoveryManager` + `SignalFilter` (7-sample median + EMA + linear trend) + GATT | BLE hardware (`FEATURE_BLUETOOTH_LE`) | Limited by Android OS; active sharing uses foreground service |
| **Bluetooth Classic** | `BluetoothClassicManager` (bonded state inspection) | `FEATURE_BLUETOOTH` | State check only |
| **Wi-Fi Local (NSD/TCP)** | `WifiLocalNetworkManager` (`_findly._tcp.` + HMAC-SHA256 TCP) | Wi-Fi on same LAN | Requires foreground sharing service on Device |
| **Wi-Fi Direct** | `WifiAdvancedManagers` (`WifiP2pManager`) | `FEATURE_WIFI_DIRECT` | Foreground discovery |
| **Wi-Fi Aware (NAN)** | `WifiAdvancedManagers` (`WifiAwareManager`) | API 26+ & `FEATURE_WIFI_AWARE` | Foreground discovery |
| **Wi-Fi RTT (802.11mc)** | `WifiAdvancedManagers` (`WifiRttManager`) | API 28+, `FEATURE_WIFI_RTT`, and 802.11mc AP | Foreground ranging |
| **Ultra-Wideband (UWB)** | `UwbDiscoveryManager` (`androidx.core.uwb`) | API 31+ & `android.hardware.uwb` on both phones | Foreground ranging |
| **Nearby Connections** | `NearbyDiscoveryManager` (`Strategy.P2P_CLUSTER`) | Google Play Services | Foreground discovery / advertising |
| **GPS / GNSS** | `LocationSyncManager` (`FusedLocationProviderClient`) | Location permission | Periodic via `WorkManager` (15–60m) |
| **Sensors** | `SensorGuidanceManager` (`TYPE_ROTATION_VECTOR`) | Rotation/Magnetometer | Foreground UI stabilization |
| **Acoustic Finding** | `AcousticFinderManager` (respects DND & Silent mode) | Audio output | Triggered when Device reachable |

---

## Required Permissions
- **Bluetooth**: `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT` (API 31+), or `BLUETOOTH` / `BLUETOOTH_ADMIN` (API ≤ 30).
- **Wi-Fi & Nearby**: `NEARBY_WIFI_DEVICES` (API 33+), `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `ACCESS_NETWORK_STATE`, `INTERNET`.
- **Location**: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` (and `ACCESS_BACKGROUND_LOCATION` if background location sync is desired).
- **UWB**: `UWB_RANGING` (API 31+).
- **Camera & Notifications**: `CAMERA` (QR pairing), `POST_NOTIFICATIONS` (API 33+).

---

## Build & Test Instructions

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

The debug APK is output to:
`app/build/outputs/apk/debug/app-debug.apk`
