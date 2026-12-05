package com.foamplayer.app.ui.screens.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import com.foamplayer.app.data.db.entities.TrackEntity
import com.foamplayer.app.data.mix.MixPresets
import com.foamplayer.app.data.mix.MixSourceType
import com.foamplayer.app.data.repository.SettingsRepository
import com.foamplayer.app.data.repository.TrackRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Tests the draft lifecycle of [MixesViewModel]: custom drafts are persisted
 * automatically (debounced) and selected, switching mixes flushes unsaved edits
 * of the open draft, and deleting discards the pending auto-save of the deleted
 * draft instead of resurrecting it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MixesViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStoreFile: File
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var trackRepository: TrackRepository
    private lateinit var viewModel: MixesViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // The DataStore shares the test dispatcher: persistence is drained by the
        // scheduler instead of racing real IO threads, and every assertion reads
        // settled state.
        dataStoreScope = CoroutineScope(SupervisorJob() + testDispatcher)
        dataStoreFile = File.createTempFile("mixes_viewmodel", ".preferences_pb")
        dataStoreFile.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { dataStoreFile }
        )
        settingsRepository = SettingsRepository(dataStore)
        trackRepository = mock()
        viewModel = MixesViewModel(settingsRepository, trackRepository)
    }

    @After
    fun tearDown() {
        // Stop every coroutine that touches Main before resetting the dispatcher,
        // or their completion handlers would leak into the next test's startup.
        viewModel.viewModelScope.cancel()
        dataStoreScope.cancel()
        Dispatchers.resetMain()
        dataStoreFile.delete()
    }

    @Test
    fun `an edited custom draft is persisted and selected automatically`() =
        runTest(testDispatcher) {
            viewModel.newMix("Night drive")
            viewModel.addSource(MixSourceType.MOST_PLAYED, "Night drive")
            viewModel.updateSourceWeight(0, 100f, "Night drive")

            advanceTimeBy(1_000)
            advanceUntilIdle()

            val saved = settingsRepository.settings.first { it.customMixes.isNotEmpty() }
            val mix = saved.customMixes.single()
            assertEquals("Night drive", mix.name)
            assertEquals(listOf(MixSourceType.MOST_PLAYED), mix.sources.map { it.type })
            assertEquals(100f, mix.sources.single().weight)
            assertEquals(mix.id, saved.selectedMixId)
        }

    @Test
    fun `switching mixes flushes the open draft's unsaved edits`() =
        runTest(testDispatcher) {
            whenever { trackRepository.getAllTracksOnce() }
                .thenReturn(emptyList<TrackEntity>())
            viewModel.newMix("Road trip")
            viewModel.addSource(MixSourceType.MOST_PLAYED, "Road trip")

            viewModel.selectMix(MixPresets.DEFAULT_PRESET_ID)
            advanceUntilIdle()

            val saved = settingsRepository.settings.first {
                it.selectedMixId == MixPresets.DEFAULT_PRESET_ID && it.customMixes.isNotEmpty()
            }
            assertEquals("Road trip", saved.customMixes.single().name)
        }

    @Test
    fun `deleting the open draft discards its pending auto-save`() =
        runTest(testDispatcher) {
            whenever { trackRepository.getAllTracksOnce() }
                .thenReturn(emptyList<TrackEntity>())
            viewModel.newMix("Ghost")
            viewModel.addSource(MixSourceType.MOST_PLAYED, "Ghost")
            val ghostId = viewModel.draft.value?.id

            viewModel.deleteMix(ghostId!!)
            advanceTimeBy(2_000)
            advanceUntilIdle()

            val saved = settingsRepository.settings.first()
            assertTrue(saved.customMixes.isEmpty())
            assertEquals(MixPresets.DEFAULT_PRESET_ID, saved.selectedMixId)
        }
}
