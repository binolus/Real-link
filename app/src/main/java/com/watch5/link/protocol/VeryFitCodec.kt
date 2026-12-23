package com.watch5.link.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.ZonedDateTime

/**
 * Pure Kotlin encoder/decoder for VeryFit / IDO Protocol V2 (20-byte fixed frames)
 * and Protocol V3 (0x33 0xDA 0xAD 0xDA 0xAD framed packets with CRC16-CCITT).
 */
object VeryFitCodec {
    const val V2_FRAME_SIZE = 20
    const val REALME_XOR_MASK: Byte = 0x57
    const val V3_MAGIC: Byte = 0x33

    fun applyXorMask(data: ByteArray, mask: Byte = REALME_XOR_MASK): ByteArray =
        ByteArray(data.size) { i -> (data[i].toInt() xor mask.toInt()).toByte() }
    val V3_PREAMBLE: ByteArray = byteArrayOf(
        0xDA.toByte(), 0xAD.toByte(), 0xDA.toByte(), 0xAD.toByte()
    )

    // V2 Command IDs
    const val CMD_GET_INFO: Byte = 0x02
    const val CMD_SET_CONFIG: Byte = 0x03
    const val CMD_BIND: Byte = 0x04
    const val CMD_NOTICE: Byte = 0x05
    const val CMD_CONTROL: Byte = 0x06

    // V3 Command IDs (verified from libVeryFitMulti.so)
    const val V3_CMD_HEALTH_SYNC: Int = 0x0004
    const val V3_CMD_HEALTH_SIZES: Int = 0x0005
    const val V3_CMD_NOTICE_MSG: Int = 0x000B

    // V3 Health Data Types (verified against IDO / VeryFit V3)
    const val V3_HEALTH_SPO2: Byte = 0x01
    const val V3_HEALTH_STRESS: Byte = 0x02
    const val V3_HEALTH_HR: Byte = 0x03
    const val V3_HEALTH_ACTIVITY: Byte = 0x04
    const val V3_HEALTH_GPS: Byte = 0x06
    const val V3_HEALTH_SLEEP: Byte = 0x07
    const val V3_HEALTH_SPORT: Byte = 0x08

    fun buildV2Frame(cmd: Byte, key: Byte, payload: ByteArray = ByteArray(0)): ByteArray {
        val frame = ByteArray(V2_FRAME_SIZE)
        frame[0] = cmd
        frame[1] = key
        val copyLen = minOf(payload.size, V2_FRAME_SIZE - 2)
        System.arraycopy(payload, 0, frame, 2, copyLen)
        return frame
    }

    const val V3_VERSION: Byte = 0x01

    fun buildV3Frame(cmd: Int, seq: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        // Verified live on Realme Watch 5:
        // [0x33] [DA AD DA AD] [0x01] [len:2 LE] [cmd:2 LE] [seq:2 LE] [payload] [crc16:2 LE]
        val totalLen = 1 + 4 + 1 + 2 + 2 + 2 + payload.size + 2
        val bodyLengthField = totalLen - 3 // excludes leading 0x33 and trailing 2-byte CRC
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(V3_MAGIC)
        buf.put(V3_PREAMBLE)
        buf.put(V3_VERSION)
        buf.putShort(bodyLengthField.toShort())
        buf.putShort(cmd.toShort())
        buf.putShort(seq.toShort())
        buf.put(payload)
        val arr = buf.array()
        val crc = VeryFitCrc16.compute(arr, start = 1, endExclusive = totalLen - 2)
        arr[totalLen - 2] = (crc and 0xFF).toByte()
        arr[totalLen - 1] = ((crc ushr 8) and 0xFF).toByte()
        return arr
    }

    data class V3Frame(
        val cmd: Int,
        val seq: Int,
        val payload: ByteArray,
        val crcValid: Boolean
    )

    fun isV3HeaderStart(decoded: ByteArray): Boolean {
        if (decoded.size < 12) return false
        if (decoded[0] != V3_MAGIC || decoded[5] != V3_VERSION) return false
        for (i in 0 until 4) {
            if (decoded[1 + i] != V3_PREAMBLE[i]) return false
        }
        return true
    }

