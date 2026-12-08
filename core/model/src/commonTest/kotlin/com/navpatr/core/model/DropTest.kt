package com.navpatr.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DropTest {
    private val hour = DropRules.HOUR_MS
    private var now = 100 * hour

    private fun drop(
        id: String = "a",
        kind: DropKind = DropKind.Chat,
        created: Long = now,
        keeps: Int = 0,
        mine: Boolean = false,
    ) = Drop(id, "Asha", "text", kind, created, keeps = keeps, mine = mine)

    private fun repository(
        vararg seed: Drop,
        canPost: Boolean = true,
    ) = InMemoryDropRepository(seed.toList(), canPost) { now }

    @Test
    fun fadesAtTheEndOfItsLife() {
        val post = drop()
        assertEquals(1f, post.lifeFraction(now))
        assertTrue(post.isLive(now + 8 * hour - 1))
        assertFalse(post.isLive(now + 8 * hour))
    }

    @Test
    fun keepsExtendLifeButNeverPastOneDay() {
        assertEquals(9 * hour, drop(keeps = 2).lifeMs)
        assertEquals(24 * hour, drop(keeps = 10_000).lifeMs)
        assertEquals(24 * hour, drop(kind = DropKind.Fix, keeps = 5).lifeMs)
        assertEquals(8 * hour, drop(keeps = -5).lifeMs)
    }

    @Test
    fun aClockBehindTheAuthorNeverShowsMoreThanFullLife() {
        assertEquals(1f, drop(created = now + 5 * hour).lifeFraction(now))
    }

    @Test
    fun textLimitCountsBytesAndKeepsCharactersWhole() {
        assertEquals(280, DropRules.limitText("a".repeat(400)).length)
        // Each Devanagari letter is three bytes in UTF-8.
        assertEquals(93, DropRules.limitText("क".repeat(200)).length)
        val emoji = DropRules.limitText("a".repeat(278) + "😀")
        assertEquals("a".repeat(278), emoji)
    }

    @Test
    fun feedPutsMineThenHelpThenNewestAndIgnoresKeeps() {
        val drops =
            listOf(
                drop("old", created = now - hour, keeps = 40),
                drop("new"),
                drop("help", DropKind.Help, created = now - 2 * hour),
                drop("mine", created = now - 3 * hour, mine = true),
                drop("gone", created = now - 30 * hour),
            )
        assertEquals(listOf("mine", "help", "new", "old"), DropRules.feed(drops, null, now).map { it.id })
        assertEquals(listOf("help"), DropRules.feed(drops, DropKind.Help, now).map { it.id })
    }

    @Test
    fun blankPostsAreRefused() {
        val repo = repository()
        assertFalse(repo.post(Draft("   "), null))
        assertTrue(repo.drops.value.isEmpty())
    }

    @Test
    fun postingIsRefusedWithoutPermission() {
        val repo = repository(canPost = false)
        assertFalse(repo.post(Draft("hello"), null))
        assertTrue(repo.drops.value.isEmpty())
    }

    @Test
    fun keepTogglesButNotOnMyOwnDrop() {
        val repo = repository(drop("a"), drop("b", mine = true))
        repo.toggleKeep("a")
        repo.toggleKeep("b")
        assertEquals(listOf(1, 0), repo.drops.value.map { it.keeps })
        repo.toggleKeep("a")
        assertEquals(0, repo.drops.value.first().keeps)
    }

    @Test
    fun helpCanOnlyBeOfferedOnSomeoneElsesHelpDrop() {
        val repo = repository(drop("chat"), drop("help", DropKind.Help))
        repo.offerHelp("chat")
        repo.offerHelp("help")
        assertEquals(listOf(false, true), repo.drops.value.map { it.helpOffered })
    }

    @Test
    fun hideRemovesTheDropFromView() {
        val repo = repository(drop("a"))
        repo.hide("a")
        assertTrue(repo.drops.value.isEmpty())
    }
}
