package com.navpatr.core.data

import com.navpatr.core.codec.EnvelopeCodec
import com.navpatr.core.crypto.JcaVerifier
import com.navpatr.core.crypto.P256
import com.navpatr.core.crypto.Signer
import com.navpatr.core.crypto.platformSha256
import com.navpatr.core.model.Draft
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.DropRules
import com.navpatr.core.model.Reaction
import com.navpatr.core.model.ReportReason
import com.navpatr.core.model.Stamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val VISITS = 4

private class MemoryStore : SnapshotStore {
    var data: ByteArray? = null

    override fun load() = data

    override fun save(data: ByteArray) {
        this.data = data
    }
}

class MeshNodeTest {
    private var time = 1_800_000_000_000L

    private inner class Phone(
        val signer: Signer = P256.generateSoftwareSigner(),
        val store: MemoryStore = MemoryStore(),
    ) {
        val node = MeshNode(signer, platformSha256, JcaVerifier, store) { time }
        val drops get() = node.drops.drops.value
        val patrs get() = node.patrs.patrs.value

        fun post(
            text: String,
            kind: DropKind = DropKind.Chat,
        ) = node.drops.post(Draft(text, kind, listOf("Tea", "Coffee"), spots = 3), null)

        fun restarted() = Phone(signer, store)
    }

    /**
     * A few visits between two phones, as the Bluetooth link makes them. The inventory can hide a
     * message by mistake about once in 128 times, so one visit is not a guarantee.
     */
    private fun meet(
        a: Phone,
        b: Phone,
    ) = repeat(VISITS) {
        a.node.offer(b.node.inventory()).forEach { b.node.receive(it) }
        b.node.offer(a.node.inventory()).forEach { a.node.receive(it) }
    }

    @Test
    fun aPostReachesAPhoneThatWasNotThere() {
        val a = Phone()
        val b = Phone()
        assertTrue(a.post("Chai at gate 2"))
        meet(a, b)
        val seen = b.drops.single()
        assertEquals("Chai at gate 2", seen.text)
        assertEquals(a.node.tag, seen.author)
        assertFalse(seen.mine)
        assertTrue(a.drops.single().mine)
    }

    @Test
    fun postsTravelTwoHopsAndNoFurther() {
        val (a, b, c, d) = List(4) { Phone() }
        a.post("hello")
        meet(a, b)
        meet(b, c)
        meet(c, d)
        assertEquals(1, c.drops.size)
        assertEquals(0, d.drops.size)
    }

    @Test
    fun nothingIsSentTwice() {
        val a = Phone()
        val b = Phone()
        repeat(5) { a.post("post $it") }
        meet(a, b)
        assertTrue(a.node.offer(b.node.inventory()).isEmpty())
        assertTrue(b.node.offer(a.node.inventory()).isEmpty())
    }

    @Test
    fun alteredAndStaleMessagesAreRefused() {
        val a = Phone()
        val b = Phone()
        a.post("original")
        val message = a.node.offer(Phone().node.inventory()).single()
        val envelope = assertNotNull(EnvelopeCodec.decode(message))
        val altered = message.copyOf().also { it[it.size - 70] = (it[it.size - 70] + 1).toByte() }
        assertFalse(b.node.receive(altered))
        val moved = EnvelopeCodec.encode(envelope.copy(timestamp = envelope.timestamp + 1))
        assertFalse(b.node.receive(moved))
        time += 25 * DropRules.HOUR_MS
        assertFalse(b.node.receive(message))
        time -= 26 * DropRules.HOUR_MS
        assertFalse(b.node.receive(message), "from the future")
        time += DropRules.HOUR_MS
        assertTrue(b.node.receive(message))
        assertFalse(b.node.receive(message), "again")
    }

    @Test
    fun oneSenderCannotFloodTheFeed() {
        val a = Phone()
        repeat(10) { assertTrue(a.post("post $it")) }
        assertFalse(a.post("one too many"))
        time += 61 * MINUTE
        assertTrue(a.post("later"))
    }

    @Test
    fun reactionsKeepsAndVotesComeBack() {
        val (a, b, c) = List(3) { Phone() }
        a.post("Tea or coffee?", DropKind.Poll)
        meet(a, b)
        meet(a, c)
        val id = a.drops.single().id
        b.node.drops.vote(id, 1)
        b.node.drops.vote(id, 0)
        c.node.drops.vote(id, 1)
        b.node.drops.react(id, Reaction.Fire)
        time += MINUTE
        b.node.drops.react(id, Reaction.Love)
        val before = a.drops.single().lifeMs
        b.node.drops.toggleKeep(id)
        b.node.drops.toggleKeep(id)
        meet(a, b)
        meet(a, c)
        val drop = a.drops.single()
        assertEquals(listOf(0, 2), assertNotNull(drop.poll).votes)
        assertEquals(mapOf(Reaction.Love to 1), drop.reactions)
        assertEquals(1, drop.keeps)
        assertEquals(before + DropRules.KEEP_BONUS_MS, drop.lifeMs)
        assertEquals(Reaction.Love, b.drops.single().myReaction)
        assertTrue(b.drops.single().keptByMe)
    }

    @Test
    fun aPostFadesUnlessSomeoneKeptIt() {
        val a = Phone()
        val b = Phone()
        a.post("kept")
        a.post("not kept")
        meet(a, b)
        b.node.drops.toggleKeep(b.drops.first { it.text == "kept" }.id)
        meet(a, b)
        time += DropRules.baseMs(DropKind.Chat) + 10 * MINUTE
        a.node.tidy()
        assertEquals(listOf("kept"), a.drops.map { it.text })
    }

