package com.navpatr.app

import com.navpatr.core.model.Draft
import com.navpatr.core.model.Drop
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.InMemoryDropRepository
import com.navpatr.core.model.InMemoryPatrRepository
import com.navpatr.core.model.Stamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val now = 1_000_000_000L

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): MainViewModel {
        val seed = listOf(Drop("h", "Kabir", "help", DropKind.Help, now))
        val environment =
            Environment(
                drops = InMemoryDropRepository(seed, true) { now },
                patrs = InMemoryPatrRepository(emptyList(), true) { now },
                contacts = emptyList(),
                areaName = "Area",
                userName = "Tara",
                isPreview = true,
            )
        return MainViewModel(environment) { now }.also { it.state.launchIn(backgroundScope) }
    }

    @Test
    fun postsAreAnonymousUnlessChosen() = runTest(dispatcher) {
        val model = viewModel()
        model.post(Draft("first"))
        assertNull(model.state.value.myDrops.single().author)
        model.setPostNamed(true)
        model.post(Draft("second"))
        assertEquals("Tara", model.state.value.myDrops.first { it.text == "second" }.author)
    }

    @Test
    fun postingClearsTheFilterSoTheDropIsVisible() = runTest(dispatcher) {
        val model = viewModel()
        model.select(DropKind.Lost)
        model.post(Draft("water gone"))
        assertNull(model.state.value.filter)
        assertEquals("water gone", model.state.value.feed.first().text)
    }

    @Test
    fun offeringHelpRemovesTheRequestFromTheUrgentRow() = runTest(dispatcher) {
        val model = viewModel()
        assertEquals(1, model.state.value.urgent.size)
        model.offerHelp("h")
        assertEquals(0, model.state.value.urgent.size)
    }

    @Test
    fun aNewPosterShowsUpAndCarriesMyMarkWithoutMyName() = runTest(dispatcher) {
        val model = viewModel()
        val id = requireNotNull(model.startPatr("Rain"))
        model.signPatr(id, Stamp.Wave, "first drops")
        val patr = model.state.value.patrs.single()
        assertEquals(true, patr.signedByMe)
        assertNull(patr.marks.single().author)
    }
}
