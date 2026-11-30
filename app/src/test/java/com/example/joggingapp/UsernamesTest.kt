package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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

    @Test fun `reserved names are refused`() {
        assertNull(Usernames.key("Admin"))
        assertNull(Usernames.key("joggin"))
    }
}
