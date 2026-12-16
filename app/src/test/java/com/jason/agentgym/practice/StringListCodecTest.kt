package com.jason.agentgym.practice

import com.jason.agentgym.data.content.util.StringListCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** questionIdsJson / selectedOptionIdsJson / correctOptionIdsJson codec. */
class StringListCodecTest {

    @Test
    fun roundTripPreservesOrderAndContent() {
        val ids = listOf("ha.q.ch01.001", "ha.q.ch01.002", "ha.q.ch01.010")
        val encoded = StringListCodec.encode(ids)
        assertEquals(ids, StringListCodec.decode(encoded))
    }

    @Test
    fun encodeIsOrderPreservingAndStable() {
        val a = StringListCodec.encode(listOf("b", "a", "c"))
        val b = StringListCodec.encode(listOf("a", "b", "c"))
        // The codec preserves the exact order it was given (the repository feeds
        // sorted sets for snapshots); the same input always encodes identically.
        assertEquals(listOf("b", "a", "c"), StringListCodec.decode(a))
        assertEquals(listOf("a", "b", "c"), StringListCodec.decode(b))
        assertEquals(a, StringListCodec.encode(listOf("b", "a", "c")))
    }

    @Test
    fun lenientDecodeDegradesToEmpty() {
        assertTrue(StringListCodec.decode(null).isEmpty())
        assertTrue(StringListCodec.decode("not json").isEmpty())
        assertTrue(StringListCodec.decode("""{"a":1}""").isEmpty())
    }

    @Test
    fun emptyListRoundTrip() {
        assertEquals(emptyList<String>(), StringListCodec.decode(StringListCodec.encode(emptyList())))
    }
}
