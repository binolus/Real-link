package com.watch5.link.protocol

/**
 * CRC-16/CCITT (poly 0x1021, init 0xFFFF) matching libVeryFitMulti.so crc16_compute.
 */
object VeryFitCrc16 {
    fun compute(data: ByteArray, start: Int = 0, endExclusive: Int = data.size): Int {
        var crc = 0xFFFF
        for (i in start until endExclusive) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc
    }
}
