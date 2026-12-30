package com.simbiri.data.repository

import com.simbiri.domain.storage.ConfirmTherapyAssetUploadRequest
import com.simbiri.application.therapy.asset.ConfirmTherapyAssetUploadUseCase
import com.simbiri.application.therapy.asset.GetManagedTherapyAssetDownloadUseCase
import com.simbiri.application.therapy.asset.GetPublishedTherapyAssetDownloadUseCase
import com.simbiri.application.therapy.asset.RemoveTherapyAssetUseCase
import com.simbiri.application.therapy.asset.UnusedMediaCleaner
import com.simbiri.application.therapy.module.RemoveTherapyModuleUseCase
import com.simbiri.application.therapy.session.DeleteTherapyDraftUseCase
import com.simbiri.application.therapy.context.TherapyContentContextLoader
import com.simbiri.data.database.entity.social.SocialLinkTable
import com.simbiri.data.database.entity.social.SocialPlatformTable
import com.simbiri.data.database.entity.therapy.TherapyAssetTable
import com.simbiri.data.database.entity.therapy.TherapyModuleTable
import com.simbiri.data.database.entity.therapy.TherapySessionContraindicationTable
import com.simbiri.data.database.entity.therapy.TherapySessionCultureTagTable
import com.simbiri.data.database.entity.therapy.TherapySessionGoalTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.domain.model.common.TherapyAssetId
import com.simbiri.domain.model.common.TherapyModuleId
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.therapy.TherapeuticPriority
import com.simbiri.domain.model.therapy.TherapyAsset
import com.simbiri.domain.model.therapy.TherapyAssetRole
import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.domain.model.therapy.TherapyIntensity
import com.simbiri.domain.model.therapy.TherapyMediaType
import com.simbiri.domain.model.therapy.TherapyModality
import com.simbiri.domain.model.therapy.TherapyModule
import com.simbiri.domain.model.therapy.TherapySession
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.storage.TherapyAssetDownloadGrant
import com.simbiri.domain.storage.TherapyAssetObjectStorage
import com.simbiri.domain.storage.TherapyStoredObject
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.AfterClass
import org.junit.Before
import org.junit.BeforeClass
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Exercises the therapy-asset lifecycle through real PostgreSQL repositories and a deterministic object-store fake.
 * This suite requires Docker for Testcontainers, but it never contacts AWS.
 */
class TherapyAssetLifecycleIntegrationTest {
    private lateinit var therapyContentRepository: TherapyContentRepoImpl
    private lateinit var therapyAssetRepository: TherapyAssetRepoImpl
    private lateinit var objectStorage: FakeTherapyAssetObjectStorage
    private lateinit var confirmUpload: ConfirmTherapyAssetUploadUseCase
    private lateinit var removeAsset: RemoveTherapyAssetUseCase
    private lateinit var deleteDraft: DeleteTherapyDraftUseCase
    private lateinit var removeModule: RemoveTherapyModuleUseCase
    private lateinit var getManagedDownload: GetManagedTherapyAssetDownloadUseCase
    private lateinit var getPublishedDownload: GetPublishedTherapyAssetDownloadUseCase

    @Before
    fun resetPersistenceState() {
        resetDatabase()

        therapyContentRepository = TherapyContentRepoImpl(db = database, clock = CLOCK)
        therapyAssetRepository = TherapyAssetRepoImpl(db = database, clock = CLOCK)
        objectStorage = FakeTherapyAssetObjectStorage()

        val contextLoader = TherapyContentContextLoader(
            userRepository = UserRepoImpl(database),
            therapyContentRepository = therapyContentRepository,
        )

        confirmUpload = ConfirmTherapyAssetUploadUseCase(
            contextLoader = contextLoader,
            therapyAssetRepository = therapyAssetRepository,
            objectStorage = objectStorage,
            unusedMediaCleaner = UnusedMediaCleaner(therapyAssetRepository, objectStorage),
        )
        val cleaner = UnusedMediaCleaner(therapyAssetRepository, objectStorage)
        removeAsset = RemoveTherapyAssetUseCase(contextLoader, therapyAssetRepository, cleaner)
        deleteDraft = DeleteTherapyDraftUseCase(therapyContentRepository, contextLoader, cleaner)
        removeModule = RemoveTherapyModuleUseCase(therapyContentRepository, contextLoader, cleaner)
        getManagedDownload = GetManagedTherapyAssetDownloadUseCase(
            contextLoader = contextLoader,
            therapyAssetRepository = therapyAssetRepository,
            objectStorage = objectStorage,
        )
        getPublishedDownload = GetPublishedTherapyAssetDownloadUseCase(
            therapyContentRepository = therapyContentRepository,
            therapyAssetRepository = therapyAssetRepository,
            objectStorage = objectStorage,
        )
    }

