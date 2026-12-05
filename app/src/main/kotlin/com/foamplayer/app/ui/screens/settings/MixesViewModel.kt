package com.foamplayer.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foamplayer.app.data.db.entities.TrackEntity
import com.foamplayer.app.data.mix.Mix
import com.foamplayer.app.data.mix.MixEngine
import com.foamplayer.app.data.mix.MixModifierConfig
import com.foamplayer.app.data.mix.MixPresets
import com.foamplayer.app.data.mix.MixRegistry
import com.foamplayer.app.data.mix.MixSourceConfig
import com.foamplayer.app.data.mix.defaultParams
import com.foamplayer.app.data.repository.SettingsRepository
import com.foamplayer.app.data.repository.TrackRepository
import com.foamplayer.app.data.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Backs the Mixes settings screen: owns the mix being edited (a preset loaded
 * read-only, or a custom mix) and generates the live preview batch.
 *
 * Editing a preset never mutates it: [editMix] clones it into a fresh custom
 * mix first, which is why every edit call takes the localized preset name to
 * use for that clone. Custom drafts are persisted automatically (debounced,
 * see [scheduleAutoSave]) and selected as they change, so the auxiliary queue
 * follows every edit and drafts survive an app restart; [saveDraft] only
 * forces that write early.
 */
