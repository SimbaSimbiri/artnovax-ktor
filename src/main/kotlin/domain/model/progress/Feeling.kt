package com.simbiri.domain.model.progress

/** Words that users choose for how they feel. Nobody guesses them. */
enum class Feeling {
    CALM,
    CONTENT,
    HOPEFUL,
    GRATEFUL,
    ENERGETIC,
    STRESSED,
    OVERWHELMED,
    ANXIOUS,
    TIRED,
    SAD,
    LONELY,
    ANGRY,
    NUMB;

    companion object {
        /** More words would blur what matters most. */
        const val MAX_CHOSEN = 3

        /** Skips words that this version does not know, so that newer apps can still sync. */
        fun known(
            names: List<String>,
        ): Set<Feeling> = names.mapNotNullTo(linkedSetOf()) { name -> entries.find { it.name == name } }
    }
}
