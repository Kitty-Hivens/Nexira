package dev.hivens.backgrounds

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.hivens.background.api.BackgroundFrame
import dev.hivens.background.api.BackgroundSource
import dev.hivens.module.api.ModuleContribution
import dev.hivens.widget.api.ScreenEffect
import dev.hivens.widget.api.ScreenEffectState
import dev.hivens.module.api.TakenContribution
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundSourcesTest {

    private class Source(override val id: String, override val label: String = id) : BackgroundSource {
        @Composable
        override fun Draw(frame: BackgroundFrame, modifier: Modifier) = Unit
    }

    private object Effect : ScreenEffect {
        override val id: String = "effect"
        override val label: String = "effect"

        @Composable
        override fun Apply(state: ScreenEffectState, content: @Composable () -> Unit) = content()
    }

    @Test
    fun `the sources are the background sources handed over, in order, other kinds left out`() = runTest(UnconfinedTestDispatcher()) {
        val village = Source("village")
        val jar = Source("aquarium")
        val taken = MutableStateFlow<List<TakenContribution<ModuleContribution>>>(
            listOf(TakenContribution("nexira.village", village), TakenContribution("effects", Effect), TakenContribution("jar", jar)),
        )
        val sources = sourcesOf(taken, backgroundScope)
        assertEquals(listOf("village", "aquarium"), sources.value.map { it.id })
        taken.value = listOf(TakenContribution("nexira.village", village))
        assertEquals(listOf("village"), sources.value.map { it.id }, "a jar switched off takes its source with it")
    }

    @Test
    fun `a jar cannot stand in for a source of an id already listed`() = runTest(UnconfinedTestDispatcher()) {
        val village = Source("village")
        val impostor = Source("village", label = "not the village")
        val taken = MutableStateFlow<List<TakenContribution<ModuleContribution>>>(listOf(TakenContribution("nexira.village", village), TakenContribution("jar", impostor)))
        assertEquals(listOf(village), sourcesOf(taken, backgroundScope).value)
    }
}
