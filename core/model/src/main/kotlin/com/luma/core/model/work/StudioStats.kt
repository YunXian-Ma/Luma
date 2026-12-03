package com.luma.core.model.work

/** The photographer's running tally shown on the profile page. */
data class StudioStats(
    /** Camera and picker originals. */
    val photos: Int = 0,
    /** Completed AI creations (stills and AI GIFs). */
    val aiWorks: Int = 0,
    /** Every GIF in the library, captured or generated. */
    val gifs: Int = 0,
)
