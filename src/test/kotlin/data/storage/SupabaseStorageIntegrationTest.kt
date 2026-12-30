package com.simbiri.data.storage

import com.simbiri.domain.storage.TherapyAssetDownloadGrant
import com.simbiri.domain.storage.TherapyAssetUploadGrant
import com.simbiri.domain.storage.TherapyAssetUploadSpecification
import com.simbiri.domain.storage.TherapyStoredObject
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.Network
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.postgresql.PostgreSQLContainer
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Clock
import java.util.UUID
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Uses the storage server that Supabase runs. Requires Docker.
 */
class SupabaseStorageIntegrationTest {
    private val http = HttpClient.newHttpClient()
    private val key = "therapy-content/${UUID.randomUUID()}/session/${UUID.randomUUID()}"
    private val picture = Random.nextBytes(300_000)

    @Test
    fun `a file is uploaded, checked, downloaded and deleted`() = runBlocking {
        val grant = grant(key)
        assertEquals(200, upload(grant, picture))

        val stored = assertIs<ResultType.Success<TherapyStoredObject>>(storage.inspectObject(key, picture.size.toLong())).data
        assertEquals(TherapyStoredObject(key, "image/png", picture.size.toLong(), sha256(picture)), stored)

        val download = assertIs<ResultType.Success<TherapyAssetDownloadGrant>>(storage.createDownloadGrant(key)).data
        val answer = http.send(
            HttpRequest.newBuilder(URI(download.downloadUrl)).build(),
            HttpResponse.BodyHandlers.ofByteArray(),
        )
        assertEquals(200, answer.statusCode())
        assertContentEquals(picture, answer.body())

        assertIs<ResultType.Success<Unit>>(storage.deleteObject(key))
        assertEquals(DataError.NotFound, assertIs<ResultType.Failure<DataError>>(storage.inspectObject(key, 1)).error)
    }

    @Test
    fun `files of another size are not read`() = runBlocking {
        upload(grant(key), picture)

        val stored = assertIs<ResultType.Success<TherapyStoredObject>>(storage.inspectObject(key, 5)).data
        assertEquals(300_000, stored.sizeBytes)
        assertNull(stored.sha256)
    }

    @Test
    fun `links only work for their place and type, and nothing is public`() = runBlocking {
        val grant = grant(key)
        assertTrue(upload(grant, picture, type = "text/html") >= 400)
        assertTrue(upload(grant.copy(uploadUrl = grant.uploadUrl.replace(key, "$key-other")), picture) >= 400)

        assertEquals(200, upload(grant, picture))
        val withoutSignature = URI(grant.uploadUrl.substringBefore('?'))
        val answer = http.send(HttpRequest.newBuilder(withoutSignature).build(), HttpResponse.BodyHandlers.discarding())
        assertTrue(answer.statusCode() >= 400)
    }

    private fun grant(key: String): TherapyAssetUploadGrant = assertIs<ResultType.Success<TherapyAssetUploadGrant>>(
        gateway.createUploadGrant(TherapyAssetUploadSpecification(key, "image/png"))
    ).data

    /** Sends exactly what the server told the app to send. */
    private fun upload(grant: TherapyAssetUploadGrant, content: ByteArray, type: String? = null): Int {
        val request = HttpRequest.newBuilder(URI(grant.uploadUrl)).PUT(HttpRequest.BodyPublishers.ofByteArray(content))
        grant.requiredHeaders.forEach { (name, value) ->
            request.header(name, if (type != null && name.equals("content-type", ignoreCase = true)) type else value)
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode()
    }

    private fun sha256(content: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    companion object {
        private const val BUCKET = "therapy-media"
        private const val SECRET = "a-secret-for-tests-with-more-than-32-characters"
        private val network = Network.newNetwork()
        private val postgres = PostgreSQLContainer("postgres:16-alpine")
            // The storage server expects this user.
            .withUsername("postgres")
            .withNetwork(network)
            .withNetworkAliases("db")
        private val server = GenericContainer("supabase/storage-api:v1.112.53")
            .withNetwork(network)
            .withExposedPorts(5000)
            .withEnv(
                mapOf(
                    "AUTH_JWT_SECRET" to SECRET,
                    "DB_INSTALL_ROLES" to "true",
                    "DB_SUPER_USER" to "postgres",
                    "DATABASE_URL" to "postgresql://postgres:test@db:5432/test",
                    "STORAGE_BACKEND" to "file",
                    "FILE_STORAGE_BACKEND_PATH" to "/tmp/storage",
                    "FILE_SIZE_LIMIT" to "52428800",
                    "GLOBAL_S3_BUCKET" to "files",
                    "TENANT_ID" to "tests",
                    "REGION" to "us-east-2",
                    "SERVER_REGION" to "us-east-2",
                    "S3_PROTOCOL_ACCESS_KEY_ID" to "test-key",
                    "S3_PROTOCOL_ACCESS_KEY_SECRET" to "test-secret",
                )
            )
            .waitingFor(Wait.forHttp("/status").forStatusCode(200))

        private val settings by lazy {
            postgres.start()
            server.start()
            MediaStorageSettings(BUCKET, "us-east-2", URI("http://${server.host}:${server.getMappedPort(5000)}/s3"))
                .also { settings -> settings.client(credentials).use { it.createBucket { bucket -> bucket.bucket(BUCKET) } } }
        }
        private val credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create("test-key", "test-secret"))
        private val gateway by lazy { S3TherapyAssetUploadGateway(BUCKET, settings.presigner(credentials), Clock.systemUTC()) }
        private val storage by lazy {
            S3TherapyAssetObjectStorage(BUCKET, settings.client(credentials), settings.presigner(credentials), Clock.systemUTC())
        }

        @JvmStatic
        @AfterClass
        fun stop() {
            server.stop()
            postgres.stop()
            network.close()
        }
    }
}
