package com.pixelgig.wabe

internal fun magicPacket(mac: String): ByteArray? {
    if (!Regex("(?i)([0-9a-f]{2}[:-]){5}[0-9a-f]{2}").matches(mac)) return null
    val bytes = mac.split(":", "-").map { it.toInt(16).toByte() }
    return ByteArray(102) { if (it < 6) 0xff.toByte() else bytes[it % 6] }
}
