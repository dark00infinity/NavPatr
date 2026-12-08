package com.navpatr.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SocialTest {
    private val now = 100 * DropRules.HOUR_MS

    private fun patrs(canPost: Boolean = true) = InMemoryPatrRepository(emptyList(), canPost) { now }

    private fun other(line: String) = Mark(Stamp.Wave, line, "Asha")

    @Test
    fun reactionsSwapAndToggle() {
        val drop = Drop("a", null, "hi", DropKind.Chat, now, reactions = mapOf(Reaction.Love to 2))
        val loved = drop.react(Reaction.Love)
        assertEquals(mapOf(Reaction.Love to 3), loved.reactions)
        val swapped = loved.react(Reaction.Fire)
        assertEquals(mapOf(Reaction.Love to 2, Reaction.Fire to 1), swapped.reactions)
        val removed = swapped.react(Reaction.Fire)
        assertEquals(mapOf(Reaction.Love to 2), removed.reactions)
        assertNull(removed.myReaction)
    }

    @Test
    fun pollTakesOneVoteOnly() {
        val poll = Poll(listOf("Chai", "Coffee"), listOf(2, 0)).vote(1).vote(0)
        assertEquals(listOf(2, 1), poll.votes)
        assertEquals(1, poll.myVote)
        assertEquals(67, poll.percent(0))
        assertEquals(0, Poll(listOf("a", "b")).percent(0))
        assertNull(Poll(listOf("a", "b")).vote(5).myVote)
    }

    @Test
    fun fullPlanRefusesButLeavingAlwaysWorks() {
        val full = Plan(spots = 2, others = listOf("Asha", null))
        assertFalse(full.toggle().joinedByMe)
        val joined = Plan(spots = 2, others = listOf("Asha")).toggle()
        assertTrue(joined.isFull)
        assertEquals(1, joined.toggle().going)
    }

    @Test
    fun pollNeedsBothChoices() {
        assertFalse(Draft("Pick", DropKind.Poll, listOf("a", " ")).isComplete)
        assertTrue(Draft("Pick", DropKind.Poll, listOf("a", "b")).isComplete)
    }

    @Test
    fun postedPlanCountsItsHostAndClampsSpots() {
        val drops = InMemoryDropRepository(emptyList(), true) { now }
        drops.post(Draft("Cricket at 6", DropKind.Plan, spots = 99), null)
        val plan = assertNotNull(drops.drops.value.single().plan)
        assertEquals(DropRules.MAX_SPOTS, plan.spots)
        assertEquals(1, plan.going)
    }

    @Test
    fun posterUnlocksOnTheFifthMarkAndThenCloses() {
        val repo = patrs()
        val id = assertNotNull(repo.start("After hours"))
        repo.sign(id, Stamp.Orbit, "mine", null)
        repo.sign(id, Stamp.Orbit, "again", null)
        repeat(3) { repo.receive(id, other("line $it")) }
        val locked = repo.patrs.value.single()
        assertEquals(1, locked.missing)
        assertEquals(listOf("mine"), locked.marks.filter { locked.canRead(it) }.map { it.line })
        repo.receive(id, other("last"))
        repo.receive(id, other("too late"))
        val done = repo.patrs.value.single()
        assertTrue(done.unlocked)
        assertEquals(PatrRules.GOAL, done.marks.size)
        assertTrue(done.marks.all { done.canRead(it) })
    }

    @Test
    fun anotherPersonsMarkIsNeverCountedAsMine() {
        val repo = patrs()
        val id = assertNotNull(repo.start("x"))
        repo.receive(id, other("spoof").copy(mine = true))
        assertFalse(repo.patrs.value.single().signedByMe)
    }

    @Test
    fun everyPosterLeavesTheRailAfterADay() {
        val unfinished = Patr("a", "t", now)
        val later = now + DropRules.MAX_LIFE_MS
        assertFalse(unfinished.isLive(later))
        assertFalse(unfinished.copy(marks = List(PatrRules.GOAL) { other("l") }).isLive(later))
    }

    @Test
    fun posterNeedsPermissionAndText() {
        assertNull(patrs(canPost = false).start("x"))
        val repo = patrs()
        assertNull(repo.start("  "))
        val id = assertNotNull(repo.start("x"))
        repo.sign(id, Stamp.Grid, " \n ", null)
        assertTrue(repo.patrs.value.single().marks.isEmpty())
    }

    @Test
    fun linesLoseControlCharactersAndKeepEmojiWhole() {
        assertEquals("ab", TextRules.limitLine("a\n‮b", 10))
        assertEquals("a", TextRules.limitLine("a😀", 2))
        // Devanagari letters are three bytes each; an emoji is never cut in half by the byte limit.
        assertEquals(21, TextRules.limitLine("क".repeat(32), 32, 64).length)
        assertEquals("ab", TextRules.limitLine("ab😀", 10, 5))
    }
}