    fun expectedV3TotalLength(decodedHeader: ByteArray): Int? {
        if (!isV3HeaderStart(decodedHeader)) return null
        val lenField = (decodedHeader[6].toInt() and 0xFF) or ((decodedHeader[7].toInt() and 0xFF) shl 8)
        return lenField + 3
    }

    fun parseV3Frame(raw: ByteArray): V3Frame? {
        if (raw.size < 14 || !isV3HeaderStart(raw)) return null
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(6)
        val lenField = buf.short.toInt() and 0xFFFF
        val expectedTotal = lenField + 3
        if (raw.size < expectedTotal) return null
        val cmd = buf.short.toInt() and 0xFFFF
        val seq = buf.short.toInt() and 0xFFFF
        val payloadLen = expectedTotal - 14
        val payload = ByteArray(payloadLen)
        buf.get(payload)
        val receivedCrc = buf.short.toInt() and 0xFFFF
        val computedCrc = VeryFitCrc16.compute(raw, start = 1, endExclusive = expectedTotal - 2)
        return V3Frame(cmd = cmd, seq = seq, payload = payload, crcValid = receivedCrc == computedCrc)
    }

    // --- High-level Watch 5 commands ---

    fun getDeviceInfo(): ByteArray = buildV2Frame(CMD_GET_INFO, 0x01)

    fun getLiveData(): ByteArray = buildV2Frame(CMD_GET_INFO, 0xA0.toByte(), byteArrayOf(0x01))

    fun requestBind(osType: Byte = 0x01, version: Byte = 0x01): ByteArray =
        buildV2Frame(CMD_BIND, 0x01, byteArrayOf(0xF1.toByte(), osType, version))

    fun requestUnbind(): ByteArray = buildV2Frame(CMD_BIND, 0x02)

    fun setTime(now: ZonedDateTime = ZonedDateTime.now()): ByteArray {
        val year = now.year
        val payload = byteArrayOf(
            (year and 0xFF).toByte(),
            ((year ushr 8) and 0xFF).toByte(),
            now.monthValue.toByte(),
            now.dayOfMonth.toByte(),
            now.hour.toByte(),
            now.minute.toByte(),
            now.second.toByte(),
            (now.dayOfWeek.value - 1).toByte() // 0 = Monday .. 6 = Sunday
        )
        return buildV2Frame(CMD_SET_CONFIG, 0x01, payload)
    }

    fun setStepGoal(steps: Int): ByteArray {
        val clamped = steps.coerceIn(1000, 100000)
        val payload = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
            .put(0x00) // goal type: steps
            .putInt(clamped)
            .array()
        return buildV2Frame(CMD_SET_CONFIG, 0x03, payload)
    }

    fun setUserProfile(profile: UserProfile): ByteArray {
        val weight100 = (profile.weightKg.coerceIn(20, 250) * 100)
        val payload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .put(profile.heightCm.coerceIn(100, 230).toByte())
            .putShort(weight100.toShort())
            .put(if (profile.genderMale) 0x01 else 0x02)
            .putShort(profile.birthYear.coerceIn(1920, 2025).toShort())
            .put(profile.birthMonth.coerceIn(1, 12).toByte())
            .put(profile.birthDay.coerceIn(1, 31).toByte())
            .array()
        return buildV2Frame(CMD_SET_CONFIG, 0x10, payload)
    }

    fun setAlarm(alarm: WatchAlarm): ByteArray {
        val status: Byte = if (alarm.enabled) 0x55 else 0xAA.toByte()
        val payload = byteArrayOf(
            alarm.id.toByte(),
            status,
            0x01, // type: general
            alarm.hour.toByte(),
            alarm.minute.toByte(),
            alarm.repeatDaysMask.toByte(),
            0x00 // snooze off
        )
        return buildV2Frame(CMD_SET_CONFIG, 0x02, payload)
    }

    /**
     * Verified from libVeryFitMulti.so (0x16c400 / 0x16c428):
     * VBUS_EVT_APP_APP_TO_BLE_FIND_DEVICE_START (0x1F8) -> [0x06, 0x04, 0x00]
     * VBUS_EVT_APP_APP_TO_BLE_FIND_DEVICE_STOP  (0x1F9) -> [0x06, 0x04, 0x01]
     */
    fun findWatch(start: Boolean = true): ByteArray =
        buildV2Frame(CMD_CONTROL, 0x04, byteArrayOf(if (start) 0x00 else 0x01))

