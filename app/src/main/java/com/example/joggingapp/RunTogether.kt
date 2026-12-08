package com.example.joggingapp

/** A message in the "run together" handshake between two buddies. */
enum class RunSignalKind(val wire: String) {
    INVITE("invite"), ACCEPT("accept"), DECLINE("decline"), CANCEL("cancel");

    companion object {
        fun fromWire(value: String?): RunSignalKind? = values().firstOrNull { it.wire == value }
    }
}

/** One received handshake message. [activityType] uses the app's 0 walk / 1 run / 2 cycle. */
data class RunSignal(
    val id: String,
    val fromAppId: String,
    val fromName: String,
    val kind: RunSignalKind,
    val inviteId: String,
    val activityType: Int,
    val at: Long,
    /** Multiwalk (V1.77): everyone the host invited, so members can find each other. */
    val group: List<String> = emptyList()
)

enum class InviteAnswer { PENDING, ACCEPTED, DECLINED }

/** One buddy I invited, and their answer so far. */
data class Invitee(val appId: String, val name: String, val answer: InviteAnswer = InviteAnswer.PENDING)

/** The invite I sent (to one buddy, or several for a multiwalk) and am waiting on. */
data class OutgoingRunInvite(
    val inviteId: String,
    val invitees: List<Invitee>,
    val activityType: Int
) {
    val pending: List<Invitee> get() = invitees.filter { it.answer == InviteAnswer.PENDING }
    val joined: List<Invitee> get() = invitees.filter { it.answer == InviteAnswer.ACCEPTED }
    /** Everyone has answered: nothing left to wait for. */
    val finished: Boolean get() = pending.isEmpty()
    fun isPending(appId: String): Boolean = pending.any { it.appId == appId }

    /** [appId]'s answer recorded; a later answer from them, or a stranger's, changes nothing. */
    fun answered(appId: String, answer: InviteAnswer): OutgoingRunInvite =
        copy(invitees = invitees.map { if (it.appId == appId && it.answer == InviteAnswer.PENDING) it.copy(answer = answer) else it })
}

/** Most buddies one multiwalk invite can go to (5 people with me). */
const val MULTIWALK_MAX_INVITEES = 4

/** A one-shot request for the UI to start tracking. */
data class RunStart(val activityType: Int, val at: Long)

/** A short result line for the inviter. */
data class RunNotice(val kind: Kind, val buddyName: String) {
    enum class Kind { DECLINED, NO_ANSWER, SEND_FAILED }
}

/** Pure handshake decisions. Android/Firebase-free → JVM-testable. */
object RunTogether {

    enum class Action { IGNORE, SHOW_INVITE, ACCEPT_CROSSED_INVITE, OUTGOING_ACCEPTED, OUTGOING_DECLINED, INCOMING_CANCELLED }

    fun decide(
        signal: RunSignal,
        outgoing: OutgoingRunInvite?,
        incoming: RunSignal?,
        nowMs: Long
    ): Action = when (signal.kind) {
        RunSignalKind.INVITE -> when {
            // Sent while one of us was offline: nobody is still waiting on it.
            nowMs - signal.at > BuddyConstants.RUN_INVITE_TTL_MS -> Action.IGNORE
            // We both tapped: each has already agreed, so go straight to the run.
            outgoing?.isPending(signal.fromAppId) == true -> Action.ACCEPT_CROSSED_INVITE
            else -> Action.SHOW_INVITE
        }
        // Only someone I invited, and only once.
        RunSignalKind.ACCEPT ->
            if (outgoing?.inviteId == signal.inviteId && outgoing.isPending(signal.fromAppId)) Action.OUTGOING_ACCEPTED else Action.IGNORE
        RunSignalKind.DECLINE ->
            if (outgoing?.inviteId == signal.inviteId && outgoing.isPending(signal.fromAppId)) Action.OUTGOING_DECLINED else Action.IGNORE
        // Only the buddy who sent the invite can withdraw it.
        RunSignalKind.CANCEL ->
            if (incoming?.inviteId == signal.inviteId && incoming.fromAppId == signal.fromAppId) Action.INCOMING_CANCELLED else Action.IGNORE
    }
}

/**
 * Why a buddy can't be invited right now, for the Buddy Link invite button (V1.76). Pure, so
 * JVM-testable; the button stays visible and a tap explains instead of opening the send box.
 */
enum class InviteBlock { WAITING_ON_THIS, OTHER_INVITE_OUT, BUSY }

object InviteRules {
    /**
     * Null when [buddyAppId] can be invited now. The share switches don't matter: agreeing to
     * walk together switches sharing on for that walk only (BuddyLinkController.beginRunTogether).
     */
    fun blockReason(buddyAppId: String, outgoing: OutgoingRunInvite?, activityIdle: Boolean): InviteBlock? = when {
        outgoing?.isPending(buddyAppId) == true -> InviteBlock.WAITING_ON_THIS
        outgoing != null -> InviteBlock.OTHER_INVITE_OUT
        !activityIdle -> InviteBlock.BUSY
        else -> null
    }

    /**
     * My saved activities done together with this buddy, newest first. Saves from V1.76 on carry
     * the buddy's App ID; older ones only their name, so those match by name (case ignored).
     */
    fun runsWith(routes: List<SavedRoute>, buddyAppId: String, buddyName: String): List<SavedRoute> =
        routes.filter { r ->
            r.groupRoutes?.any { it.appId == buddyAppId } == true ||
            r.buddyPoints != null && when {
                r.partnerAppId != null -> r.partnerAppId == buddyAppId
                else -> buddyName.isNotBlank() && r.buddyName?.trim().equals(buddyName.trim(), ignoreCase = true)
            }
        }.sortedByDescending { it.timestamp }
}

/**
 * SECURITY (audit run-4): a multiwalk invite tells each invitee who else is in it, but not as
 * App IDs. Everyone except the host and the recipient is sent as a one-way code tied to this
 * invite: the recipient can recognise its own buddies among them (it knows their App IDs) but
 * can't learn the App ID of anyone it doesn't already know. Same 32-hex shape as an App ID,
 * so the server rule (groupOk) is unchanged.
 */
object MultiwalkGroup {
    fun mask(inviteId: String, appId: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest("joggin-multiwalk:$inviteId:$appId".toByteArray())
            .joinToString("") { "%02x".format(it) }.take(32)

    /** The list sent to [recipient]: the host and the recipient as they are, the rest masked. */
    fun forRecipient(all: List<String>, inviteId: String, host: String?, recipient: String): List<String> =
        all.map { if (it == host || it == recipient) it else mask(inviteId, it) }

    /** Is [appId] in [group]? Matches both new masked lists and older apps' plain ones. */
    fun contains(group: List<String>, inviteId: String, appId: String): Boolean {
        val masked = mask(inviteId, appId)
        return group.any { it == appId || it == masked }
    }
}
