package com.watch5.link.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.ZoneOffset
import java.time.ZonedDateTime

class VeryFitCodecTest {

    @Test
    fun crc16MatchesStandardCcittFalseVector() {
        // Standard CRC-16/CCITT-FALSE ("123456789") = 0x29B1
        val input = "123456789".toByteArray(Charsets.US_ASCII)
        assertEquals(0x29B1, VeryFitCrc16.compute(input))
    }

    @Test
    fun v3FrameRoundTripValidatesHeaderLengthAndCrc() {
        val payload = byteArrayOf(VeryFitCodec.V3_HEALTH_HR, 0x01)
        val raw = VeryFitCodec.buildV3Frame(cmd = VeryFitCodec.V3_CMD_HEALTH_SYNC, seq = 7, payload = payload)

        assertEquals(VeryFitCodec.V3_MAGIC, raw[0])
        assertArrayEquals(VeryFitCodec.V3_PREAMBLE, raw.copyOfRange(1, 5))

        val parsed = VeryFitCodec.parseV3Frame(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.crcValid)
        assertEquals(VeryFitCodec.V3_CMD_HEALTH_SYNC, parsed.cmd)
        assertEquals(7, parsed.seq)
        assertArrayEquals(payload, parsed.payload)
    }

    @Test
    fun v3FrameDetectsCorruptedCrc() {
        val raw = VeryFitCodec.buildV3HealthSizesRequest(seq = 3)
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        val parsed = VeryFitCodec.parseV3Frame(raw)
        assertNotNull(parsed)
        assertEquals(false, parsed!!.crcValid)
    }

    @Test
    fun v2SetTimeEncodesLittleEndianYearAndFields() {
        val dt = ZonedDateTime.of(2026, 12, 23, 10, 30, 45, 0, ZoneOffset.UTC)
        val frame = VeryFitCodec.setTime(dt)
        assertEquals(VeryFitCodec.V2_FRAME_SIZE, frame.size)
        assertEquals(VeryFitCodec.CMD_SET_CONFIG, frame[0])
        assertEquals(0x01.toByte(), frame[1])
        val year = (frame[2].toInt() and 0xFF) or ((frame[3].toInt() and 0xFF) shl 8)
        assertEquals(2026, year)
        assertEquals(12, frame[4].toInt())
        assertEquals(23, frame[5].toInt())
        assertEquals(10, frame[6].toInt())
        assertEquals(30, frame[7].toInt())
        assertEquals(45, frame[8].toInt())
    }

    @Test
    fun parseLiveDataExtractsStepsCaloriesDistanceAndActiveMinutes() {
        val buf = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(VeryFitCodec.CMD_GET_INFO)
        buf.put(0xA0.toByte())
        buf.putInt(6420)
        buf.putInt(315)
        buf.putInt(4850)
        buf.putInt(2700) // 45 mins
        buf.put(74.toByte()) // 74 bpm
        val parsed = VeryFitCodec.parseLiveData(buf.array())
        assertNotNull(parsed)
        assertEquals(6420, parsed!!.steps)
        assertEquals(315, parsed.caloriesKcal)
        assertEquals(4850, parsed.distanceMeters)
        assertEquals(45, parsed.activeMinutes)
        assertEquals(74, parsed.heartRateBpm)
    }

    @Test
    fun parseHexStringHandlesWhitespaceAndRejectsOddLength() {
        assertArrayEquals(byteArrayOf(0x02, 0x01, 0xFF.toByte()), VeryFitCodec.parseHexString("02 01 FF"))
        assertNull(VeryFitCodec.parseHexString("02 1"))
    }

    @Test
    fun xor57DecodesLiveRealmeWatch5Packets() {
        val rawAuth = VeryFitCodec.parseHexString("53 52 57 57")!!
        assertArrayEquals(byteArrayOf(0x04, 0x05, 0x00, 0x00), VeryFitCodec.applyXorMask(rawAuth))
        // Live captured V3 STOP frame from Realme Watch 5 (28 bytes, CRC16 = 0xB283)
        val liveV3Stop = VeryFitCodec.parseHexString(
            "33 DA AD DA AD 01 19 00 04 00 40 00 01 03 01 00 00 06 02 2B 00 00 00 00 00 00 83 B2"
        )!!
        val parsed = VeryFitCodec.parseV3Frame(liveV3Stop)
        assertNotNull(parsed)
        assertTrue(parsed!!.crcValid)
        assertEquals(0x0004, parsed.cmd)
        assertEquals(0x0040, parsed.seq)
        assertEquals(0x01.toByte(), parsed.payload[0])
        assertEquals(VeryFitCodec.V3_HEALTH_HR, parsed.payload[1])
    }

    @Test
    fun parseV3SportPayloadDecodesLiveRealmeWatch5Steps() {
        // Live captured payload header from Realme Watch 5 dtype=0x08 (141 steps, 300s active = 5m, 71m distance)
        val payload = VeryFitCodec.parseHexString(
            "00 08 01 00 00 2B 00 24 00 AE 01 00 00 00 00 EA 07 0C 17 00 00 0F 8D 00 00 00 2C 01 00 00 47 00 00 00 00 00 00 00"
        )!!
        val sport = VeryFitCodec.parseV3SportPayload(payload)
        assertNotNull(sport)
        assertEquals(141, sport!!.steps)
        assertEquals(5, sport.activeMinutes)
        assertEquals(71, sport.distanceMeters)
        assertEquals(0, sport.caloriesKcal)
    }

