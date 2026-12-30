package com.example.domain.sync

/**
 * Pluggable synchronization boundary allowing a future cloud backend and multi-device sync
 * to be attached without rewriting core study, question bank, or unlock logic.
 *
 * The initial personal Android-only release uses [LocalOnlySyncEngine].
 */
interface SyncEngine {
    val isCloudSyncEnabled: Boolean
    suspend fun onEntityChanged(entityType: String, entityId: String, operation: String)
    suspend fun syncNow(): Result<Unit>
}

class LocalOnlySyncEngine : SyncEngine {
    override val isCloudSyncEnabled: Boolean = false

    override suspend fun onEntityChanged(entityType: String, entityId: String, operation: String) {
        // Intentionally no-op in personal local-only v1. Room is the authoritative store.
    }

    override suspend fun syncNow(): Result<Unit> = Result.success(Unit)
}
