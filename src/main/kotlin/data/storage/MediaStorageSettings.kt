package com.simbiri.data.storage

import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.net.URI

/**
 * Where therapy media is stored: at Supabase or any other service that
 * speaks the protocol of Amazon S3.
 *
 * The access keys come from AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY.
 */
data class MediaStorageSettings(
    /** Blank when media storage is not set up. */
    val bucket: String,
    val region: String,
    /** Null for Amazon itself. */
    val endpoint: URI?,
) {
    fun client(
        credentials: AwsCredentialsProvider = defaultCredentials(),
    ): S3Client = S3Client.builder()
        .region(Region.of(region))
        .credentialsProvider(credentials)
        .endpointOverride(endpoint)
        .forcePathStyle(endpoint != null)
        // Not every service supports the checksums that Amazon added later.
        .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
        .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
        .build()

    fun presigner(
        credentials: AwsCredentialsProvider = defaultCredentials(),
    ): S3Presigner = S3Presigner.builder()
        .region(Region.of(region))
        .credentialsProvider(credentials)
        .endpointOverride(endpoint)
        .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(endpoint != null).build())
        .build()

    companion object {
        const val BUCKET_ENV = "ARTNOVAX_THERAPY_ASSET_BUCKET"
        const val ENDPOINT_ENV = "ARTNOVAX_THERAPY_ASSET_ENDPOINT"
        const val REGION_ENV = "AWS_REGION"
        private const val DEFAULT_REGION = "us-east-1"

        fun fromEnvironment(
            environment: Map<String, String> = System.getenv(),
        ) = MediaStorageSettings(
            bucket = environment[BUCKET_ENV]?.trim().orEmpty(),
            region = environment[REGION_ENV]?.trim()?.ifEmpty { null } ?: DEFAULT_REGION,
            endpoint = environment[ENDPOINT_ENV]?.trim()?.trimEnd('/')?.ifEmpty { null }?.let(URI::create),
        )

        private fun defaultCredentials(): AwsCredentialsProvider = DefaultCredentialsProvider.builder().build()
    }
}
