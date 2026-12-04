package com.example.joggingapp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

data class SavedRoute(
    val id: String,
    val points: List<Point>,
    val avgSpeed: Float,
    val minSpeed: Float,
    val maxSpeed: Float,
    val calories: Float,
    val timestamp: Long,
    val activityType: Int = 0,  // 0=Walk, 1=Run, 2=Cycle (primary/last used)
    val steps: Int = 0,
    val activityTypes: List<Int>? = null,  // null for routes saved before blend feature
    val title: String? = null,  // user-editable run title; null = show default label
    // V1.71 run together: the buddy's route during this activity, drawn dotted. Null otherwise
    // (and for every older save: Gson leaves a missing field null).
    val buddyPoints: List<Point>? = null,
    val buddyName: String? = null,
    // Metres climbed / descended. Null when no height was recorded (all older saves).
    val elevGain: Float? = null,
    val elevLoss: Float? = null,
    // When this activity was first shared. Null if never (and for every older save).
    val sharedAt: Long? = null,
    // True for a route drawn by hand on the map (ManualRoute.kt). Null for tracked activities.
    val manual: Boolean? = null,
    // V1.76: the run partner's App ID, so the buddy page can find runs together. Null before.
    val partnerAppId: String? = null,
    // V1.77 multiwalk: every partner's route. The single buddy fields above hold the first one.
    val groupRoutes: List<PartnerRoute>? = null
)

/** One partner's route in an activity done together. [appId] may be null in odd old data. */
data class PartnerRoute(val appId: String?, val name: String, val points: List<Point>)

/** The partner routes to draw for [route]: the multiwalk list, or the single older one. */
fun partnerRoutesOf(route: SavedRoute): List<PartnerRoute> =
    route.groupRoutes?.filter { it.points.size >= 2 }
        ?: route.buddyPoints?.takeIf { it.size >= 2 }
            ?.let { listOf(PartnerRoute(route.partnerAppId, route.buddyName.orEmpty(), it)) }
        ?: emptyList()

/**
 * Versioned backup envelope (backup format v3). Wraps the saved routes, the Buddy Link
 * App ID (so a restored install keeps its original identity and links — Req 2.3, D4),
 * and — new in v3 — the user's exercise data: targets, manual rep log, and completed
 * (achieved) targets.
 *
 * Backward-compatible: [BackupData.parse] accepts
 *   - v3: the full envelope (routes + buddyAppId + exerciseTargets + repLog + completedTargets),
 *   - v2: the envelope without exercise fields (they default to empty lists),
 *   - legacy v1: a bare JSON array of [SavedRoute] with no identity and no exercise data.
 */