@HiltViewModel
class MixesViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val trackRepository: TrackRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = runBlocking { settingsRepository.settings.first() }
    )

    private val engine = MixEngine()

    private val _draft = MutableStateFlow<Mix?>(null)
    val draft: StateFlow<Mix?> = _draft.asStateFlow()

    /** True when the draft has edits not yet persisted; the auto-save flushes them. */
    private val _dirty = MutableStateFlow(false)
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()

    private val _preview = MutableStateFlow<List<TrackEntity>>(emptyList())
    val preview: StateFlow<List<TrackEntity>> = _preview.asStateFlow()

    private var allTracks: List<TrackEntity> = emptyList()
    private var previewJob: Job? = null
    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            settings.collect { current ->
                // Do not clobber an in-progress draft with unrelated settings writes.
                if (_draft.value == null || !_dirty.value) {
                    _draft.value = MixPresets.resolve(current.selectedMixId, current.customMixes)
                }
            }
        }
    }

    /** Loads [id] (a preset or custom mix) and selects it for the auxiliary queue. */
    fun selectMix(id: String) {
        val pending = _draft.value
        val pendingDirty = _dirty.value
        saveJob?.cancel()
        val current = settings.value
        val resolved = MixPresets.resolve(id, current.customMixes)
        _draft.value = resolved
        _dirty.value = false
        viewModelScope.launch {
            // Flush unsaved edits of the draft that was open before the switch;
            // the explicit selection below wins over the flush's own selection.
            if (pendingDirty && pending != null && !pending.isPreset) {
                settingsRepository.saveCustomMix(pending)
            }
            settingsRepository.setSelectedMixId(resolved.id)
        }
        refreshPreview()
    }

    /** Starts an empty custom mix, flushing the previous draft's unsaved edits. */
    fun newMix(name: String) {
        val pending = _draft.value
        val pendingDirty = _dirty.value
        saveJob?.cancel()
        _dirty.value = false
        _draft.value = Mix(id = newCustomId(), name = name)
        _preview.value = emptyList()
        viewModelScope.launch {
            if (pendingDirty && pending != null && !pending.isPreset) {
                settingsRepository.saveCustomMix(pending)
            }
        }
    }

    /** Persists the current custom draft and selects it, bypassing the auto-save delay. */
    fun saveDraft(fallbackName: String) {
        val current = _draft.value ?: return
        if (current.isPreset) return
        saveJob?.cancel()
        val toSave = current.copy(name = current.name.trim().ifBlank { fallbackName })
        _draft.value = toSave
        // Stay dirty until the write lands, so a concurrent settings emission
        // cannot replace the draft with the previously selected mix.
        viewModelScope.launch {
            settingsRepository.saveCustomMix(toSave)
            _dirty.value = false
            refreshPreview()
        }
    }

    /** Deletes a custom mix from the library, resetting the editor if it was open. */
    fun deleteMix(id: String) {
        val pending = _draft.value
        val pendingDirty = _dirty.value
        // A pending auto-save must not resurrect the mix being deleted.
        saveJob?.cancel()
        _dirty.value = false
        viewModelScope.launch {
            // Edits to a different open draft are flushed before the delete lands.
            if (pendingDirty && pending != null && !pending.isPreset && pending.id != id) {
                settingsRepository.saveCustomMix(pending)
            }
            settingsRepository.deleteCustomMix(id)
            if (pending?.id == id) {
                val remaining = settings.value.customMixes.filterNot { it.id == id }
                _draft.value = MixPresets.resolve(MixPresets.DEFAULT_PRESET_ID, remaining)
                refreshPreview()
            }
        }
    }

    /**
     * Schedules the debounced persistence of the custom draft. Every edit
     * reschedules the write, so slider drags and renames cost one DataStore
     * write instead of one per step. Persisting also selects the draft, so
     * the auxiliary queue follows every edit and drafts survive restarts.
     */
    private fun scheduleAutoSave() {
        val draft = _draft.value ?: return
        if (draft.isPreset) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DELAY_MS)
            persistDraft()
        }
    }

    /** Writes the current custom draft, selecting it, then clears the dirty flag. */
    private suspend fun persistDraft() {
        val current = _draft.value ?: return
        if (current.isPreset) return
        settingsRepository.saveCustomMix(current)
        _dirty.value = false
    }

    override fun onCleared() {
        // viewModelScope is already cancelled around this call: flush unsaved
        // edits of the open custom draft synchronously so leaving the screen
        // (or the app) cannot lose them.
        if (_dirty.value) {
            val draft = _draft.value
            if (draft != null && !draft.isPreset) {
                runBlocking { settingsRepository.saveCustomMix(draft) }
            }
        }
        super.onCleared()
    }

    /** Renames the custom draft (presets are renamed by cloning on first edit). */
    fun renameDraft(name: String) {
        val current = _draft.value ?: return
        if (current.isPreset) return
        _draft.value = current.copy(name = name)
        _dirty.value = true
        scheduleAutoSave()
    }

    /**
     * Applies [transform] to the draft, cloning a preset into a custom mix named
     * [presetName] first. [presetName] is ignored when the draft is already custom.
     */
    fun editMix(presetName: String, transform: (Mix) -> Mix) {
        val current = _draft.value ?: return
        val base = if (current.isPreset) {
            MixPresets.cloneAsCustom(current, newCustomId(), presetName)
        } else {
            current
        }
        _draft.value = transform(base)
        _dirty.value = true
        scheduleAutoSave()
    }

    fun addSource(type: String, presetName: String) {
        val source = MixRegistry.source(type) ?: return
        editMix(presetName) { mix ->
            mix.copy(
                sources = mix.sources + MixSourceConfig(
                    type = type,
                    weight = 25f,
                    params = source.params.defaultParams()
                )
            )
        }
    }

    fun removeSource(index: Int, presetName: String) =
        editMix(presetName) { mix ->
            mix.copy(sources = mix.sources.filterIndexed { i, _ -> i != index })
        }

    fun updateSourceWeight(index: Int, weight: Float, presetName: String) =
        editMix(presetName) { mix ->
            mix.copy(
                sources = mix.sources.mapIndexed { i, source ->
                    if (i == index) source.copy(weight = weight) else source
                }
            )
        }

    fun updateSourceParam(index: Int, key: String, value: String, presetName: String) =
        editMix(presetName) { mix ->
            mix.copy(
                sources = mix.sources.mapIndexed { i, source ->
                    if (i == index) source.copy(params = source.params + (key to value)) else source
                }
            )
        }

    fun addModifier(type: String, presetName: String) {
        val modifier = MixRegistry.modifier(type) ?: return
        editMix(presetName) { mix ->
            mix.copy(
                modifiers = mix.modifiers + MixModifierConfig(
                    type = type,
                    enabled = true,
                    params = modifier.params.defaultParams()
                )
            )
        }
    }

    fun removeModifier(index: Int, presetName: String) =
        editMix(presetName) { mix ->
            mix.copy(modifiers = mix.modifiers.filterIndexed { i, _ -> i != index })
        }

    fun setModifierEnabled(index: Int, enabled: Boolean, presetName: String) =
        editMix(presetName) { mix ->
            mix.copy(
                modifiers = mix.modifiers.mapIndexed { i, modifier ->
                    if (i == index) modifier.copy(enabled = enabled) else modifier
                }
            )
        }

    fun updateModifierParam(index: Int, key: String, value: String, presetName: String) =
        editMix(presetName) { mix ->
            mix.copy(
                modifiers = mix.modifiers.mapIndexed { i, modifier ->
                    if (i == index) modifier.copy(params = modifier.params + (key to value)) else modifier
                }
            )
        }

    /** Regenerates the preview batch from the current draft. */
    fun refreshPreview() {
        val mix = _draft.value ?: return
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            if (allTracks.isEmpty()) allTracks = trackRepository.getAllTracksOnce()
            val tracks = allTracks
            if (tracks.isEmpty()) {
                _preview.value = emptyList()
                return@launch
            }
            _preview.value = withContext(Dispatchers.Default) {
                engine.generate(mix = mix, tracks = tracks, count = PREVIEW_COUNT)
            }
        }
    }

    private fun newCustomId(): String = "custom." + UUID.randomUUID()

    private companion object {
        const val PREVIEW_COUNT = 20

        /** Debounce of the automatic draft persistence. */
        const val AUTO_SAVE_DELAY_MS = 500L
    }
}
