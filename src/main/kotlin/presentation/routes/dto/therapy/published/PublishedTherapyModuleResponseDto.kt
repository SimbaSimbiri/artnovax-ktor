package com.simbiri.presentation.routes.dto.therapy.published

import kotlinx.serialization.Serializable

/**
 * One executable module within a published therapy session.
 */
@Serializable
data class PublishedTherapyModuleResponseDto(
    val id: String,
    val orderIndex: Int,
    val title: String,
    val goal: String,
    val instructions: String,
    val whyThisHelps: String,
    val modality: String,
    val estimatedDurationSeconds: Int,
    val isSkippable: Boolean,
    val isRepeatable: Boolean,
    /** A YouTube video that belongs to the step. */
    val videoUrl: String?,
    val assets: List<PublishedTherapyAssetResponseDto>,
)
