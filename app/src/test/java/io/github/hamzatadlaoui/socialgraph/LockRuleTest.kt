package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.lock.LockRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockRuleTest {

    private val minute = 60_000L

    @Test
    fun `it opens locked only when the lock is on`() {
        assertTrue(LockRule(enabled = true, delayMillis = minute).locked)
        assertFalse(LockRule(enabled = false, delayMillis = minute).locked)
    }

    @Test
    fun `a short absence does not lock it, a long one does`() {
        val rule = LockRule(enabled = true, delayMillis = minute)
        rule.confirmed(now = 0)

        rule.left(now = 1_000)
        rule.returned(now = 1_000 + minute - 1)
        assertFalse(rule.locked)

        rule.left(now = 2 * minute)
        rule.returned(now = 3 * minute)
        assertTrue(rule.locked)
    }

    @Test
    fun `with no delay any absence locks it`() {
        val rule = LockRule(enabled = true, delayMillis = 0)
        rule.confirmed(now = 0)
        rule.left(now = 10)
        rule.returned(now = 10)
        assertTrue(rule.locked)
    }

    @Test
    fun `coming back from the phone's own PIN screen does not lock it again, whichever is heard first`() {
        // The result before the return...
        val first = LockRule(enabled = true, delayMillis = 0)
        first.left(now = 100)
        first.confirmed(now = 200)
        first.returned(now = 250)
        assertFalse(first.locked)

        // ...and the return before the result.
        val second = LockRule(enabled = true, delayMillis = 0)
        second.left(now = 100)
        second.returned(now = 200)
        second.confirmed(now = 250)
        assertFalse(second.locked)
    }

    @Test
    fun `turning it on from inside leaves it open until the next absence`() {
        val rule = LockRule(enabled = false, delayMillis = 0)
        rule.turnOn()
        assertFalse(rule.locked)
        rule.left(now = 5)
        rule.returned(now = 6)
        assertTrue(rule.locked)
    }

    @Test
    fun `turned off, it opens and stays open`() {
        val rule = LockRule(enabled = true, delayMillis = 0)
        rule.turnOff()
        assertFalse(rule.locked)
        rule.left(now = 5)
        rule.returned(now = 6 * minute)
        assertFalse(rule.locked)
    }

    @Test
    fun `returning without having left changes nothing`() {
        val rule = LockRule(enabled = true, delayMillis = 0)
        rule.confirmed(now = 0)
        rule.returned(now = 10 * minute)
        assertFalse(rule.locked)
    }

    @Test
    fun `the absence counts from when it first left`() {
        val rule = LockRule(enabled = true, delayMillis = minute)
        rule.confirmed(now = 0)
        rule.left(now = 1_000)
        rule.left(now = 1_000 + minute - 10)
        rule.returned(now = 1_000 + minute)
        assertTrue(rule.locked)
    }
}
