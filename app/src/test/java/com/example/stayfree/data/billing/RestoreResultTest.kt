package com.example.stayfree.data.billing

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreResultTest {

    @Test
    fun `Play's answer wins over the cached state`() {
        assertEquals(RestoreResult.OWNED, RestoreResult.of(answer = true, cached = false))
        assertEquals(RestoreResult.NONE, RestoreResult.of(answer = false, cached = true))
    }

    @Test
    fun `no answer never claims there is no subscription`() {
        assertEquals(RestoreResult.UNAVAILABLE, RestoreResult.of(answer = null, cached = false))
        assertEquals(RestoreResult.OWNED, RestoreResult.of(answer = null, cached = true))
    }
}