    @Test
    fun githubVersionComparisonDetectsNewerReleases() {
        assertTrue(com.watch5.link.update.GitHubUpdateChecker.isRemoteVersionNewer("v0.3.0", "0.2.0"))
        assertTrue(com.watch5.link.update.GitHubUpdateChecker.isRemoteVersionNewer("v0.2.1", "0.2.0"))
        assertEquals(false, com.watch5.link.update.GitHubUpdateChecker.isRemoteVersionNewer("v0.3.0", "0.3.0"))
    }

    @Test
    fun weatherAndSchedulesEncodeValidV2Frames() {
        val weather = VeryFitCodec.setWeather(30, 33, 25, com.watch5.link.weather.WeatherSyncClient.wmoToVeryFitType(0))
        assertEquals(VeryFitCodec.V2_FRAME_SIZE, weather.size)
        assertEquals(VeryFitCodec.CMD_SET_CONFIG, weather[0])
        assertEquals(0x22.toByte(), weather[1])
        assertEquals(130.toByte(), weather[3]) // 30 + 100

        val dnd = VeryFitCodec.setDoNotDisturb(true, 22, 7)
        assertEquals(0x29.toByte(), dnd[1])
        assertEquals(0xAA.toByte(), dnd[2])

        val findStart = VeryFitCodec.findWatch(true)
        assertEquals(VeryFitCodec.CMD_CONTROL, findStart[0])
        assertEquals(0x04.toByte(), findStart[1])
        assertEquals(0x00.toByte(), findStart[2]) // 0x00 = START (libVeryFitMulti.so 0x16c400)

        val findStop = VeryFitCodec.findWatch(false)
        assertEquals(VeryFitCodec.CMD_CONTROL, findStop[0])
        assertEquals(0x04.toByte(), findStop[1])
        assertEquals(0x01.toByte(), findStop[2]) // 0x01 = STOP (libVeryFitMulti.so 0x16c428)
    }

    @Test
    fun v3NoticeMessageEncodesCmd000BAndValidCrc() {
        val raw = VeryFitCodec.buildV3NoticeMessage(
            evtType = 0x08, // WhatsApp
            contact = "Alice",
            body = "Hello Watch 5!",
            seq = 12
        )
        val parsed = VeryFitCodec.parseV3Frame(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.crcValid)
        assertEquals(VeryFitCodec.V3_CMD_NOTICE_MSG, parsed.cmd)
        assertEquals(12, parsed.seq)
        // 7-byte header: [0x01, 0x00, has_contact=1, has_phone=0, has_data=1, evt_lo=0x08, evt_hi=0x00]
        assertEquals(0x01.toByte(), parsed.payload[0])
        assertEquals(0x00.toByte(), parsed.payload[1])
        assertEquals(0x01.toByte(), parsed.payload[2])
        assertEquals(0x00.toByte(), parsed.payload[3])
        assertEquals(0x01.toByte(), parsed.payload[4])
        assertEquals(0x08.toByte(), parsed.payload[5])
        assertEquals(0x00.toByte(), parsed.payload[6])
        // First packed string: [0x01] [len=5 LE] "Alice"
        assertEquals(0x01.toByte(), parsed.payload[7])
        assertEquals(5.toByte(), parsed.payload[8])
    }

    @Test
    fun v3MtuChunkingSplitsAndReassemblesLosslessly() {
        val raw = VeryFitCodec.buildV3NoticeMessage(
            evtType = 0x01,
            contact = "Real-link",
            body = "This is a longer notification message to verify 0x33 continuation chunking.",
            seq = 2
        )
        val chunks = VeryFitCodec.splitV3ForMtu(raw, maxChunkSize = 20)
        assertTrue(chunks.size > 2)
        val reassembled = java.io.ByteArrayOutputStream()
        chunks.forEachIndexed { idx, c ->
            assertTrue(c.size <= 20)
            assertEquals(VeryFitCodec.V3_MAGIC, c[0])
            if (idx == 0) reassembled.write(c) else reassembled.write(c, 1, c.size - 1)
        }
        assertArrayEquals(raw, reassembled.toByteArray())
    }

    @Test
    fun notificationFramesHaveConsistentTotalPacketsAndPhoneLenZero() {
        val frames = VeryFitCodec.buildNotificationFrames(0x08, "Alice", "Hello Watch 5!")
        val total = frames.size.toByte()
        assertEquals(0x05.toByte(), frames[0][0])
        assertEquals(0x03.toByte(), frames[0][1])
        assertEquals(total, frames[0][2])
        assertEquals(0x01.toByte(), frames[0][3])
        assertEquals(0x08.toByte(), frames[0][4]) // appType WhatsApp
        assertEquals(5.toByte(), frames[0][5]) // "Alice".length
        assertEquals(0x00.toByte(), frames[0][6]) // phoneNumberLen = 0
        assertEquals(14.toByte(), frames[0][7]) // "Hello Watch 5!".length
        for (i in 1 until frames.size) {
            assertEquals(total, frames[i][2])
            assertEquals((i + 1).toByte(), frames[i][3])
        }
    }
}
