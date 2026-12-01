package com.example.joggingapp

import java.util.Locale

/** The rules for usernames. The same ones are enforced by firestore.rules. Android-free. */
object Usernames {
    const val MAX_LENGTH = 20
    private val shape = Regex("^[a-z0-9_]{3,$MAX_LENGTH}$")
    private val reserved = setOf(
        "admin", "administrator", "joggin", "support", "moderator", "official", "help", "system"
    )

    /** The lookup key for what was typed ("@Mike_1 " → "mike_1"), or null if it isn't allowed. */
    fun key(input: String): String? =
        clean(input).lowercase(Locale.ROOT).takeIf { shape.matches(it) && it !in reserved }

    /** What was typed, without spaces around it or a leading @; capitals are kept. */
    fun clean(input: String): String = input.trim().removePrefix("@")
}

/** My permanent username, if I have claimed one, and whether others can find me by it. */
data class MyUsername(val name: String?, val isPublic: Boolean)

/** Why someone was reported; the lower-case names are the values the rules accept. */
enum class ReportReason { NAME, PICTURE, HARASSMENT, OTHER }

/** Everything a search shows about a public user. */
data class PublicProfile(val appId: String, val username: String, val jpeg: String?)
