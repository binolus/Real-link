# Realme Watch 5 (`RMW2501`) BLE Protocol Specification

> Derived from static reverse engineering (REA) of `com.realme.link` v5.8.811.2814 (`split_vendorIdoBand.apk` + `libVeryFitMulti.so`).

## 1. Identified Vendor Module
- **Device:** Realme Watch 5 (`RMW2501`)
- **Vendor Stack:** IDO / VeryFit (`split_vendorIdoBand.apk`, `split_vendorIdoBand.config.arm64_v8a.apk`)
- **Native Engine in Official App:** `libVeryFitMulti.so` (6,372 exported symbols; `com.veryfit.multi.nativeprotocol.Protocol`)
- **Note on `libAesJni.so`:** Used exclusively for Realtek DFU OTA (`com.realsil.sdk.dfu.utils.AesJni`), not for regular BLE health/notification traffic.

## 2. BLE GATT Profile

### Primary VeryFit / IDO Service
- **Service UUID:** `00000af0-0000-1000-8000-00805f9b34fb` (`0x0AF0`)

| Characteristic UUID | Short | Direction | Purpose |
|---|---|---|---|
| `00000af6-0000-1000-8000-00805f9b34fb` | `0x0AF6` | Write | Normal commands (V2 20-byte & short V3 commands <= 50B) |
| `00000af7-0000-1000-8000-00805f9b34fb` | `0x0AF7` | Notify | Normal command responses & watch events |
| `00000af1-0000-1000-8000-00805f9b34fb` | `0x0AF1` | Write | Bulk / V3 health data sync & multi-packet commands |
| `00000af2-0000-1000-8000-00805f9b34fb` | `0x0AF2` | Notify | Bulk / V3 health data stream responses |
| `00000af4-0000-1000-8000-00805f9b34fb` | `0x0AF4` | Aux | Auxiliary vendor characteristic |

### Standard BLE Services
- **Battery Service:** `0000180f-0000-1000-8000-00805f9b34fb` -> Battery Level `00002a19-...`
- **Device Information:** `0000180a-0000-1000-8000-00805f9b34fb`
- **CCCD Descriptor:** `00002902-0000-1000-8000-00805f9b34fb`

## 3. Packet Framing

### Protocol V2 (Fixed 20-byte frames on `0x0AF6` / `0x0AF7`)
```text
[ Cmd (1B) ] [ Key (1B) ] [ Payload (0..18B, zero-padded to 20B) ]
```
- **Bind / Auth (`0x04`):**
  - `0x04 0x01`: Bind request / confirm
  - `0x04 0x02`: Unbind
  - `0x04 0x03`: Encrypted auth / auth code verification
- **Device Info & Config (`0x02`, `0x03`):**
  - `0x02 0x01`: Get device info (device ID, firmware version, battery, bind state)
  - `0x02 0x02`: Get function table
  - `0x02 0x04`: Get MAC address
  - `0x02 0x09`: Get live data (current steps, calories, distance, active time)
  - `0x03 0x01`: Set time (`year u16 LE, month, day, hour, minute, second, weekday`)
  - `0x03 0x02`: Set alarm
  - `0x03 0x03`: Set daily step/calorie/distance goals
  - `0x03 0x10`: Set user profile (height, weight, gender, birth year/month/day)
- **Control & Notifications (`0x05`, `0x06`, `0x07`):**
  - `0x05`: App notification push (`notice_app_evt` / `notice_250byte`)
  - `0x06`: Music control / Find phone / Camera trigger
  - `0x07`: Watch-to-phone events (find phone, music next/prev/play/pause)

### Protocol V3 (Chunked frames on `0x0AF1` / `0x0AF2` or `0x0AF6` / `0x0AF7`)
```text
[ 0x33 ] [ 0xDA 0xAD 0xDA 0xAD ] [ Length (u16 LE) ] [ Cmd (u16 LE) ] [ Seq (u16 LE) ] [ Payload... ] [ CRC16-CCITT (u16 LE) ]
```
- **CRC16-CCITT:** Polynomial `0x1021`, Init `0xFFFF`, computed over bytes `[1 .. len-2)` (excluding leading `0x33` and trailing 2-byte CRC).
- **Health Data Sync Flow:**
  1. Request available health counts/offsets (`cmd = 0x05`)
  2. Pull V3 health records (`cmd = 0x04`) by data type:
     - `PROTOCOL_V3_HEALTH_DATA_TYPE_SPORT` (steps, calories, distance)
     - `PROTOCOL_V3_HEALTH_CMD_TYPE_HR` (heart rate)
     - `PROTOCOL_V3_HEALTH_DATA_TYPE_SLEEP` (sleep stages: awake, light, deep, REM)
     - `PROTOCOL_V3_HEALTH_DATA_TYPE_SPO2` (blood oxygen saturation)
     - `PROTOCOL_V3_HEALTH_DATA_TYPE_PRESSURE` (stress)
     - `PROTOCOL_V3_HEALTH_DATA_TYPE_ACTIVITY` (workouts)
     - `PROTOCOL_V3_HEALTH_DATA_TYPE_GPS` / `GPS2` (workout GPS track points)

## 4. Mapping to Google Health Connect (`androidx.health.connect`)

| Watch 5 Metric | Health Connect Record Type |
|---|---|
| Steps (daily/interval) | `StepsRecord` |
| Calories burned | `TotalCaloriesBurnedRecord` / `ActiveCaloriesBurnedRecord` |
| Distance | `DistanceRecord` |
| Heart Rate (bpm) | `HeartRateRecord` |
| Sleep stages | `SleepSessionRecord` (with `Stage` entries) |
| Blood Oxygen (SpO2 %) | `OxygenSaturationRecord` |
| Workouts + GPS | `ExerciseSessionRecord` + `ExerciseRoute` |