    fun setWeather(tempC: Int, maxC: Int, minC: Int, weatherType: Byte): ByteArray {
        val payload = byteArrayOf(
            weatherType,
            (tempC + 100).coerceIn(0, 255).toByte(),
            (maxC + 100).coerceIn(0, 255).toByte(),
            (minC + 100).coerceIn(0, 255).toByte(),
            0x00 // humidity placeholder
        )
        return buildV2Frame(CMD_SET_CONFIG, 0x22, payload)
    }

    fun setDoNotDisturb(enabled: Boolean, startHour: Int, endHour: Int): ByteArray {
        val payload = byteArrayOf(
            if (enabled) 0xAA.toByte() else 0x55,
            startHour.coerceIn(0, 23).toByte(),
            0x00,
            endHour.coerceIn(0, 23).toByte(),
            0x00
        )
        return buildV2Frame(CMD_SET_CONFIG, 0x29, payload)
    }

    fun setRaiseToWake(enabled: Boolean): ByteArray =
        buildV2Frame(CMD_SET_CONFIG, 0x28, byteArrayOf(if (enabled) 0xAA.toByte() else 0x55, 0x03))

    fun setSedentaryReminder(enabled: Boolean, intervalMin: Int): ByteArray =
        buildV2Frame(
            CMD_SET_CONFIG,
            0x20,
            byteArrayOf(
                0x09, 0x00, // 09:00 start
                0x15, 0x00, // 21:00 end
                intervalMin.coerceIn(15, 180).toByte(),
                0x00,
                if (enabled) 0x7F else 0x00 // all days or off
            )
        )

    fun setDrinkWaterReminder(enabled: Boolean, intervalMin: Int): ByteArray =
        buildV2Frame(
            CMD_SET_CONFIG,
            0x36,
            byteArrayOf(
                if (enabled) 0xAA.toByte() else 0x55,
                0x08, 0x00, // 08:00 start
                0x15, 0x00, // 21:00 end
                intervalMin.coerceIn(15, 240).toByte(),
                0x7F
            )
        )

    /**
     * V3 Notice Message (cmd = 0x000B), verified from libVeryFitMulti.so
     * `protocol_v3_notice_message_send` (0x1af6bc) + `pd_buff_pack_append` (0x1ae7f4).
     *
     * Header (7 bytes):
     *   [0] = 0x01 (version)
     *   [1] = flags (0x00)
     *   [2] = has_contact (0/1)
     *   [3] = has_phone (0/1)
     *   [4] = has_data (0/1)
     *   [5..6] = evt_type (u16 LE)
     * Followed by each present field packed as: [0x01] [len:4 LE] [utf8 bytes].
     */
    fun buildV3NoticeMessage(
        evtType: Int,
        contact: String,
        body: String,
        phone: String = "",
        seq: Int = 1
    ): ByteArray {
        val contactBytes = contact.trim().take(48).toByteArray(Charsets.UTF_8)
        val phoneBytes = phone.trim().take(24).toByteArray(Charsets.UTF_8)
        val bodyBytes = body.trim().take(128).toByteArray(Charsets.UTF_8)

        val out = java.io.ByteArrayOutputStream()
        // 7-byte V3 notice header
        out.write(0x01) // version
        out.write(0x00) // flags
        out.write(if (contactBytes.isNotEmpty()) 0x01 else 0x00)
        out.write(if (phoneBytes.isNotEmpty()) 0x01 else 0x00)
        out.write(if (bodyBytes.isNotEmpty()) 0x01 else 0x00)
        out.write(evtType and 0xFF)
        out.write((evtType ushr 8) and 0xFF)

        fun appendPacked(bytes: ByteArray) {
            if (bytes.isEmpty()) return
            out.write(0x01)
            val len = bytes.size
            out.write(len and 0xFF)
            out.write((len ushr 8) and 0xFF)
            out.write((len ushr 16) and 0xFF)
            out.write((len ushr 24) and 0xFF)
            out.write(bytes)
        }

        appendPacked(contactBytes)
        appendPacked(phoneBytes)
        appendPacked(bodyBytes)

        return buildV3Frame(V3_CMD_NOTICE_MSG, seq, out.toByteArray())
    }

