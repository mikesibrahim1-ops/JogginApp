package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunTogetherTest {

    private val now = 1_000_000_000L
    private val outgoing = OutgoingRunInvite("mine", listOf(Invitee("buddy", "Buddy")), 1)

    private fun signal(kind: RunSignalKind, inviteId: String = "mine", at: Long = now, from: String = "buddy") =
        RunSignal("doc", from, "Buddy", kind, inviteId, 1, at)

    private fun decide(s: RunSignal, out: OutgoingRunInvite? = null, inc: RunSignal? = null) =
        RunTogether.decide(s, out, inc, now)

    @Test fun `fresh invite is shown`() =
        assertEquals(RunTogether.Action.SHOW_INVITE, decide(signal(RunSignalKind.INVITE, "theirs")))

    @Test fun `invite at the time limit is still shown`() {
        val s = signal(RunSignalKind.INVITE, "theirs", at = now - BuddyConstants.RUN_INVITE_TTL_MS)
        assertEquals(RunTogether.Action.SHOW_INVITE, decide(s))
    }

    @Test fun `expired invite is ignored`() {
        val s = signal(RunSignalKind.INVITE, "theirs", at = now - BuddyConstants.RUN_INVITE_TTL_MS - 1)
        assertEquals(RunTogether.Action.IGNORE, decide(s))
    }

    @Test fun `invites crossing between the same buddies accept each other`() =
        assertEquals(RunTogether.Action.ACCEPT_CROSSED_INVITE, decide(signal(RunSignalKind.INVITE, "theirs"), outgoing))

    @Test fun `invite from someone else while waiting is still shown`() {
        val s = signal(RunSignalKind.INVITE, "theirs", from = "other")
        assertEquals(RunTogether.Action.SHOW_INVITE, decide(s, outgoing))
    }

    @Test fun `accept and decline only count for my current invite`() {
        assertEquals(RunTogether.Action.OUTGOING_ACCEPTED, decide(signal(RunSignalKind.ACCEPT), outgoing))
        assertEquals(RunTogether.Action.OUTGOING_DECLINED, decide(signal(RunSignalKind.DECLINE), outgoing))
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.ACCEPT, "old"), outgoing))
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.DECLINE, "old"), outgoing))
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.ACCEPT)))
    }

    @Test fun `cancel only clears the invite it refers to`() {
        val incoming = signal(RunSignalKind.INVITE, "theirs")
        assertEquals(RunTogether.Action.INCOMING_CANCELLED, decide(signal(RunSignalKind.CANCEL, "theirs"), inc = incoming))
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.CANCEL, "old"), inc = incoming))
    }

    @Test fun `wire values round trip and unknown values are rejected`() {
        RunSignalKind.values().forEach { assertEquals(it, RunSignalKind.fromWire(it.wire)) }
        assertNull(RunSignalKind.fromWire("nope"))
        assertNull(RunSignalKind.fromWire(null))
    }

    // ── Multiwalk (V1.77) ──

    private val group = OutgoingRunInvite("mine", listOf(Invitee("a", "Ana"), Invitee("b", "Bo"), Invitee("c", "Cy")), 0)

    @Test fun `each invitee's answer counts once`() {
        assertEquals(RunTogether.Action.OUTGOING_ACCEPTED, decide(signal(RunSignalKind.ACCEPT, from = "a"), group))
        val afterA = group.answered("a", InviteAnswer.ACCEPTED)
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.ACCEPT, from = "a"), afterA))
        assertEquals(RunTogether.Action.OUTGOING_DECLINED, decide(signal(RunSignalKind.DECLINE, from = "b"), afterA))
    }

    @Test fun `an answer from someone not invited is ignored`() {
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.ACCEPT, from = "stranger"), group))
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.DECLINE, from = "stranger"), group))
    }

    @Test fun `the invite stays open until everyone has answered`() {
        val step1 = group.answered("a", InviteAnswer.ACCEPTED)
        val step2 = step1.answered("b", InviteAnswer.DECLINED)
        assertEquals(false, step2.finished)
        assertEquals(listOf("c"), step2.pending.map { it.appId })
        val done = step2.answered("c", InviteAnswer.ACCEPTED)
        assertEquals(true, done.finished)
        assertEquals(listOf("a", "c"), done.joined.map { it.appId })
    }

    @Test fun `a later answer does not overwrite the first`() {
        val accepted = group.answered("a", InviteAnswer.ACCEPTED)
        assertEquals(InviteAnswer.ACCEPTED, accepted.answered("a", InviteAnswer.DECLINED).invitees.first().answer)
    }

    @Test fun `an invite crossing from any pending invitee is accepted`() =
        assertEquals(RunTogether.Action.ACCEPT_CROSSED_INVITE, decide(signal(RunSignalKind.INVITE, "theirs", from = "b"), group))

    @Test fun `only the inviter can cancel the invite I was shown`() {
        val incoming = signal(RunSignalKind.INVITE, "theirs", from = "host")
        assertEquals(RunTogether.Action.IGNORE, decide(signal(RunSignalKind.CANCEL, "theirs", from = "other"), inc = incoming))
        assertEquals(RunTogether.Action.INCOMING_CANCELLED, decide(signal(RunSignalKind.CANCEL, "theirs", from = "host"), inc = incoming))
    }

    @Test fun `a signal with no group parses as a one-to-one invite`() =
        assertEquals(emptyList<String>(), signal(RunSignalKind.INVITE).group)
}

class MultiwalkGroupTest {
    private val a = "a".repeat(32); private val b = "b".repeat(32)
    private val c = "c".repeat(32); private val host = "d".repeat(32)

    @org.junit.Test
    fun recipientSeesOnlyHostAndSelfInPlain() {
        val sent = MultiwalkGroup.forRecipient(listOf(a, b, c, host), "inv", host, a)
        org.junit.Assert.assertEquals(listOf(a, MultiwalkGroup.mask("inv", b), MultiwalkGroup.mask("inv", c), host), sent)
        org.junit.Assert.assertFalse(sent.contains(b) || sent.contains(c))
        org.junit.Assert.assertTrue(sent.all { it.matches(Regex("^[0-9a-f]{32}$")) })
    }

    @org.junit.Test
    fun aBuddyIsRecognisedOnlyForTheSameInvite() {
        val sent = MultiwalkGroup.forRecipient(listOf(a, b), "inv", host, a)
        org.junit.Assert.assertTrue(MultiwalkGroup.contains(sent, "inv", b))
        org.junit.Assert.assertFalse(MultiwalkGroup.contains(sent, "other", b))
        org.junit.Assert.assertFalse(MultiwalkGroup.contains(sent, "inv", c))
        // Older apps sent plain App IDs: still understood.
        org.junit.Assert.assertTrue(MultiwalkGroup.contains(listOf(b), "inv", b))
    }
}
