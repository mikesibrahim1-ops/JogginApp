package com.example.joggingapp

import java.util.Locale

/** The rules for usernames. The same ones are enforced by firestore.rules. Android-free. */
object Usernames {
    const val MAX_LENGTH = 20
    private val shape = Regex("^[a-z0-9_]{3,$MAX_LENGTH}$")

    // These three lists are repeated in firestore.rules; UsernamesTest fails if they differ.
    // Names that would pass for the app itself.
    internal const val SYSTEM = "admin|administrator|joggin|support|moderator|official|help|system"
    // Refused wherever they appear, even inside another word.
    internal const val ANYWHERE =
        "f+u+c+k+|phuck|f+u+k+(er|ing|off|you)|s+h+i+t+|c+u+n+t+|bitch|biatch|wank|bollock|bastard|asshole|arsehole|" +
        "dickhead|cocksuck|motherf|whore|slut|pussy|penis|vagina|porn|nigg|n1gg|faggot|retard|pedophil|paedo|" +
        "rapist|nazi|hitler|kkk|blowjob|handjob|jizz|dildo|orgasm|masturbat|bukkake|creampie|deepthroat|" +
        "hentai|milf|xxx|incest|bestiality|boob|piss|wetback|jackoff|jerkoff|buttplug|" +
        "malaka|gamoto|gamies|gamimen|poutan|putan|pousti|arxidi|archidi|kariol|" +
        "israel|jew"
    // Refused only as a word of their own ("big_ass", "ass99"), as they sit inside innocent ones.
    internal const val WHOLE =
        "ass|arse|anal|anus|cock|dick|prick|knob|fag|rape|sex|sexy|cum|tit|titty|titties|nude|homo|dyke|" +
        "twat|shag|boner|pedo|spic|chink|kike|coon|gook|paki|tranny|beaner|spastic|spaz|crap|damn|" +
        "piss|tosser|slag|hoe|skank|mouni|skata|kavla|gamw"

    private val system = Regex(SYSTEM)
    private val anywhere = Regex(ANYWHERE)
    private val whole = Regex("_($WHOLE)s?_")
    private val digits = Regex("[0-9]+")
    private val separators = Regex("[_0-9]")

    /** The lookup key for what was typed ("@Mike_1 " → "mike_1"), or null if it isn't that shape. */
    fun key(input: String): String? =
        clean(input).lowercase(Locale.ROOT).takeIf { shape.matches(it) }

    /**
     * May [key] be claimed? Looks through digits used as letters and underscores between letters.
     * Names kept for particular people are only checked by the server, which knows who they are.
     */
    fun allowed(key: String): Boolean {
        val leet = key.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a')
            .replace('5', 's').replace('7', 't').replace('8', 'b')
        val flat = key.replace(separators, "")
        val leetFlat = leet.replace(separators, "")
        val words = "_${key.replace(digits, "_")}_${leet.replace(digits, "_")}_${flat}_${leetFlat}_"
            .replace("jewel", "")
        return !system.matches(flat) && !system.matches(leetFlat) &&
            !anywhere.containsMatchIn(words) && !whole.containsMatchIn(words)
    }

    /** What was typed, without spaces around it or a leading @; capitals are kept. */
    fun clean(input: String): String = input.trim().removePrefix("@")
}

/** My permanent username, if I have claimed one, and whether others can find me by it. */
data class MyUsername(val name: String?, val isPublic: Boolean)

/** Why someone was reported; the lower-case names are the values the rules accept. */
enum class ReportReason { NAME, PICTURE, HARASSMENT, OTHER }

/** Everything a search shows about a public user. */
data class PublicProfile(val appId: String, val username: String, val jpeg: String?, val stats: BadgeStats? = null)

/** The "badge of honour": walking and running totals only. No routes, places or dates. */
data class BadgeStats(val km: Int, val activities: Int, val achievements: Int) {
    fun toMap(): Map<String, Int> = mapOf("km" to km, "activities" to activities, "achievements" to achievements)

    companion object {
        /** Reads what the server holds; anything missing or of the wrong type is no badge. */
        fun from(value: Any?): BadgeStats? {
            val map = value as? Map<*, *> ?: return null
            fun number(key: String) = (map[key] as? Long ?: (map[key] as? Int)?.toLong())
                ?.takeIf { it in 0..1_000_000 }?.toInt()
            return BadgeStats(number("km") ?: return null, number("activities") ?: return null,
                number("achievements") ?: return null)
        }
    }
}

/**
 * Totals from my own saved activities. Hand-drawn routes and anything that includes cycling are
 * left out, so cycling counts towards none of the three numbers. Kilometres are rounded down.
 */
fun badgeStats(routes: List<SavedRoute>): BadgeStats {
    val onFoot = routes.filter { r ->
        val types = r.activityTypes?.takeIf { it.isNotEmpty() } ?: listOf(r.activityType)
        !r.isManual && types.all { it == 0 || it == 1 }
    }
    return BadgeStats(
        km = onFoot.sumOf { calcDistanceKm(it.points).toDouble() }.toInt(),
        activities = onFoot.size,
        achievements = evaluateAchievements(onFoot).count { it.earnedDate != null }
    )
}
