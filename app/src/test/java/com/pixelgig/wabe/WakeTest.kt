package com.pixelgig.wabe

import org.junit.Assert.*
import org.junit.Test

class WakeTest {
    @Test fun packetTargetsOnlyTheSpecifiedMac() {
        val packet = magicPacket("12:ab:00:FF:80:32")!!
        assertEquals(102,packet.size)
        assertArrayEquals(ByteArray(6){-1},packet.copyOfRange(0,6))
        for(i in 1..16) assertArrayEquals(byteArrayOf(18,-85,0,-1,-128,50),packet.copyOfRange(6*i,6*i+6))
        assertArrayEquals(packet,magicPacket("12-AB-00-ff-80-32"))
    }
    @Test fun rejectMalformedAddresses() {
        listOf("", "00:01", "12:ab:00:ff:80:321", "GG:00:00:00:00:00").forEach { assertNull(magicPacket(it)) }
    }
}
