package com.shieldlauncher.tv.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LightningGeneratorTest {

    @Test
    fun generateStrike_producesBoundedBranchingSegmentsInSkyArea() {
        val strike = LightningGenerator.generateStrike(Random(12345))
        // Depth 5 main trunk = 32 segments, plus side branches -> should exceed 32
        assertTrue("Expected branching segments, got ${strike.segments.size}", strike.segments.size > 32)
        for (seg in strike.segments) {
            assertTrue(seg.x0 in 0f..1f && seg.x1 in 0f..1f)
            assertTrue(seg.y0 in 0f..0.70f && seg.y1 in 0f..0.70f)
            assertTrue(seg.weight > 0f && seg.weight <= 1f)
        }
    }
}
