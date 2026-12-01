package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UsernamesTest {

    @Test fun `capitals, spaces and a leading at sign are ignored when looking up`() {
        assertEquals("mike_1", Usernames.key("  @Mike_1 "))
        assertEquals("Mike_1", Usernames.clean("  @Mike_1 "))
    }

    @Test fun `length is 3 to 20`() {
        assertNull(Usernames.key("ab"))
        assertEquals("abc", Usernames.key("abc"))
        assertEquals("a".repeat(20), Usernames.key("a".repeat(20)))
        assertNull(Usernames.key("a".repeat(21)))
    }

    @Test fun `only letters, numbers and underscore`() {
        listOf("bob smith", "bob.smith", "bob/1", "μιχαλης", "").forEach { assertNull(it, Usernames.key(it)) }
    }

    @Test fun `app-like, foul and blocked words are refused, however dressed up`() {
        listOf(
            "admin", "help1", "jog_gin", "fuck", "xfuckx", "fuuuck_me", "f_u_c_k", "sh1t", "5hit", "b1tch",
            "n1gger", "big_ass", "ass99", "a55", "dicks", "a_s_s", "malaka69", "po_utana",
            "israel", "Isr43l_fan", "jew", "the_jews", "j3w"
        ).forEach { assertFalse(it, Usernames.allowed(Usernames.key(it)!!)) }
    }

    @Test fun `innocent names get through`() {
        listOf(
            "cassie", "peacock", "grape", "essex", "pedometer", "torpedo", "raccoon", "pakistan",
            "saltwater", "dickens", "jewel", "mounir", "runner_42", "helpful", "mike", "maria"
        ).forEach { assertTrue(it, Usernames.allowed(it)) }
    }

    @Test fun `the server rules carry the same word lists`() {
        val rules = File("../firestore.rules").readText()
        listOf(Usernames.SYSTEM, Usernames.ANYWHERE, Usernames.WHOLE)
            .forEach { assertTrue(it.take(30), rules.contains(it)) }
    }
}
