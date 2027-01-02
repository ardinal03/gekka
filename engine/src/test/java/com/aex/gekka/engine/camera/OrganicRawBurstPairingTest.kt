package com.aex.gekka.engine.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrganicRawBurstPairingTest {

    private data class FakeImage(val id: String, val ts: Long, var closed: Boolean = false)
    private data class FakeResult(val id: String, val ts: Long?)

    @Test
    fun `popMatchedPairLocked pairs matching timestamps and discards stale heads`() {
        val images = mutableListOf(
            FakeImage("stale-img", 100L),
            FakeImage("img-2", 200L),
            FakeImage("img-3", 300L)
        )
        val results = mutableListOf(
            FakeResult("res-2", 200L),
            FakeResult("stale-res", 250L),
            FakeResult("res-3", 300L)
        )
        val discarded = mutableListOf<String>()

        val first = OrganicRawBurstRunner.popMatchedPairLocked(
            images = images,
            results = results,
            imageTimestamp = { it.ts },
            resultTimestamp = { it.ts },
            onDiscardImage = {
                it.closed = true
                discarded.add(it.id)
            }
        )
        assertEquals("img-2" to "res-2", first?.first?.id to first?.second?.id)
        assertEquals(listOf("stale-img"), discarded)

        val second = OrganicRawBurstRunner.popMatchedPairLocked(
            images = images,
            results = results,
            imageTimestamp = { it.ts },
            resultTimestamp = { it.ts },
            onDiscardImage = {
                it.closed = true
                discarded.add(it.id)
            }
        )
        assertEquals("img-3" to "res-3", second?.first?.id to second?.second?.id)
        assertNull(
            OrganicRawBurstRunner.popMatchedPairLocked(
                images = images,
                results = results,
                imageTimestamp = { it.ts },
                resultTimestamp = { it.ts },
                onDiscardImage = { discarded.add(it.id) }
            )
        )
    }

    @Test
    fun `popMatchedPairLocked pairs head when result timestamp is null`() {
        val images = mutableListOf(FakeImage("img-1", 100L))
        val results = mutableListOf(FakeResult("res-null", null))

        val pair = OrganicRawBurstRunner.popMatchedPairLocked(
            images = images,
            results = results,
            imageTimestamp = { it.ts },
            resultTimestamp = { it.ts },
            onDiscardImage = {}
        )
        assertEquals("img-1" to "res-null", pair?.first?.id to pair?.second?.id)
    }
}
