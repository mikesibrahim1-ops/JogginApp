package com.example.joggingapp

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteRulesTest {

    private fun reason(outgoing: String? = null, idle: Boolean = true) =
        InviteRules.blockReason("peach", outgoing?.let { OutgoingRunInvite("i", listOf(Invitee(it, it)), 0) }, idle)

    @Test fun `any buddy can be invited, sharing or not`() = assertNull(reason())

    @Test fun `my invite to them is waiting`() =
        assertEquals(InviteBlock.WAITING_ON_THIS, reason(outgoing = "peach"))

    @Test fun `an invite to someone else is out`() =
        assertEquals(InviteBlock.OTHER_INVITE_OUT, reason(outgoing = "other"))

    @Test fun `already on an activity`() =
        assertEquals(InviteBlock.BUSY, reason(idle = false))

    @Test fun `waiting on a buddy who is one of several invited`() {
        val group = OutgoingRunInvite("i", listOf(Invitee("plum", "Plum"), Invitee("peach", "Peach")), 0)
        assertEquals(InviteBlock.WAITING_ON_THIS, InviteRules.blockReason("peach", group, true))
        val answered = group.answered("peach", InviteAnswer.ACCEPTED)
        assertEquals(InviteBlock.OTHER_INVITE_OUT, InviteRules.blockReason("peach", answered, true))
    }

    // ── runsWith ──

    private val partnerPts = listOf(Point(51.0, 0.0, 1L, 0f), Point(51.001, 0.0, 2L, 0f))

    private fun route(id: String, ts: Long, name: String? = null, partnerId: String? = null, withBuddy: Boolean = true) =
        SavedRoute(id, emptyList(), 0f, 0f, 0f, 0f, ts,
            buddyPoints = if (withBuddy) partnerPts else null, buddyName = name, partnerAppId = partnerId)

    @Test fun `matches by App ID, newest first`() {
        val routes = listOf(route("a", 1, "Peach", "peach"), route("b", 3, "Peach", "peach"), route("c", 2, "Peach", "other"))
        assertEquals(listOf("b", "a"), InviteRules.runsWith(routes, "peach", "Peach").map { it.id })
    }

    @Test fun `older saves match by name, ignoring case and spaces`() {
        val routes = listOf(route("old", 1, " peach "), route("x", 2, "Plum"))
        assertEquals(listOf("old"), InviteRules.runsWith(routes, "peach", "Peach").map { it.id })
    }

    @Test fun `an App ID beats a matching name`() {
        // Someone else who happens to have the same name.
        val routes = listOf(route("same-name", 1, "Peach", "someone-else"))
        assertEquals(emptyList<String>(), InviteRules.runsWith(routes, "peach", "Peach").map { it.id })
    }

    @Test fun `solo activities and blank names never match`() {
        val routes = listOf(route("solo", 1, "Peach", withBuddy = false), route("blank", 2, ""))
        assertEquals(emptyList<String>(), InviteRules.runsWith(routes, "peach", "").map { it.id })
        assertEquals(emptyList<String>(), InviteRules.runsWith(routes.take(1), "peach", "Peach").map { it.id })
    }

    // ── the saved field ──

    @Test fun `older saves load without a partner id`() {
        val json = """{"id":"1","points":[],"avgSpeed":0,"minSpeed":0,"maxSpeed":0,"calories":0,"timestamp":5,"buddyName":"Peach"}"""
        val r = Gson().fromJson(json, SavedRoute::class.java)
        assertNull(r.partnerAppId)
        assertEquals("Peach", r.buddyName)
    }

    @Test fun `partner id survives a save and load`() {
        val r = route("1", 5, "Peach", "peach")
        assertEquals("peach", Gson().fromJson(Gson().toJson(r), SavedRoute::class.java).partnerAppId)
    }

    // ── multiwalk saves (V1.77) ──

    @Test fun `a multiwalk save matches every partner in it`() {
        val r = SavedRoute("m", emptyList(), 0f, 0f, 0f, 0f, 9,
            buddyPoints = partnerPts, buddyName = "Plum", partnerAppId = "plum",
            groupRoutes = listOf(PartnerRoute("plum", "Plum", partnerPts), PartnerRoute("peach", "Peach", partnerPts)))
        assertEquals(listOf("m"), InviteRules.runsWith(listOf(r), "peach", "Peach").map { it.id })
        assertEquals(listOf("m"), InviteRules.runsWith(listOf(r), "plum", "Plum").map { it.id })
    }

    @Test fun `partner routes fall back to the single older one`() {
        val old = route("o", 1, "Peach", "peach")
        assertEquals(listOf("peach"), partnerRoutesOf(old).map { it.appId })
        val solo = route("s", 1, "Peach", withBuddy = false)
        assertEquals(emptyList<PartnerRoute>(), partnerRoutesOf(solo))
    }

    @Test fun `group routes survive a save and load, older saves have none`() {
        val r = SavedRoute("m", emptyList(), 0f, 0f, 0f, 0f, 9, groupRoutes = listOf(PartnerRoute("peach", "Peach", partnerPts)))
        val back = Gson().fromJson(Gson().toJson(r), SavedRoute::class.java)
        assertEquals(listOf("Peach"), back.groupRoutes?.map { it.name })
        val older = Gson().fromJson("""{"id":"1","points":[],"avgSpeed":0,"minSpeed":0,"maxSpeed":0,"calories":0,"timestamp":5}""", SavedRoute::class.java)
        assertNull(older.groupRoutes)
    }
}
