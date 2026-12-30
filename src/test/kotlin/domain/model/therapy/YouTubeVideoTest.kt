package com.simbiri.domain.model.therapy

import com.simbiri.domain.policy.therapy.TherapyModulePolicy
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class YouTubeVideoTest {

    private val video = "https://www.youtube.com/watch?v=pY0Ldqwmz_Q"

    @Test
    fun `all usual links lead to one form`() {
        listOf(
            video,
            "https://youtube.com/watch?list=abc&v=pY0Ldqwmz_Q&t=10s",
            "https://m.youtube.com/watch?v=pY0Ldqwmz_Q",
            "https://youtu.be/pY0Ldqwmz_Q?si=share",
            "https://www.youtube.com/shorts/pY0Ldqwmz_Q",
            "  https://www.youtube-nocookie.com/embed/pY0Ldqwmz_Q ",
        ).forEach { assertEquals(video, YouTubeVideo.normalizeOrNull(it), it) }
    }

    @Test
    fun `everything else is refused`() {
        listOf(
            "http://www.youtube.com/watch?v=pY0Ldqwmz_Q",
            "https://www.youtube.com/@channel",
            "https://www.youtube.com/watch?v=short",
            "https://www.youtube.com.evil.com/watch?v=pY0Ldqwmz_Q",
            "https://www.youtube.com@evil.com/watch?v=pY0Ldqwmz_Q",
            "https://vimeo.com/123456",
            "javascript:alert(1)",
            "not a link",
        ).forEach { assertNull(YouTubeVideo.normalizeOrNull(it), it) }
    }

    @Test
    fun `a video step can be published with a YouTube video`() {
        val step = TherapyModule(
            orderIndex = 0, title = "Watch and breathe", goal = "Slow down.", instructions = "Follow the video.",
            whyThisHelps = "Slow breathing can calm the body.", modality = TherapyModality.GUIDED_VIDEO,
            estimatedDurationSeconds = 60, videoUrl = video,
        )
        assertNull(TherapyModulePolicy.validateForPublication(step))
        assertContains(assertNotNull(TherapyModulePolicy.validateForPublication(step.copy(videoUrl = null))).message, "YouTube")
        assertContains(
            assertNotNull(TherapyModulePolicy.validateDraft(step.copy(videoUrl = "https://evil.com/video"))).message, "videoUrl",
        )
    }
}
