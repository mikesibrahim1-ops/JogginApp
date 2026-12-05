package com.example.joggingapp

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * An inert [BuddyRepository] used before Firebase is configured (or if the backend
 * is intentionally disabled). Every observation emits an empty/unavailable value and
 * every action returns BACKEND_UNAVAILABLE, so the rest of the app can be built and
 * run against a working (but no-op) repository. This guarantees the core app is never
 * blocked by Buddy Link (Req 10) and lets Phase 3–4 UI develop before Phase 2.4.
 */
object NoOpBuddyRepository : BuddyRepository {

    private fun <T> unavailable(): BuddyResult<T> =
        BuddyResult.Failure(BuddyResult.Reason.BACKEND_UNAVAILABLE)

    override fun observeAvailability(): Flow<Boolean> = flowOf(false)

    override suspend fun ensureSession(appId: String): BuddyResult<Unit> = unavailable()

    override suspend fun updateMyUser(
        displayName: String?, photoRef: String?, buddyEnabled: Boolean?,
        gpsOn: Boolean?, sharing: Boolean?, fcmToken: String?, shareMode: BuddyShareMode?
    ): BuddyResult<Unit> = unavailable()

    override suspend fun refreshFcmToken(): BuddyResult<Unit> = unavailable()

    override suspend fun requestLink(targetAppId: String, fromName: String?): BuddyResult<Unit> = unavailable()
    override suspend fun acceptInvite(fromAppId: String, fromName: String?): BuddyResult<InviteOutcome> = unavailable()
    // No session concept → never triggers the launch-time session retry.
    override fun needsSession(): Boolean = false
    override suspend fun acceptLink(linkId: String): BuddyResult<Unit> = unavailable()
    override suspend fun declineLink(linkId: String): BuddyResult<Unit> = unavailable()
    override suspend fun removeLink(linkId: String): BuddyResult<Unit> = unavailable()

    override fun observeBuddies(): Flow<List<BuddyView>> = flowOf(emptyList())
    override fun observePendingRequests(): Flow<List<BuddyLink>> = flowOf(emptyList())
    override fun observeBuddyTrail(buddyAppId: String, sinceMs: Long): Flow<List<BuddyTrailPoint>> = flowOf(emptyList())
    override fun observeWatchers(): Flow<List<BuddyUser>> = flowOf(emptyList())

    override suspend fun blockUser(appId: String, name: String): BuddyResult<Unit> = unavailable()
    override suspend fun reportUser(appId: String, name: String, reason: ReportReason): BuddyResult<Unit> =
        unavailable()
    override suspend fun unblockUser(appId: String): BuddyResult<Unit> = unavailable()
    override fun observeBlocked(): Flow<Map<String, String>> = flowOf(emptyMap())

    override suspend fun writeMyLocation(
        lat: Double, lon: Double, atMs: Long, appendTrail: Boolean
    ): BuddyResult<Unit> = unavailable()
    override suspend fun requestBuddyLocation(buddyAppId: String): BuddyResult<Unit> = unavailable()
    override fun observeLocationRequests(): Flow<List<String>> = flowOf(emptyList())

    override suspend fun sendCheer(buddyAppId: String, fromName: String?): BuddyResult<Unit> = unavailable()
    override fun observeCheers(): Flow<List<BuddyCheer>> = flowOf(emptyList())

    override suspend fun sendRunSignal(
        buddyAppId: String, kind: RunSignalKind, inviteId: String, activityType: Int, fromName: String?,
        group: List<String> 
    ): BuddyResult<Unit> = unavailable()
    override fun observeRunSignals(): Flow<List<RunSignal>> = flowOf(emptyList())

    override suspend fun setShareWith(linkId: String, on: Boolean): BuddyResult<Unit> = unavailable()

    override suspend fun myMemberSince(): Long = 0L
    override suspend fun setMyPhoto(jpegBase64: String?): BuddyResult<Unit> = unavailable()
    override fun observeBuddyPhoto(buddyAppId: String): Flow<String?> = flowOf(null)

    override suspend fun createShareLink(label: String?): BuddyResult<ShareLink> = unavailable()
    override suspend fun writeShareFix(
        token: String, lat: Double, lon: Double, atMs: Long, expiresAtMs: Long, label: String?
    ): BuddyResult<Unit> = unavailable()
    override suspend fun revokeShareLink(token: String): BuddyResult<Unit> = unavailable()

    override suspend fun myUsername(): BuddyResult<MyUsername> = unavailable()
    override suspend fun goPublic(name: String, jpegBase64: String?, stats: BadgeStats?): BuddyResult<Unit> = unavailable()
    override suspend fun goPrivate(): BuddyResult<Unit> = unavailable()
    override suspend fun refreshPublicProfile(jpegBase64: String?, stats: BadgeStats?): BuddyResult<Unit> = unavailable()
    override suspend fun findPublicUser(name: String): BuddyResult<PublicProfile?> = unavailable()
    override suspend fun deleteAllMyData(): BuddyResult<Unit> = unavailable()
    override suspend fun isRetired(appId: String): Boolean = false
    override suspend fun pruneMyTrail(olderThanMs: Long): BuddyResult<Int> = unavailable()
    override suspend fun pruneMyLocation(olderThanMs: Long): BuddyResult<Boolean> = unavailable()
}