    /**
     * Splits a complete V3 frame into BLE GATT write chunks fitting within [maxChunkSize].
     * First chunk is written as-is (starts with 0x33); each continuation chunk is prefixed with 0x33.
     */
    fun splitV3ForMtu(v3Frame: ByteArray, maxChunkSize: Int = 200): List<ByteArray> {
        val limit = maxChunkSize.coerceAtLeast(20)
        if (v3Frame.size <= limit) return listOf(v3Frame)
        val chunks = mutableListOf<ByteArray>()
        chunks.add(v3Frame.copyOfRange(0, limit))
        var offset = limit
        val contPayloadMax = limit - 1
        while (offset < v3Frame.size) {
            val end = minOf(offset + contPayloadMax, v3Frame.size)
            val chunk = ByteArray(1 + (end - offset))
            chunk[0] = V3_MAGIC
            System.arraycopy(v3Frame, offset, chunk, 1, end - offset)
            chunks.add(chunk)
            offset = end
        }
        return chunks
    }

    fun buildNotificationFrames(appType: Byte, title: String, body: String): List<ByteArray> {
        val titleBytes = title.take(24).toByteArray(Charsets.UTF_8)
        val bodyBytes = body.take(80).toByteArray(Charsets.UTF_8)
        val combined = titleBytes + bodyBytes
        val maxChunk = 16
        val dataPacketCount = maxOf(1, (combined.size + maxChunk - 1) / maxChunk)
        val totalPackets = 1 + dataPacketCount // includes header packet #1
        val frames = mutableListOf<ByteArray>()

        // IDO/VeryFit V2 05 03 header:
        // [0]=0x05 [1]=0x03 [2]=totalPackets [3]=0x01 [4]=appType [5]=contactLen [6]=phoneLen(0) [7]=dataLen
        val headerPayload = byteArrayOf(
            totalPackets.toByte(),
            0x01,
            appType,
            titleBytes.size.toByte(),
            0x00,
            bodyBytes.size.toByte()
        )
        frames.add(buildV2Frame(CMD_NOTICE, 0x03, headerPayload))

        var offset = 0
        var seq = 2
        while (offset < combined.size) {
            val end = minOf(offset + maxChunk, combined.size)
            val chunk = combined.copyOfRange(offset, end)
            val pkt = ByteArray(2 + chunk.size)
            pkt[0] = totalPackets.toByte()
            pkt[1] = seq.toByte()
            System.arraycopy(chunk, 0, pkt, 2, chunk.size)
            frames.add(buildV2Frame(CMD_NOTICE, 0x03, pkt))
            offset = end
            seq++
        }
        return frames
    }

    fun buildV3HealthSizesRequest(seq: Int = 1): ByteArray =
        buildV3Frame(V3_CMD_HEALTH_SIZES, seq, byteArrayOf(0x00))

