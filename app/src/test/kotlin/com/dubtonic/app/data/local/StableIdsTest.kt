package com.dubtonic.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StableIdsTest {

    @Test
    fun sameIdYieldsSameRowId() {
        assertEquals(stableRowId("tr-1"), stableRowId("tr-1"))
    }

    @Test
    fun differentIdsYieldDifferentRowIds() {
        assertNotEquals(stableRowId("tr-1"), stableRowId("tr-2"))
    }

    @Test
    fun unicodeIdsAreStable() {
        val id = "song/ラジオヘッド+"
        assertEquals(stableRowId(id), stableRowId(id))
    }
}