    @Test
    fun `confirmation persists replacement and removes previous object`() = runBlocking {
        val fixture = createDraftWithModule()
        val firstRequest = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(firstRequest)

        val firstResult = confirmUpload(actorId = AUTHOR_ID, request = firstRequest)
        val firstAssetId = assertIs<ResultType.Success<TherapyAssetId>>(firstResult).data

        val replacementRequest = confirmationRequest(fixture, SECOND_OBJECT_ID, SECOND_SHA256)
        objectStorage.put(replacementRequest)

        val replacementResult = confirmUpload(actorId = AUTHOR_ID, request = replacementRequest)
        val replacementAssetId = assertIs<ResultType.Success<TherapyAssetId>>(replacementResult).data

        assertNotEquals(firstAssetId, replacementAssetId)
        assertEquals(setOf(firstRequest.storageKey), objectStorage.deletedStorageKeys)

        val removedResult = therapyAssetRepository.getAsset(fixture.sessionId, firstAssetId)
        assertEquals(DataError.NotFound, assertIs<ResultType.Failure<DataError>>(removedResult).error)

        val persistedResult = therapyAssetRepository.getAsset(fixture.sessionId, replacementAssetId)
        val persistedAsset = assertIs<ResultType.Success<TherapyAsset>>(persistedResult).data
        assertEquals(replacementRequest.storageKey, persistedAsset.storageKey)
        assertEquals(SECOND_SHA256, persistedAsset.sha256)

        val module = loadSession(fixture.sessionId).modules.single { it.id == fixture.moduleId }
        assertEquals(listOf(replacementRequest.storageKey), module.assets.map(TherapyAsset::storageKey))
    }

    @Test
    fun `checksum mismatch never persists metadata or deletes an object`() = runBlocking {
        val fixture = createDraftWithModule()
        val request = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(request, storedSha256 = SECOND_SHA256)

        val result = confirmUpload(actorId = AUTHOR_ID, request = request)
        assertIs<DataError.Conflict>(assertIs<ResultType.Failure<DataError>>(result).error)
        assertTrue(objectStorage.deletedStorageKeys.isEmpty())

        val module = loadSession(fixture.sessionId).modules.single { it.id == fixture.moduleId }
        assertTrue(module.assets.isEmpty())
    }

    @Test
    fun `missing uploaded object does not persist a reference`() = runBlocking {
        val fixture = createDraftWithModule()
        val request = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)