    @Test
    fun theHostListsPeopleWhoAskInOrderWhileThereIsRoom() {
        val host = Phone()
        val guests = List(3) { Phone() }
        host.post("Cricket at 6", DropKind.Plan)
        guests.forEach { meet(host, it) }
        val id = host.drops.single().id
        guests.forEach {
            it.node.drops.toggleJoin(id)
            assertTrue(assertNotNull(it.drops.single().plan).requested)
            time += MINUTE
            meet(host, it)
        }
        guests.forEach { meet(host, it) }
        val plans = guests.map { guest -> assertNotNull(guest.drops.single().plan) }
        assertEquals(listOf(true, true, false), plans.map { it.joinedByMe })
        assertEquals(3, assertNotNull(host.drops.single().plan).going)
        // Someone leaves, and the person waiting takes the place.
        time += MINUTE
        guests[0].node.drops.toggleJoin(id)
        meet(host, guests[0])
        meet(host, guests[2])
        assertTrue(assertNotNull(guests[2].drops.single().plan).joinedByMe)
    }

    @Test
    fun fiveMarksUnlockAPosterOnEveryPhoneThatHoldsTheSeal() {
        val host = Phone()
        val others = List(4) { Phone() }
        val id = assertNotNull(host.node.patrs.start("First rain"))
        host.node.patrs.sign(id, Stamp.Wave, "Paper boats", null)
        others.forEachIndexed { index, phone ->
            meet(host, phone)
            assertFalse(phone.patrs.single().unlocked)
            phone.node.patrs.sign(id, Stamp.entries[index], "line $index", null)
            time += MINUTE
            meet(host, phone)
        }
        others.forEach { meet(host, it) }
        val posters = (others + host).map { it.patrs.single() }
        assertTrue(posters.all { it.unlocked && it.marks.size == 5 })
        // It stays on the wall of a marker after it has expired, also after a restart.
        time += 3 * DropRules.MAX_LIFE_MS
        val later = others[0].restarted()
        assertTrue(later.patrs.single().unlocked)
        assertTrue(later.node.offer(Phone().node.inventory()).isEmpty())
    }

    @Test
    fun blockingHidesAPersonAndStopsPassingThemOn() {
        val (a, b, c) = List(3) { Phone() }
        a.post("from a")
        meet(a, b)
        b.node.moderation.block(b.drops.single().id)
        assertTrue(b.drops.isEmpty())
        meet(b, c)
        assertTrue(c.drops.isEmpty())
        assertTrue(b.restarted().drops.isEmpty())
        b.node.moderation.unblockAll()
        assertEquals(1, b.drops.size)
    }

    @Test
    fun aReportIsKeptAndTheItemHidden() {
        val a = Phone()
        val b = Phone()
        a.post("rude words")
        meet(a, b)
        b.node.moderation.report(b.drops.single().id, ReportReason.Abuse)
        assertTrue(b.drops.isEmpty())
        val report = b.restarted().node.moderation.reports.value.single()
        assertEquals("rude words", report.text)
        assertEquals(ReportReason.Abuse, report.reason)
    }

    @Test
    fun everythingSurvivesARestart() {
        val a = Phone()
        val b = Phone()
        a.post("before restart")
        meet(a, b)
        val again = b.restarted()
        assertEquals(b.drops, again.drops)
        assertTrue(again.node.offer(b.node.inventory()).isEmpty())
    }

    @Test
    fun aDamagedSaveStartsEmpty() {
        val store = MemoryStore().also { it.data = byteArrayOf(1, 2, 3) }
        assertTrue(Phone(store = store).drops.isEmpty())
        assertNull(Phone().store.data)
    }

    @Test
    fun blockingPatrAuthorDoesNotDeleteFinishedPosterOnPrune() {
        val host = Phone()
        val others = List(4) { Phone() }
        val id = assertNotNull(host.node.patrs.start("Monsoon"))
        host.node.patrs.sign(id, Stamp.Wave, "Tea", null)
        host.post("Host drop")
        others.forEachIndexed { index, phone ->
            meet(host, phone)
            phone.node.patrs.sign(id, Stamp.entries[index], "line $index", null)
            time += MINUTE
            meet(host, phone)
        }
        others.forEach { meet(host, it) }
        val watcher = others[0]
        watcher.node.moderation.block(watcher.drops.single().id)
        time += 3 * DropRules.MAX_LIFE_MS
        watcher.node.tidy()
        val later = watcher.restarted()
        later.node.moderation.unblockAll()
        val poster = later.patrs.single()
        assertTrue(poster.unlocked)
        assertEquals(5, poster.marks.size)
    }

    @Test
    fun deferredSaveFlushesExplicitlyAndOutboundHookFiresOnlyOnLocalPublish() {
        val store = MemoryStore()
        val local = MeshNode(P256.generateSoftwareSigner(), platformSha256, JcaVerifier, store, autoSave = false) { time }
        val remote = Phone()
        var nudges = 0
        local.onOutboundChange = { nudges++ }
        assertTrue(remote.post("From neighbour"))
        remote.node.offer(local.inventory()).forEach { local.receive(it) }
        assertEquals(0, nudges)
        assertNull(store.data)
        local.flush()
        assertNotNull(store.data)
        assertTrue(local.drops.drops.value.any { it.text == "From neighbour" })
        assertTrue(local.drops.post(Draft("Mine"), null))
        assertEquals(1, nudges)
    }
}
