package com.simbiri.domain.recommendation

import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.TherapySessionSeriesId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.Feeling
import com.simbiri.domain.model.recommendation.CurrentState
import com.simbiri.domain.model.recommendation.PracticeHistoryEntry
import com.simbiri.domain.model.recommendation.RecommendationContext
import com.simbiri.domain.model.recommendation.RecommendationReason
import com.simbiri.domain.model.recommendation.RecommendationReason.Code
import com.simbiri.domain.model.therapy.TherapeuticPriority
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.domain.model.therapy.TherapyIntensity
import com.simbiri.domain.model.therapy.TherapyRunStatus
import com.simbiri.domain.model.therapy.TherapySession
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleBasedSessionRecommenderTest {
    private val now = Instant.parse("2026-12-28T12:00:00Z")
    private val recommender = RuleBasedSessionRecommender()

    @Test
    fun `mental health always precedes art skill`() {
        val skill = session("skill", TherapyGoal.FOCUS, priority = TherapeuticPriority.ART_SKILL)
        val health = session("health", TherapyGoal.GROUNDING)
        val loved = List(5) { run(skill, moodChange = 4, rating = 5) }

        assertEquals(listOf("health", "skill"), titles(listOf(skill, health), context(history = loved)))
    }

    @Test
    fun `goals that improved mood rank higher and explain why`() {
        val grounding = session("grounding", TherapyGoal.GROUNDING)
        val focus = session("focus", TherapyGoal.FOCUS)
        val otherGrounding = session("past", TherapyGoal.GROUNDING)
        val context = context(history = List(3) { run(otherGrounding, moodChange = 2) })

        val ranked = recommender.rank(listOf(focus, grounding), context)

        assertEquals("grounding", ranked.first().session.title)
        assertEquals(
            listOf(
                RecommendationReason(Code.GOAL_HELPED_BEFORE, TherapyGoal.GROUNDING),
                RecommendationReason(Code.NEW_FOR_YOU),
            ),
            ranked.first().reasons,
        )
    }

    @Test
    fun `one good day is not treated as evidence`() {
        val session = session("grounding", TherapyGoal.GROUNDING)
        val ranked = recommender.rank(listOf(session), context(history = listOf(run(session, moodChange = 1))))

        assertTrue(ranked.single().reasons.none { it.code == Code.GOAL_HELPED_BEFORE })
    }

    @Test
    fun `ratings and variety affect the order`() {
        val loved = session("loved", TherapyGoal.GROUNDING)
        val disliked = session("disliked", TherapyGoal.GROUNDING)
        val untried = session("untried", TherapyGoal.GROUNDING)
        val history = listOf(run(loved, rating = 5), run(disliked, rating = 1))

        assertEquals(
            listOf("loved", "untried", "disliked"),
            titles(listOf(disliked, untried, loved), context(history = history)),
        )

        val justCompleted = listOf(run(loved, rating = 5, daysAgo = 0), run(disliked, rating = 1))
        assertEquals("untried", titles(listOf(disliked, untried, loved), context(history = justCompleted)).first())
    }

    @Test
    fun `new users get an explained order that suits the time of day`() {
        val grounding = session("grounding", TherapyGoal.GROUNDING)
        val sleep = session("sleep", TherapyGoal.SLEEP_SUPPORT)

        val ranked = recommender.rank(listOf(grounding, sleep), context(hour = 22))

        assertEquals(listOf("sleep", "grounding"), ranked.map { it.session.title })
        assertEquals(
            listOf(
                RecommendationReason(Code.FITS_TIME_OF_DAY, TherapyGoal.SLEEP_SUPPORT),
                RecommendationReason(Code.SUPPORTS_GOAL, TherapyGoal.GROUNDING),
            ),
            ranked.flatMap { it.reasons },
        )
    }

    @Test
    fun `struggling users see gentle content first and nothing demanding`() {
        val gentle = session("gentle", TherapyGoal.GROUNDING)
        val moderate = session("moderate", TherapyGoal.GROUNDING, intensity = TherapyIntensity.MODERATE)
        val intense = session("intense", TherapyGoal.GROUNDING, intensity = TherapyIntensity.INTENSE)
        val grief = session("grief", TherapyGoal.GROUNDING, avoid = TherapyContraindication.GRIEF_RELATED_CONTENT)
        val all = listOf(moderate, intense, grief, gentle)
        val history = List(5) { run(moderate, moodChange = 3, rating = 5) }

        listOf(context(mood = 2, history = history), context(support = true, history = history)).forEach { context ->
            val ranked = recommender.rank(SessionSafetyFilter.filter(all, context), context)

            assertEquals(listOf("gentle", "moderate"), ranked.map { it.session.title })
            assertEquals(Code.GENTLE_FOR_NOW, ranked.first().reasons.first().code)
        }
        assertEquals(4, SessionSafetyFilter.filter(all, context(mood = 3)).size)
    }

    @Test
    fun `feelings and a tense body bring fitting goals first and explain why`() {
        val focus = session("focus", TherapyGoal.FOCUS)
        val grounding = session("grounding", TherapyGoal.GROUNDING)
        val expression = session("expression", TherapyGoal.SELF_EXPRESSION)
        fun firstFor(state: CurrentState) =
            recommender.rank(listOf(focus, grounding, expression), context().copy(currentState = state)).first()

        val anxious = firstFor(CurrentState(mood = 3, setOf(Feeling.ANXIOUS), tension = null))
        assertEquals("grounding", anxious.session.title)
        assertEquals(RecommendationReason(Code.FITS_FEELINGS, TherapyGoal.GROUNDING), anxious.reasons.first())
        assertEquals("grounding", firstFor(CurrentState(null, emptySet(), tension = 5)).session.title)
        assertEquals("expression", firstFor(CurrentState(null, setOf(Feeling.LONELY), tension = 1)).session.title)

        val content = recommender.rank(listOf(grounding), context().copy(currentState = CurrentState(5, setOf(Feeling.CALM), 1)))
        assertTrue(content.single().reasons.none { it.code == Code.FITS_FEELINGS })
    }

    @Test
    fun `only recent answers count, and those after a session count more`() {
        val session = session("any", TherapyGoal.FOCUS)
        val today = run(session, daysAgo = 0).copy(
            moodBefore = 1, moodAfter = 4, feelingsBefore = setOf(Feeling.STRESSED), feelingsAfter = setOf(Feeling.CALM),
            tensionBefore = 5,
        )
        val since = now - Duration.ofHours(12)

        assertEquals(CurrentState(4, setOf(Feeling.CALM), 5), CurrentState.of(listOf(run(session, moodChange = 1), today), since))
        assertEquals(null, CurrentState.of(listOf(run(session, moodChange = 1)), since))
    }

    @Test
    fun `avoided content is always removed`() {
        val loud = session("loud", TherapyGoal.FOCUS, avoid = TherapyContraindication.LOUD_AUDIO)
        val context = context().copy(avoidedContent = setOf(TherapyContraindication.LOUD_AUDIO))

        assertEquals(emptyList(), SessionSafetyFilter.filter(listOf(loud), context))
    }

    private fun titles(sessions: List<TherapySession>, context: RecommendationContext) =
        recommender.rank(sessions, context).map { it.session.title }

    private fun context(
        hour: Int = 12,
        mood: Int? = null,
        support: Boolean = false,
        history: List<PracticeHistoryEntry> = emptyList(),
    ) = RecommendationContext(now, hour, mood, support, avoidedContent = emptySet(), history = history)

    private fun session(
        title: String,
        goal: TherapyGoal,
        intensity: TherapyIntensity = TherapyIntensity.GENTLE,
        priority: TherapeuticPriority = TherapeuticPriority.MENTAL_HEALTH,
        avoid: TherapyContraindication? = null,
    ) = TherapySession(
        id = TherapySessionId(UUID.randomUUID()),
        seriesId = TherapySessionSeriesId(UUID.randomUUID()),
        authorId = UserId(UUID.randomUUID()),
        title = title,
        description = title,
        intensity = intensity,
        locale = "en",
        therapeuticPriority = priority,
        goalTags = setOf(goal),
        contraindications = setOfNotNull(avoid),
        publishedAt = now,
    )

    private fun run(
        session: TherapySession,
        moodChange: Int? = null,
        rating: Int? = null,
        daysAgo: Long = 7,
    ) = PracticeHistoryEntry(
        seriesId = session.seriesId!!,
        goals = session.goalTags,
        status = TherapyRunStatus.COMPLETED,
        startedAt = now - Duration.ofDays(daysAgo),
        startUtcOffsetMinutes = 0,
        moodBefore = moodChange?.let { 1 },
        moodAfter = moodChange?.let { 1 + it },
        rating = rating,
    )
}
