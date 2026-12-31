package com.simbiri.domain.model.therapy

/**
 * An animation that shows the user when to breathe. All times are in seconds,
 * and both holds may be zero.
 */
data class BreathingGuide(
    val shape: BreathingShape,
    val inhaleSeconds: Int,
    val holdSeconds: Int,
    val exhaleSeconds: Int,

    /** Holding after breathing out. */
    val restSeconds: Int,
) {
    val includesHolding: Boolean get() = holdSeconds > 0 || restSeconds > 0

    /** The form in the database. */
    fun encoded(): String = "$shape $inhaleSeconds-$holdSeconds-$exhaleSeconds-$restSeconds"

    companion object {
        /** Holding for longer is not suitable without someone present. */
        val HOLD_SECONDS = 0..10
        val INHALE_SECONDS = 2..10
        val EXHALE_SECONDS = 2..15

        fun decode(
            text: String,
        ): BreathingGuide {
            val (shape, times) = text.split(" ")
            val (inhale, hold, exhale, rest) = times.split("-").map(String::toInt)
            return BreathingGuide(BreathingShape.valueOf(shape), inhale, hold, exhale, rest)
        }
    }
}

enum class BreathingShape {
    /** Grows and shrinks. */
    CIRCLE,

    /** A dot travels along the sides. */
    SQUARE,

    /** Opens and closes its petals. */
    FLOWER,
}
