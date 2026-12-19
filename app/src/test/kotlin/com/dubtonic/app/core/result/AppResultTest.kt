package com.dubtonic.app.core.result

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppResultTest {

    @Test
    fun mapTransformsSuccess() {
        val result = AppResult.Success(2).map { it * 3 }
        assertEquals(6, result.getOrNull())
        assertNull(result.errorOrNull())
    }

    @Test
    fun mapLeavesFailureAlone() {
        val failure: AppResult<Int> = AppResult.Failure(AppError.Network("offline"))
        val mapped = failure.map { it * 3 }
        assertNull(mapped.getOrNull())
        assertEquals("offline", mapped.errorOrNull()?.message)
    }
}
