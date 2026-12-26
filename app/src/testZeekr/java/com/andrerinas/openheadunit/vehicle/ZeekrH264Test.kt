package com.andrerinas.openheadunit.vehicle

import com.andrerinas.openheadunit.vehicle.ZeekrH264.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class ZeekrH264Test {
    private fun frame(vararg units: Int, long: Boolean = true): ByteArray =
        units.flatMap { (if (long) listOf(0, 0, 0, 1) else listOf(0, 0, 1)) + listOf(it, 0x42, 0x10) }.map { it.toByte() }.toByteArray()

    private fun kind(data: ByteArray) = ZeekrH264.kind(data, 0, data.size)

    @Test fun findsWhereADecoderCanBegin() {
        assertEquals(Kind.CONFIG, kind(frame(0x67, 0x68)))
        assertEquals(Kind.CONFIG_AND_KEY, kind(frame(0x67, 0x68, 0x65)))
        assertEquals(Kind.CONFIG_AND_KEY, kind(frame(0x09, 0x67, 0x68, 0x06, 0x25, long = false)))
        assertEquals(Kind.KEY, kind(frame(0x65)))
        assertEquals(Kind.OTHER, kind(frame(0x41)))
        assertEquals(Kind.OTHER, kind(frame(0x06, 0x01)))
    }

    @Test fun staysInsideTheFrame() {
        val data = frame(0x41, 0x65)
        assertEquals(Kind.OTHER, ZeekrH264.kind(data, 0, 7))
        assertEquals(Kind.KEY, ZeekrH264.kind(data, 7, 7))
        assertEquals(Kind.OTHER, ZeekrH264.kind(data, 7, 4))
        assertEquals(Kind.OTHER, ZeekrH264.kind(ByteArray(0), 0, 0))
    }
}
