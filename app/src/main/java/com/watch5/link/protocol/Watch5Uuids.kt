package com.watch5.link.protocol

import java.util.UUID

/**
 * Verified BLE GATT UUIDs extracted from com.realme.link v5.8.811.2814
 * (split_vendorIdoBand.apk / VeryFit / IDO stack for Realme Watch 5 RMW2501).
 */
object Watch5Uuids {
    val SERVICE_VERYFIT: UUID = UUID.fromString("00000af0-0000-1000-8000-00805f9b34fb")

    // Normal command channel (V2 20-byte & short V3 frames <= 50B)
    val CHAR_NORMAL_WRITE: UUID = UUID.fromString("00000af6-0000-1000-8000-00805f9b34fb")
    val CHAR_NORMAL_NOTIFY: UUID = UUID.fromString("00000af7-0000-1000-8000-00805f9b34fb")

    // Bulk / Health V3 channel
    val CHAR_HEALTH_WRITE: UUID = UUID.fromString("00000af1-0000-1000-8000-00805f9b34fb")
    val CHAR_HEALTH_NOTIFY: UUID = UUID.fromString("00000af2-0000-1000-8000-00805f9b34fb")

    // Standard BLE Battery & CCCD
    val SERVICE_BATTERY: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    val CHAR_BATTERY_LEVEL: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}
