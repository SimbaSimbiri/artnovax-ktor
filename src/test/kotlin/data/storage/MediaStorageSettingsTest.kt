package com.simbiri.data.storage

import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals

class MediaStorageSettingsTest {

    @Test
    fun `settings come from the environment`() {
        assertEquals(
            MediaStorageSettings("media", "us-east-2", URI("https://abc.storage.supabase.co/storage/v1/s3")),
            MediaStorageSettings.fromEnvironment(
                mapOf(
                    "ARTNOVAX_THERAPY_ASSET_BUCKET" to " media ",
                    "ARTNOVAX_THERAPY_ASSET_ENDPOINT" to "https://abc.storage.supabase.co/storage/v1/s3/",
                    "AWS_REGION" to "us-east-2",
                )
            ),
        )
    }

    @Test
    fun `without settings the server still starts`() {
        val settings = MediaStorageSettings.fromEnvironment(mapOf("AWS_REGION" to "", "ARTNOVAX_THERAPY_ASSET_ENDPOINT" to " "))

        assertEquals(MediaStorageSettings("", "us-east-1", null), settings)
        settings.client().close()
        settings.presigner().close()
    }
}
