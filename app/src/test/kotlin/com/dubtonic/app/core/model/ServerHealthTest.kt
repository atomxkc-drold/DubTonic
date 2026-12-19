package com.dubtonic.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerHealthTest {

    @Test
    fun `round-trip bands stay on their promised edges`() {
        assertEquals(ServerHealthGrade.GOOD, ServerHealth.gradeFor(1))
        assertEquals(ServerHealthGrade.GOOD, ServerHealth.gradeFor(150))
        assertEquals(ServerHealthGrade.FAIR, ServerHealth.gradeFor(151))
        assertEquals(ServerHealthGrade.FAIR, ServerHealth.gradeFor(400))
        assertEquals(ServerHealthGrade.POOR, ServerHealth.gradeFor(401))
    }
}