data class BackupData(
    val version: Int = CURRENT_VERSION,
    val buddyAppId: String? = null,
    val routes: List<SavedRoute> = emptyList(),
    val exerciseTargets: List<ExerciseTarget> = emptyList(),
    val repLog: List<RepLogEntry> = emptyList(),
    val completedTargets: List<CompletedTarget> = emptyList(),
    // Proof of ownership for buddyAppId on restore (2026-11-24). Absent in older backups.
    val buddyRecoveryKey: String? = null
) {
    companion object {
        const val CURRENT_VERSION = 3

        /**
         * Serialize routes + optional buddy App ID into the current envelope JSON, with
         * no exercise data (used by callers/tests that only back up routes + identity).
         */
        fun toJson(routes: List<SavedRoute>, buddyAppId: String?): String =
            toJson(routes, buddyAppId, emptyList(), emptyList(), emptyList())

        /** Serialize the full v3 envelope: routes + buddy App ID + exercise data. */
        fun toJson(
            routes: List<SavedRoute>,
            buddyAppId: String?,
            exerciseTargets: List<ExerciseTarget>,
            repLog: List<RepLogEntry>,
            completedTargets: List<CompletedTarget>,
            buddyRecoveryKey: String? = null
        ): String =
            Gson().toJson(
                BackupData(CURRENT_VERSION, buddyAppId, routes, exerciseTargets, repLog, completedTargets, buddyRecoveryKey)
            )

        /**
         * Parse a backup file. Accepts the v3 envelope, the v2 envelope (exercise fields
         * absent → empty lists), and a legacy v1 bare array of routes. Returns null only
         * if the input is neither shape / unparseable.
         */
        fun parse(json: String): BackupData? {
            val gson = Gson()
            val trimmed = json.trimStart()
            return try {
                if (trimmed.startsWith("[")) {
                    // Legacy v1: bare array of routes, no identity, no exercise data.
                    val type = object : TypeToken<List<SavedRoute>>() {}.type
                    val routes: List<SavedRoute> = gson.fromJson(json, type) ?: emptyList()
                    BackupData(version = 1, buddyAppId = null, routes = routes)
                } else {
                    // v2/v3 envelope. Gson can leave list fields null via reflection when
                    // a field is absent (e.g. a v2 file has no exercise arrays), so guard
                    // each through a nullable view and coerce to an empty list.
                    val data = gson.fromJson(json, BackupData::class.java) ?: return null
                    @Suppress("USELESS_ELVIS")
                    val safeRoutes: List<SavedRoute> = (data.routes as List<SavedRoute>?) ?: emptyList()
                    @Suppress("USELESS_ELVIS")
                    val safeTargets: List<ExerciseTarget> = (data.exerciseTargets as List<ExerciseTarget>?) ?: emptyList()
                    @Suppress("USELESS_ELVIS")
                    val safeRepLog: List<RepLogEntry> = (data.repLog as List<RepLogEntry>?) ?: emptyList()
                    @Suppress("USELESS_ELVIS")
                    val safeCompleted: List<CompletedTarget> = (data.completedTargets as List<CompletedTarget>?) ?: emptyList()
                    data.copy(
                        routes = safeRoutes,
                        exerciseTargets = safeTargets,
                        repLog = safeRepLog,
                        completedTargets = safeCompleted
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

object RouteStorage {
    private const val KEY = "saved_routes"

    private fun prefs(context: Context) = context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)

    fun saveRoute(context: Context, route: SavedRoute) {
        val gson = Gson()
        val existing = loadRoutes(context).toMutableList()
        // Guard: never store two routes with the same ID (handles restore + recovery races)
        if (existing.any { it.id == route.id }) return
        existing.add(0, route)
        prefs(context).edit().putString(KEY, gson.toJson(existing)).apply()
    }

    /** Swaps the route [oldId] for [route] in one write (editing a manual route). */
    fun replaceRoute(context: Context, oldId: String, route: SavedRoute) {
        val updated = listOf(route) + loadRoutes(context).filterNot { it.id == oldId }
        prefs(context).edit().putString(KEY, Gson().toJson(updated)).apply()
    }

    fun loadRoutes(context: Context): List<SavedRoute> {
        val json = prefs(context).getString(KEY, null) ?: return emptyList()
        val gson = Gson()
        val type = object : TypeToken<List<SavedRoute>>() {}.type
        return try { gson.fromJson(json, type) } catch (e: Exception) { emptyList() }
    }

    fun clearRoutes(context: Context) {
        prefs(context).edit().remove(KEY).apply()
    }

    fun deleteRoute(context: Context, id: String) {
        val gson = Gson()
        val existing = loadRoutes(context).toMutableList()
        val filtered = existing.filterNot { it.id == id }
        prefs(context).edit().putString(KEY, gson.toJson(filtered)).apply()
    }

    /** Renames a saved route. Title is trimmed and capped at [MAX_TITLE_LEN] chars. */
    fun updateRouteTitle(context: Context, id: String, title: String) {
        val gson = Gson()
        val trimmed = title.trim().take(MAX_TITLE_LEN)
        val updated = loadRoutes(context).map {
            if (it.id == id) it.copy(title = trimmed.ifBlank { null }) else it
        }
        prefs(context).edit().putString(KEY, gson.toJson(updated)).apply()
    }

    /** Records that this activity's Share button was used. */
    fun markShared(context: Context, id: String) {
        val updated = loadRoutes(context).map {
            if (it.id == id && it.sharedAt == null) it.copy(sharedAt = System.currentTimeMillis()) else it
        }
        prefs(context).edit().putString(KEY, Gson().toJson(updated)).apply()
    }

    const val MAX_TITLE_LEN = 100
}
