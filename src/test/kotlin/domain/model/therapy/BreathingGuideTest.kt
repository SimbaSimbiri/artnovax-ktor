package com.simbiri.domain.model.therapy

import com.simbiri.domain.policy.therapy.TherapyModulePolicy
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BreathingGuideTest {

    private val square = BreathingGuide(BreathingShape.SQUARE, 4, 4, 4, 4)

    @Test
    fun `the stored form keeps everything`() {
        assertEquals("SQUARE 4-4-4-4", square.encoded())
        val longest = BreathingGuide(BreathingShape.CIRCLE, 10, 10, 15, 10)
        listOf(square, longest).forEach { assertEquals(it, BreathingGuide.decode(it.encoded())) }
        assertTrue(longest.encoded().length <= 32)
    }

    @Test
    fun `only pauses count as holding`() {
        assertFalse(BreathingGuide(BreathingShape.CIRCLE, 4, 0, 6, 0).includesHolding)
        assertTrue(BreathingGuide(BreathingShape.CIRCLE, 4, 0, 6, 1).includesHolding)
        assertTrue(square.includesHolding)
    }

    @Test
    fun `only safe times for breathing steps are accepted`() {
        val step = TherapyModule(
            orderIndex = 0, title = "Breathe", goal = "Slow down.", instructions = "Follow the dot.",
            whyThisHelps = "Slow breathing can calm the body.", modality = TherapyModality.BREATHING,
            estimatedDurationSeconds = 60, breathing = square,
        )
        assertNull(TherapyModulePolicy.validateForPublication(step))
        assertNull(TherapyModulePolicy.validateForPublication(step.copy(breathing = null)))
        listOf(
            step.copy(breathing = square.copy(inhaleSeconds = 1)),
            step.copy(breathing = square.copy(holdSeconds = 11)),
            step.copy(breathing = square.copy(exhaleSeconds = 16)),
            step.copy(breathing = square.copy(restSeconds = -1)),
            step.copy(modality = TherapyModality.DRAWING),
        ).forEach {
            assertContains(assertNotNull(TherapyModulePolicy.validateDraft(it)).message, "breathing")
        }
    }
}