    fun buildV3HealthSyncRequest(dataType: Byte, seq: Int = 2, operate: Byte = 0x00): ByteArray =
        buildV3Frame(
            V3_CMD_HEALTH_SYNC,
            seq,
            byteArrayOf(operate, dataType, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        )

    // --- V3 Health Payload Parsers (calibrated against live Realme Watch 5 captures) ---

    data class V3SportSummary(
        val steps: Int,
        val activeMinutes: Int,
        val distanceMeters: Int,
        val caloriesKcal: Int
    )

    data class V3HeartRateSummary(
        val latestBpm: Int,
        val restingBpm: Int?,
        val minBpm: Int,
        val maxBpm: Int,
        val history: List<HeartRatePoint>
    )

    fun parseV3SportPayload(payload: ByteArray): V3SportSummary? {
        // Verified live on Realme Watch 5 (dtype=0x08):
        // offset 22: total steps (u32 LE), offset 26: active time in seconds (u32 LE),
        // offset 30: distance in meters (u32 LE), offset 34: calories kcal (u32 LE)
        if (payload.size < 34 || payload[0] != 0x00.toByte() || payload[1] != V3_HEALTH_SPORT) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val steps = buf.getInt(22).coerceAtLeast(0)
        val activeSeconds = buf.getInt(26).coerceAtLeast(0)
        val distanceMeters = buf.getInt(30).coerceAtLeast(0)
        val caloriesKcal = if (payload.size >= 38) buf.getInt(34).coerceAtLeast(0) else 0
        return V3SportSummary(
            steps = steps,
            activeMinutes = activeSeconds / 60,
            distanceMeters = distanceMeters,
            caloriesKcal = caloriesKcal
        )
    }

    fun parseV3HeartRateDetail(payload: ByteArray): V3HeartRateSummary? {
        if (payload.size < 60 || payload[0] != 0x00.toByte() || payload[1] != V3_HEALTH_HR) return null
        val points = mutableListOf<HeartRatePoint>()
        var elapsedMin = 0
        var i = 57
        while (i + 1 < payload.size) {
            val offset = payload[i].toInt() and 0xFF
            val bpm = payload[i + 1].toInt() and 0xFF
            if (offset == 0xFF) break
            elapsedMin += offset
            if (bpm in 35..220) {
                points.add(HeartRatePoint(minuteOffset = elapsedMin, bpm = bpm))
            }
            i += 2
        }
        val resting = (payload[23].toInt() and 0xFF).takeIf { it in 35..220 }
        if (points.isEmpty()) {
            val fallback = resting ?: return null
            return V3HeartRateSummary(
                latestBpm = fallback,
                restingBpm = resting,
                minBpm = fallback,
                maxBpm = fallback,
                history = listOf(HeartRatePoint(0, fallback))
            )
        }
        return V3HeartRateSummary(
            latestBpm = points.last().bpm,
            restingBpm = resting,
            minBpm = points.minOf { it.bpm },
            maxBpm = points.maxOf { it.bpm },
            history = points
        )
    }

    fun parseV3HeartRatePayload(payload: ByteArray): Int? =
        parseV3HeartRateDetail(payload)?.latestBpm

    data class V3SleepSummary(
        val totalMinutes: Int,
        val deepMinutes: Int,
        val lightMinutes: Int,
        val remMinutes: Int
    )

    fun parseV3SleepPayload(payload: ByteArray): V3SleepSummary? {
        // IDO V3 sleep payload (dtype=0x07):
        // offset 18..19: total sleep minutes (u16 LE) or light/deep/rem at offsets 20..25
        if (payload.size < 26 || payload[0] != 0x00.toByte() || payload[1] != V3_HEALTH_SLEEP) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val total = buf.getShort(18).toInt() and 0xFFFF
        val light = buf.getShort(20).toInt() and 0xFFFF
        val deep = buf.getShort(22).toInt() and 0xFFFF
        val rem = buf.getShort(24).toInt() and 0xFFFF
        val resolvedTotal = if (total in 10..1440) total else (light + deep + rem)
        if (resolvedTotal !in 10..1440) return null
        return V3SleepSummary(
            totalMinutes = resolvedTotal,
            deepMinutes = deep.coerceIn(0, resolvedTotal),
            lightMinutes = light.coerceIn(0, resolvedTotal),
            remMinutes = rem.coerceIn(0, resolvedTotal)
        )
    }

    fun parseV3WorkoutPayload(payload: ByteArray): WorkoutRecord? {
        // IDO V3 Activity payload (dtype=0x04):
        // [0]=0x00 [1]=0x04, [2..3]=year, [4]=month, [5]=day, [6]=hour, [7]=min, [8]=sec
        // [9]=sportType, [14..17]=durationSec (u32 LE), [18..21]=calories (u32 LE),
        // [22..25]=distanceMeters (u32 LE), [26]=avgHr, [27]=maxHr
        if (payload.size < 28 || payload[0] != 0x00.toByte() || payload[1] != V3_HEALTH_ACTIVITY) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val year = (buf.getShort(2).toInt() and 0xFFFF).takeIf { it in 2020..2035 } ?: ZonedDateTime.now().year
        val month = (payload[4].toInt() and 0xFF).coerceIn(1, 12)
        val day = (payload[5].toInt() and 0xFF).coerceIn(1, 31)
        val hour = (payload[6].toInt() and 0xFF).coerceIn(0, 23)
        val minute = (payload[7].toInt() and 0xFF).coerceIn(0, 59)
        val second = (payload[8].toInt() and 0xFF).coerceIn(0, 59)
        val sportType = payload[9].toInt() and 0xFF
        val durationSec = buf.getInt(14).coerceAtLeast(0)
        val calories = buf.getInt(18).coerceAtLeast(0)
        val distanceMeters = buf.getInt(22).coerceAtLeast(0)
        if (durationSec < 30 && distanceMeters < 50) return null
        val avgHr = (payload[26].toInt() and 0xFF).takeIf { it in 35..220 }
        val maxHr = (payload[27].toInt() and 0xFF).takeIf { it in 35..220 }
        val startEpochMs = runCatching {
            ZonedDateTime.of(year, month, day, hour, minute, second, 0, java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
        return WorkoutRecord(
            id = "watch_${startEpochMs}_$sportType",
            startEpochMs = startEpochMs,
            durationSeconds = durationSec,
            sportType = sportType,
            sportLabel = sportTypeLabel(sportType),
            distanceMeters = distanceMeters,
            caloriesKcal = calories,
            avgHeartRateBpm = avgHr,
            maxHeartRateBpm = maxHr
        )
    }

    fun parseV3GpsPayload(payload: ByteArray): List<GpsPoint> {
        // IDO V3 GPS track payload (dtype=0x06):
        // After header (offset 16), pairs of 4-byte LE signed/scaled int32 (lat * 1e6, lon * 1e6)
        if (payload.size < 24 || payload[0] != 0x00.toByte() || payload[1] != V3_HEALTH_GPS) return emptyList()
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val points = mutableListOf<GpsPoint>()
        var i = 16
        while (i + 7 < payload.size) {
            val lonRaw = buf.getInt(i)
            val latRaw = buf.getInt(i + 4)
            val lat = latRaw / 1_000_000.0
            val lon = lonRaw / 1_000_000.0
            if (lat in -90.0..90.0 && lon in -180.0..180.0 && (lat != 0.0 || lon != 0.0)) {
                points.add(GpsPoint(latitude = lat, longitude = lon))
            }
            i += 8
        }
        return points
    }

    fun sportTypeLabel(type: Int): String = when (type) {
        1, 48 -> "Outdoor Walk"
        2, 49 -> "Outdoor Run"
        3, 50 -> "Outdoor Cycling"
        4 -> "Hiking"
        5 -> "Indoor Run"
        6 -> "Indoor Walk"
        7 -> "Indoor Cycling"
        8, 9 -> "Pool Swim"
        10 -> "Yoga"
        11 -> "Strength Training"
        12 -> "Elliptical"
        13 -> "Rowing"
        14 -> "Badminton"
        else -> "Workout"
    }

    fun parseBatteryInfo(frame: ByteArray): Int? {
        if (frame.size < 7 || frame[0] != CMD_GET_INFO || frame[1] != 0x05.toByte()) return null
        return (frame[6].toInt() and 0xFF).coerceIn(0, 100)
    }

    // --- Response parsers ---

    fun parseDeviceInfo(frame: ByteArray): WatchDeviceInfo? {
        if (frame.size < 10 || frame[0] != CMD_GET_INFO || frame[1] != 0x01.toByte()) return null
        val deviceId = (frame[2].toInt() and 0xFF) or ((frame[3].toInt() and 0xFF) shl 8)
        val fwMajor = frame[4].toInt() and 0xFF
        val fwMinor = frame[5].toInt() and 0xFF
        val battery = (frame[7].toInt() and 0xFF).coerceIn(0, 100)
        val isBound = (frame[8].toInt() and 0xFF) == 1
        return WatchDeviceInfo(
            deviceId = deviceId,
            firmwareVersion = "$fwMajor.$fwMinor",
            batteryPercent = battery,
            isBound = isBound
        )
    }

    fun parseLiveData(frame: ByteArray): LiveHealthSnapshot? {
        if (frame.size < 18 || frame[0] != CMD_GET_INFO || frame[1] != 0xA0.toByte()) return null
        val buf = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(2)
        val steps = buf.int
        val calories = buf.int
        val distance = buf.int
        val activeSeconds = buf.int
        val hr = if (frame.size >= 19) (frame[18].toInt() and 0xFF).takeIf { it in 30..220 } else null
        return LiveHealthSnapshot(
            steps = steps.coerceAtLeast(0),
            caloriesKcal = calories.coerceAtLeast(0),
            distanceMeters = distance.coerceAtLeast(0),
            activeMinutes = (activeSeconds / 60).coerceAtLeast(0),
            heartRateBpm = hr,
            updatedAt = java.time.Instant.now()
        )
    }

    fun parseHexString(input: String): ByteArray? {
        val clean = input.replace(Regex("[^0-9A-Fa-f]"), "")
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
