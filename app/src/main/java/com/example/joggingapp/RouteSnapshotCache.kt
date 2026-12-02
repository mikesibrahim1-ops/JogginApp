package com.example.joggingapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Cache for the static route-map snapshots shown on Activity History cards.
 *
 * Two tiers, sized for the WHOLE list (the reverted 8-entry LRU thrashed on 40+ routes
 * and caused the scroll jank):
 *  - In-memory [LruCache] of 64 entries — big enough to hold every card's bitmap so a
 *    scrolled-back card hits memory with ZERO main-thread decode or generation.
 *  - Disk JPEGs under cacheDir/route_snapshots, keyed by route.id + size + version, so
 *    snapshots survive restarts and are generated exactly once, ever.
 *
 * [getOrGenerate] runs on [Dispatchers.IO]; disk decode happens off the main thread and
 * the decoded bitmap is promoted to memory. [peek] is a synchronous memory-only hit the
 * Composable uses to show an already-decoded bitmap instantly. The Composable NEVER
 * decodes or generates on the main thread.
 */
object RouteSnapshotCache {

    private const val LRU_MAX_ENTRIES = 64
    private const val DISK_CACHE_DIR = "route_snapshots"
    private const val JPEG_QUALITY = 85
    private const val VERSION = "v3"   // v2: no line across a pause; v3: frame file for the scrub dot

    private val memCache = LruCache<String, Bitmap>(LRU_MAX_ENTRIES)
    private val frames = LruCache<String, SnapshotFrame>(LRU_MAX_ENTRIES)

    /** Where places fall on the image for [key], once it has been loaded or made. */
    fun frame(key: String): SnapshotFrame? = frames.get(key)

    /**
     * Stable cache key: route id + target pixel size + route-line colour + schema version.
     * The route colour is part of the key so switching theme regenerates the snapshot with
     * the new on-theme line instead of serving a stale image rendered in the old colour.
     */
    fun keyFor(routeId: String, widthPx: Int, heightPx: Int, routeColorArgb: Int): String =
        "${safeId(routeId)}_${widthPx}x${heightPx}_${Integer.toHexString(routeColorArgb)}_$VERSION"

    // SECURITY (2026-12-02): the key is a file name, and a restored backup can hold any route id.
    private fun safeId(id: String): String =
        if (id.matches(Regex("[A-Za-z0-9-]{1,64}"))) id
        else java.security.MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** Synchronous memory-only lookup. Safe on the main thread (no I/O, no decode). */
    fun peek(key: String): Bitmap? = memCache.get(key)

    /**
     * Return a snapshot bitmap for [route] at [widthPx] x [heightPx], generating and
     * caching it (memory + disk) on first use. Runs on [Dispatchers.IO]; the one-time
     * MapView render inside [RouteMapSnapshot.generate] hops to the main thread itself.
     *
     * Returns null when a real map image can't be produced (<2 points, or offline +
     * uncached) so the caller keeps the RouteThumbnail line fallback.
     */
    suspend fun getOrGenerate(
        context: Context,
        route: SavedRoute,
        widthPx: Int,
        heightPx: Int,
        routeColorArgb: Int
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0) return null
        val key = keyFor(route.id, widthPx, heightPx, routeColorArgb)

        // (a) memory
        memCache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            // Re-check memory after the dispatcher hop (another caller may have filled it).
            memCache.get(key)?.let { return@withContext it }

            // (b) disk
            val file = diskFile(context, key)
            if (file.exists()) {
                val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                if (decoded != null) {
                    readFrame(file)?.let { frames.put(key, it) }
                    memCache.put(key, decoded)
                    return@withContext decoded
                }
                // Corrupt/partial file — drop it and regenerate.
                file.delete()
            }

            // (c) generate (allowed to fetch tiles from the network, one time)
            val generated = RouteMapSnapshot.generate(context, route, widthPx, heightPx, routeColorArgb)
                ?: return@withContext null

            writeDisk(file, generated.bitmap)
            runCatching { frameFile(file).writeText(generated.frame.encode()) }
            frames.put(key, generated.frame)
            memCache.put(key, generated.bitmap)
            generated.bitmap
        }
    }

    private fun diskFile(context: Context, key: String): File {
        val dir = File(context.cacheDir, DISK_CACHE_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$key.jpg")
    }

    private fun frameFile(image: File) = File(image.parentFile, image.nameWithoutExtension + ".frame")

    private fun readFrame(image: File): SnapshotFrame? =
        runCatching { SnapshotFrame.decode(frameFile(image).readText()) }.getOrNull()

    private fun writeDisk(file: File, bitmap: Bitmap) {
        runCatching {
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
        }
    }
}