        val result = confirmUpload(actorId = AUTHOR_ID, request = request)
        assertEquals(DataError.NotFound, assertIs<ResultType.Failure<DataError>>(result).error)
        assertTrue(loadSession(fixture.sessionId).modules.single().assets.isEmpty())
    }

    @Test
    fun `repeated identical confirmation returns the original asset id`() = runBlocking {
        val fixture = createDraftWithModule()
        val request = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(request)

        val firstResult = confirmUpload(actorId = AUTHOR_ID, request = request)
        val firstAssetId = assertIs<ResultType.Success<TherapyAssetId>>(firstResult).data

        val repeatedResult = confirmUpload(actorId = AUTHOR_ID, request = request)
        val repeatedAssetId = assertIs<ResultType.Success<TherapyAssetId>>(repeatedResult).data

        assertEquals(firstAssetId, repeatedAssetId)
        assertTrue(objectStorage.deletedStorageKeys.isEmpty())

        val assets = loadSession(fixture.sessionId).modules.single().assets
        assertEquals(1, assets.size)
        assertEquals(firstAssetId, assets.single().id)
    }

    @Test
    fun `removing a file keeps it for other versions that use it`() = runBlocking {
        val fixture = createDraftWithModule()
        val request = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(request)
        val assetId = assertIs<ResultType.Success<TherapyAssetId>>(confirmUpload(AUTHOR_ID, request)).data
        val asset = assertIs<ResultType.Success<TherapyAsset>>(therapyAssetRepository.getAsset(fixture.sessionId, assetId)).data

        val other = createDraftWithModule()
        assertIs<ResultType.Success<*>>(therapyAssetRepository.replaceAsset(other.sessionId, other.moduleId, asset.copy(id = null)))

        assertIs<DataError.Forbidden>(
            assertIs<ResultType.Failure<DataError>>(removeAsset(OTHER_AUTHOR_ID, fixture.sessionId, assetId)).error
        )
        assertEquals(
            DataError.NotFound,
            assertIs<ResultType.Failure<DataError>>(removeAsset(AUTHOR_ID, other.sessionId, assetId)).error,
        )

        assertIs<ResultType.Success<Unit>>(removeAsset(AUTHOR_ID, fixture.sessionId, assetId))
        assertTrue(loadSession(fixture.sessionId).modules.single().assets.isEmpty())
        assertTrue(objectStorage.deletedStorageKeys.isEmpty())

        // Nobody uses the file once the other draft is gone.
        assertIs<ResultType.Success<Unit>>(deleteDraft(AUTHOR_ID, other.sessionId))
        assertEquals(setOf(request.storageKey), objectStorage.deletedStorageKeys)
    }

    @Test
    fun `removing a step deletes its files`() = runBlocking {
        val fixture = createDraftWithModule()
        val request = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(request)
        assertIs<ResultType.Success<TherapyAssetId>>(confirmUpload(AUTHOR_ID, request))

        assertIs<ResultType.Success<Unit>>(removeModule(AUTHOR_ID, fixture.sessionId, fixture.moduleId))
        assertEquals(setOf(request.storageKey), objectStorage.deletedStorageKeys)
    }

    @Test
    fun `session cover is persisted independently from module media`() = runBlocking {
        val fixture = createDraftWithModule()
        val moduleRequest = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        val coverRequest = confirmationRequest(fixture, SECOND_OBJECT_ID, SECOND_SHA256).copy(
            therapyModuleId = null,
            role = TherapyAssetRole.SESSION_COVER,
            storageKey = "therapy-content/${fixture.sessionId.value}/session/$SECOND_OBJECT_ID",
        )
        objectStorage.put(moduleRequest)
        objectStorage.put(coverRequest)

        assertIs<ResultType.Success<TherapyAssetId>>(confirmUpload(AUTHOR_ID, moduleRequest))
        val coverResult = confirmUpload(AUTHOR_ID, coverRequest)
        val coverId = assertIs<ResultType.Success<TherapyAssetId>>(coverResult).data

        val session = loadSession(fixture.sessionId)
        assertEquals(coverId, session.coverAsset?.id)
        assertEquals(coverRequest.storageKey, session.coverAsset?.storageKey)
        assertEquals(moduleRequest.storageKey, session.modules.single().assets.single().storageKey)
        assertTrue(objectStorage.deletedStorageKeys.isEmpty())
    }

    @Test
    fun `managed download is available while published download requires published status`() = runBlocking {
        val fixture = createDraftWithModule()
        val request = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(request)

        val confirmationResult = confirmUpload(AUTHOR_ID, request)
        val assetId = assertIs<ResultType.Success<TherapyAssetId>>(confirmationResult).data

        val managedResult = getManagedDownload(AUTHOR_ID, fixture.sessionId, assetId)
        val managedGrant = assertIs<ResultType.Success<TherapyAssetDownloadGrant>>(managedResult).data
        assertEquals(objectStorage.downloadUrl(request.storageKey), managedGrant.downloadUrl)

        val unpublishedResult = getPublishedDownload(fixture.sessionId, assetId)
        assertEquals(DataError.NotFound, assertIs<ResultType.Failure<DataError>>(unpublishedResult).error)

        // Direct repository transitions isolate the published-visibility check from review use-case policies.
        transition(fixture.sessionId, TherapyContentStatus.DRAFT, TherapyContentStatus.IN_REVIEW, REVIEWED_AT)
        transition(fixture.sessionId, TherapyContentStatus.IN_REVIEW, TherapyContentStatus.PUBLISHED, PUBLISHED_AT)

        val publishedResult = getPublishedDownload(fixture.sessionId, assetId)
        val publishedGrant = assertIs<ResultType.Success<TherapyAssetDownloadGrant>>(publishedResult).data
        assertEquals(objectStorage.downloadUrl(request.storageKey), publishedGrant.downloadUrl)
        assertEquals(listOf(request.storageKey, request.storageKey), objectStorage.downloadedStorageKeys)

        transition(fixture.sessionId, TherapyContentStatus.PUBLISHED, TherapyContentStatus.ARCHIVED, ARCHIVED_AT)
        val archivedResult = getPublishedDownload(fixture.sessionId, assetId)
        assertEquals(DataError.NotFound, assertIs<ResultType.Failure<DataError>>(archivedResult).error)
    }

    @Test
    fun `another author cannot confirm asset upload or obtain a managed download`() = runBlocking {
        val fixture = createDraftWithModule()
        val request = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(request)

        val deniedConfirmation = confirmUpload(actorId = OTHER_AUTHOR_ID, request = request)
        assertIs<DataError.Forbidden>(assertIs<ResultType.Failure<DataError>>(deniedConfirmation).error)
        assertTrue(objectStorage.inspectedStorageKeys.isEmpty())

        val confirmationResult = confirmUpload(actorId = AUTHOR_ID, request = request)
        val assetId = assertIs<ResultType.Success<TherapyAssetId>>(confirmationResult).data

        val deniedDownload = getManagedDownload(OTHER_AUTHOR_ID, fixture.sessionId, assetId)
        assertIs<DataError.Forbidden>(assertIs<ResultType.Failure<DataError>>(deniedDownload).error)
        assertTrue(objectStorage.downloadedStorageKeys.isEmpty())
    }

    @Test
    fun `published session rejects replacement before inspecting object storage`() = runBlocking {
        val fixture = createDraftWithModule()
        val originalRequest = confirmationRequest(fixture, FIRST_OBJECT_ID, FIRST_SHA256)
        objectStorage.put(originalRequest)
        assertIs<ResultType.Success<TherapyAssetId>>(confirmUpload(AUTHOR_ID, originalRequest))

        transition(fixture.sessionId, TherapyContentStatus.DRAFT, TherapyContentStatus.IN_REVIEW, REVIEWED_AT)
        transition(fixture.sessionId, TherapyContentStatus.IN_REVIEW, TherapyContentStatus.PUBLISHED, PUBLISHED_AT)

        val replacementRequest = confirmationRequest(fixture, SECOND_OBJECT_ID, SECOND_SHA256)
        objectStorage.put(replacementRequest)

        val result = confirmUpload(actorId = AUTHOR_ID, request = replacementRequest)
        assertIs<DataError.Conflict>(assertIs<ResultType.Failure<DataError>>(result).error)
        assertTrue(replacementRequest.storageKey !in objectStorage.inspectedStorageKeys)

        val module = loadSession(fixture.sessionId).modules.single { it.id == fixture.moduleId }
        assertEquals(listOf(originalRequest.storageKey), module.assets.map(TherapyAsset::storageKey))
    }

    private suspend fun createDraftWithModule(): TherapyAssetFixture {
        val draftResult = therapyContentRepository.createDraft(
            TherapySession(
                authorId = AUTHOR_ID,
                title = "Grounding Through Color",
                description = "A guided breathing and drawing exercise.",
                intensity = TherapyIntensity.GENTLE,
                locale = "en-KE",
                tagline = "Let each stroke be a breath",
                status = TherapyContentStatus.DRAFT,
                version = 1,
                therapeuticPriority = TherapeuticPriority.MENTAL_HEALTH,
                goalTags = setOf(TherapyGoal.GROUNDING),
            )
        )
        val sessionId = assertIs<ResultType.Success<TherapySessionId>>(draftResult).data

        val moduleResult = therapyContentRepository.addModule(
            therapySessionId = sessionId,
            module = TherapyModule(
                orderIndex = 0,
                title = "Grounding Lines",
                goal = "Support focused attention.",
                instructions = "Draw one slow line for each breath.",
                whyThisHelps = "Slow creative movement can support grounding.",
                modality = TherapyModality.DRAWING,
                estimatedDurationSeconds = 180,
                isSkippable = false,
                isRepeatable = true,
            ),
        )
        val moduleId = assertIs<ResultType.Success<TherapyModuleId>>(moduleResult).data
        return TherapyAssetFixture(sessionId = sessionId, moduleId = moduleId)
    }

    private suspend fun loadSession(sessionId: TherapySessionId): TherapySession {
        val result = therapyContentRepository.getTherapySessionById(sessionId)
        return assertIs<ResultType.Success<TherapySession>>(result).data
    }

    private suspend fun transition(
        sessionId: TherapySessionId,
        expectedStatus: TherapyContentStatus,
        targetStatus: TherapyContentStatus,
        transitionedAt: Instant,
    ) {
        val result = therapyContentRepository.transitionStatus(sessionId, expectedStatus, targetStatus, transitionedAt)
        assertIs<ResultType.Success<Unit>>(result)
    }

    private fun confirmationRequest(
        fixture: TherapyAssetFixture,
        objectId: UUID,
        sha256: String,
    ): ConfirmTherapyAssetUploadRequest = ConfirmTherapyAssetUploadRequest(
        therapySessionId = fixture.sessionId,
        therapyModuleId = fixture.moduleId,
        role = TherapyAssetRole.PRIMARY_MEDIA,
        mediaType = TherapyMediaType.IMAGE,
        storageKey = "therapy-content/${fixture.sessionId.value}/modules/${fixture.moduleId.value}/$objectId",
        mimeType = "image/png",
        sizeBytes = ASSET_SIZE_BYTES,
        sha256 = sha256,
        locale = "en-KE",
        altText = "A calming blue grounding pattern.",
    )

    private fun resetDatabase() {
        transaction(database) {
            SchemaUtils.drop(
                TherapyAssetTable,
                TherapySessionCultureTagTable,
                TherapySessionContraindicationTable,
                TherapySessionGoalTable,
                TherapyModuleTable,
                TherapySessionTable,
                SocialLinkTable,
                SocialPlatformTable,
                UserTable,
            )

            SchemaUtils.create(
                UserTable,
                SocialPlatformTable,
                SocialLinkTable,
                TherapySessionTable,
                TherapyModuleTable,
                TherapyAssetTable,
                TherapySessionGoalTable,
                TherapySessionContraindicationTable,
                TherapySessionCultureTagTable,
            )

            insertAuthor(AUTHOR_ID, "therapy-author", "therapy-author@example.com")
            insertAuthor(OTHER_AUTHOR_ID, "another-author", "another-author@example.com")
        }
    }

    private fun insertAuthor(id: UserId, name: String, email: String) {
        UserTable.insert { row ->
            row[UserTable.id] = id.value
            row[UserTable.accountName] = name
            row[UserTable.emailAddress] = email
            row[UserTable.firstName] = "Therapy"
            row[UserTable.lastName] = "Author"
            row[UserTable.about] = null
            row[UserTable.tagline] = null
            row[UserTable.profileUrl] = null
            row[UserTable.backgroundUrl] = null
            row[UserTable.birthDate] = LocalDate.parse("1990-01-01")
            row[UserTable.userType] = UserType.PSYCHOLOGIST.code
            row[UserTable.emailOptIn] = false
            row[UserTable.isPrivate] = true
            row[UserTable.isAnonymous] = false
            row[UserTable.isActive] = true
            row[UserTable.createdAt] = CREATED_AT
            row[UserTable.updatedAt] = CREATED_AT
        }
    }

    private data class TherapyAssetFixture(
        val sessionId: TherapySessionId,
        val moduleId: TherapyModuleId,
    )

    private class FakeTherapyAssetObjectStorage : TherapyAssetObjectStorage {
        private val objects = mutableMapOf<String, TherapyStoredObject>()
        val inspectedStorageKeys = mutableListOf<String>()
        val downloadedStorageKeys = mutableListOf<String>()
        val deletedStorageKeys = mutableSetOf<String>()

        fun put(request: ConfirmTherapyAssetUploadRequest, storedSha256: String = request.sha256) {
            objects[request.storageKey] = TherapyStoredObject(
                storageKey = request.storageKey,
                mimeType = request.mimeType,
                sizeBytes = request.sizeBytes,
                sha256 = storedSha256,
            )
        }

        override suspend fun inspectObject(
            storageKey: String,
            expectedBytes: Long,
        ): ResultType<TherapyStoredObject, DataError> {
            inspectedStorageKeys += storageKey
            return objects[storageKey]?.let { ResultType.Success(it) } ?: ResultType.Failure(DataError.NotFound)
        }

        override suspend fun createDownloadGrant(
            storageKey: String,
        ): ResultType<TherapyAssetDownloadGrant, DataError> {
            if (storageKey !in objects) return ResultType.Failure(DataError.NotFound)
            downloadedStorageKeys += storageKey
            return ResultType.Success(
                TherapyAssetDownloadGrant(
                    downloadUrl = downloadUrl(storageKey),
                    expiresAt = DOWNLOAD_EXPIRES_AT,
                )
            )
        }

        override suspend fun deleteObject(storageKey: String): ResultType<Unit, DataError> {
            deletedStorageKeys += storageKey
            objects.remove(storageKey)
            return ResultType.Success(Unit)
        }

        fun downloadUrl(storageKey: String): String =
            "https://assets.artnovax.test/${storageKey.substringAfterLast('/')}"
    }

    companion object {
        private val postgres = PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("artnovax_asset_test")
            .withUsername("artnovax_test")
            .withPassword("artnovax_test")

        private lateinit var database: Database

        private val AUTHOR_ID = UserId(UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"))
        private val OTHER_AUTHOR_ID = UserId(UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd"))
        private val FIRST_OBJECT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb")
        private val SECOND_OBJECT_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc")
        private const val ASSET_SIZE_BYTES = 1_024L
        private val FIRST_SHA256 = "a".repeat(64)
        private val SECOND_SHA256 = "b".repeat(64)

        private val CREATED_AT = Instant.parse("2026-08-06T19:30:00Z")
        private val REVIEWED_AT = Instant.parse("2026-08-06T19:40:00Z")
        private val PUBLISHED_AT = Instant.parse("2026-08-06T19:50:00Z")
        private val ARCHIVED_AT = Instant.parse("2026-08-06T19:55:00Z")
        private val DOWNLOAD_EXPIRES_AT = Instant.parse("2026-08-06T20:00:00Z")
        private val CLOCK = Clock.fixed(CREATED_AT, ZoneOffset.UTC)

        @JvmStatic
        @BeforeClass
        fun startPostgres() {
            postgres.start()
            database = Database.connect(
                url = postgres.jdbcUrl,
                driver = "org.postgresql.Driver",
                user = postgres.username,
                password = postgres.password,
            )
            TransactionManager.manager.defaultIsolationLevel = Connection.TRANSACTION_SERIALIZABLE
        }

        @JvmStatic
        @AfterClass
        fun stopPostgres() {
            postgres.stop()
        }
    }
}
