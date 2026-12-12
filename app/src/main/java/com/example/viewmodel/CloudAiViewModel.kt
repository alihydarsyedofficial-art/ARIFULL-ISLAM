package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatMessageRecord
import com.example.data.AiCreationRecord
import com.example.data.AppDatabase
import com.example.data.OfflineMediaEntity
import com.example.data.OfflineMediaRepository
import com.example.firebase.GeminiAiService
import com.example.firebase.GeminiChatModel
import com.example.firebase.LyriaModel
import com.example.model.MediaItem
import com.example.util.AudioWavRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "CloudAiViewModel"

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

enum class StudioSection(val label: String) {
    CHAT("Chat"),
    LIVE_VOICE("Live"),
    TRANSCRIBE("Transcribe"),
    MUSIC("Music")
}

data class LiveTranscriptLine(
    val id: String,
    val speaker: String,
    val text: String
)

data class GeminiStudioUiState(
    val activeSection: StudioSection = StudioSection.CHAT,
    val selectedChatModel: GeminiChatModel = GeminiChatModel.HYDROGEN,
    val searchGroundingEnabled: Boolean = true,
    val isChatLoading: Boolean = false,
    val streamingReply: String = "",
    val chatError: String? = null,

    val isLiveConnecting: Boolean = false,
    val isLiveActive: Boolean = false,
    val liveTranscripts: List<LiveTranscriptLine> = emptyList(),
    val liveError: String? = null,

    val isRecordingAudio: Boolean = false,
    val recordingSeconds: Int = 0,
    val isTranscribing: Boolean = false,
    val latestTranscript: String = "",
    val transcribeError: String? = null,

    val selectedLyriaModel: LyriaModel = LyriaModel.CLIP,
    val isGeneratingMusic: Boolean = false,
    val latestMusicItem: MediaItem? = null,
    val latestMusicCaption: String = "",
    val musicError: String? = null,

    val cloudNotice: String? = null
)

class CloudAiViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val aiStudioDao = db.aiStudioDao()
    private val offlineRepo = OfflineMediaRepository(db.offlineMediaDao())
    private val geminiService = GeminiAiService()
    private val wavRecorder = AudioWavRecorder()

    private val _studioState = MutableStateFlow(GeminiStudioUiState())
    val studioState: StateFlow<GeminiStudioUiState> = _studioState.asStateFlow()

    val chatMessagesState: StateFlow<CloudUiState<List<AiChatMessageRecord>>> =
        aiStudioDao.observeChatMessages()
            .map<List<AiChatMessageRecord>, CloudUiState<List<AiChatMessageRecord>>> {
                CloudUiState.Success(it)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(CloudUiState.Error(error.message ?: "Failed to load chat history"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    val creationsState: StateFlow<CloudUiState<List<AiCreationRecord>>> =
        aiStudioDao.observeCreations()
            .map<List<AiCreationRecord>, CloudUiState<List<AiCreationRecord>>> {
                CloudUiState.Success(it)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(CloudUiState.Error(error.message ?: "Failed to load AI history"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    private var chatJob: Job? = null
    private var liveJob: Job? = null
    private var recordTimerJob: Job? = null
    private var transcribeJob: Job? = null
    private var musicJob: Job? = null

    fun selectSection(section: StudioSection) {
        _studioState.update { it.copy(activeSection = section) }
    }

    fun selectChatModel(model: GeminiChatModel) {
        _studioState.update { state ->
            state.copy(
                selectedChatModel = model,
                searchGroundingEnabled = if (model != GeminiChatModel.HYDROGEN) {
                    false
                } else {
                    state.searchGroundingEnabled
                }
            )
        }
    }

    fun toggleSearchGrounding(enabled: Boolean) {
        _studioState.update { state ->
            state.copy(
                searchGroundingEnabled = enabled,
                selectedChatModel = if (enabled) GeminiChatModel.HYDROGEN else state.selectedChatModel
            )
        }
    }

    fun selectLyriaModel(model: LyriaModel) {
        _studioState.update { it.copy(selectedLyriaModel = model) }
    }

    fun dismissNotice() {
        _studioState.update { it.copy(cloudNotice = null) }
    }

    fun sendChatMessage(prompt: String, activeZoneLabel: String) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _studioState.value.isChatLoading) return

        val currentHistory = (chatMessagesState.value as? CloudUiState.Success)?.data.orEmpty()
        val chosenModel = _studioState.value.selectedChatModel
        val useSearch = _studioState.value.searchGroundingEnabled
        val effectiveModelId = if (useSearch) GeminiChatModel.HYDROGEN.modelId else chosenModel.modelId

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            _studioState.update {
                it.copy(
                    isChatLoading = true,
                    streamingReply = "",
                    chatError = null
                )
            }
            aiStudioDao.insertChatMessage(
                AiChatMessageRecord(
                    id = UUID.randomUUID().toString(),
                    role = "user",
                    text = clean,
                    modelUsed = effectiveModelId,
                    createdAt = System.currentTimeMillis()
                )
            )

            try {
                val reply = geminiService.streamChatReply(
                    modelChoice = chosenModel,
                    useSearchGrounding = useSearch,
                    history = currentHistory,
                    userPrompt = clean,
                    activeZoneLabel = activeZoneLabel,
                    onChunk = { partial ->
                        _studioState.update { it.copy(streamingReply = partial) }
                    }
                )
                aiStudioDao.insertChatMessage(
                    AiChatMessageRecord(
                        id = UUID.randomUUID().toString(),
                        role = "model",
                        text = reply.fullText,
                        modelUsed = reply.modelUsed,
                        groundedSourcesRaw = reply.groundedSources.joinToString("\n"),
                        createdAt = System.currentTimeMillis()
                    )
                )
                _studioState.update {
                    it.copy(
                        isChatLoading = false,
                        streamingReply = ""
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini chat timed out", e)
                _studioState.update {
                    it.copy(
                        isChatLoading = false,
                        streamingReply = "",
                        chatError = "TRICK A4IF AI timed out after 60 seconds. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini chat failed", e)
                _studioState.update {
                    it.copy(
                        isChatLoading = false,
                        streamingReply = "",
                        chatError = e.localizedMessage ?: "TRICK A4IF AI request failed."
                    )
                }
            }
        }
    }

    fun cancelChatRequest() {
        chatJob?.cancel()
        _studioState.update { it.copy(isChatLoading = false, streamingReply = "") }
    }

    fun clearCloudChatHistory() {
        viewModelScope.launch {
            aiStudioDao.clearChatMessages()
            _studioState.update { it.copy(cloudNotice = "Cleared chat history.") }
        }
    }

    fun startLiveVoice() {
        if (_studioState.value.isLiveActive || _studioState.value.isLiveConnecting) return
        liveJob?.cancel()
        liveJob = viewModelScope.launch {
            _studioState.update {
                it.copy(
                    isLiveConnecting = true,
                    liveError = null
                )
            }
            try {
                geminiService.startLiveVoiceConversation { userText, modelText ->
                    _studioState.update { state ->
                        val updated = state.liveTranscripts.toMutableList()
                        if (!userText.isNullOrBlank()) {
                            updated.add(
                                LiveTranscriptLine(
                                    id = "u_${System.nanoTime()}",
                                    speaker = "You",
                                    text = userText.trim()
                                )
                            )
                        }
                        if (!modelText.isNullOrBlank()) {
                            updated.add(
                                LiveTranscriptLine(
                                    id = "m_${System.nanoTime()}",
                                    speaker = "TRICK A4IF Live",
                                    text = modelText.trim()
                                )
                            )
                        }
                        state.copy(liveTranscripts = updated.takeLast(40))
                    }
                }
                _studioState.update {
                    it.copy(
                        isLiveConnecting = false,
                        isLiveActive = true
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Live voice connection timed out", e)
                _studioState.update {
                    it.copy(
                        isLiveConnecting = false,
                        isLiveActive = false,
                        liveError = "Live voice connection timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live voice conversation failed", e)
                _studioState.update {
                    it.copy(
                        isLiveConnecting = false,
                        isLiveActive = false,
                        liveError = e.localizedMessage ?: "Live voice conversation failed."
                    )
                }
            }
        }
    }

    fun stopLiveVoice() {
        liveJob?.cancel()
        viewModelScope.launch {
            runCatching { geminiService.stopLiveVoiceConversation() }
            _studioState.update {
                it.copy(
                    isLiveConnecting = false,
                    isLiveActive = false
                )
            }
        }
    }

    fun saveLiveTranscriptToCloud() {
        val lines = _studioState.value.liveTranscripts
        if (lines.isEmpty()) return
        val combined = lines.joinToString("\n") { "${it.speaker}: ${it.text}" }
        viewModelScope.launch {
            aiStudioDao.insertCreation(
                AiCreationRecord(
                    id = UUID.randomUUID().toString(),
                    kind = "voice_note",
                    title = "Live Voice Session (${lines.size} turns)",
                    content = combined,
                    modelUsed = "gemini-3.1-flash-live-preview",
                    createdAt = System.currentTimeMillis()
                )
            )
            _studioState.update { it.copy(cloudNotice = "Saved Live Voice transcript locally.") }
        }
    }

    fun startAudioRecording() {
        if (_studioState.value.isRecordingAudio || _studioState.value.isTranscribing) return
        val started = wavRecorder.start(viewModelScope) {
            stopAndTranscribeAudio()
        }
        if (!started) {
            _studioState.update { it.copy(transcribeError = "Could not start microphone recorder.") }
            return
        }
        _studioState.update {
            it.copy(
                isRecordingAudio = true,
                recordingSeconds = 0,
                transcribeError = null
            )
        }
        recordTimerJob?.cancel()
        recordTimerJob = viewModelScope.launch {
            while (_studioState.value.isRecordingAudio) {
                delay(1000L)
                _studioState.update { it.copy(recordingSeconds = it.recordingSeconds + 1) }
            }
        }
    }

    fun stopAndTranscribeAudio() {
        if (!_studioState.value.isRecordingAudio) return
        recordTimerJob?.cancel()
        val wavBytes = wavRecorder.stopAndBuildWav()
        _studioState.update { it.copy(isRecordingAudio = false) }
        if (wavBytes == null) {
            _studioState.update {
                it.copy(
                    transcribeError = "Recording was too short. Hold or speak for at least 1 second."
                )
            }
            return
        }

        transcribeJob?.cancel()
        transcribeJob = viewModelScope.launch {
            _studioState.update { it.copy(isTranscribing = true, transcribeError = null) }
            try {
                val transcript = geminiService.transcribeWavAudio(wavBytes)
                _studioState.update {
                    it.copy(
                        isTranscribing = false,
                        latestTranscript = transcript
                    )
                }
                aiStudioDao.insertCreation(
                    AiCreationRecord(
                        id = UUID.randomUUID().toString(),
                        kind = "transcript",
                        title = transcript.take(64),
                        content = transcript,
                        modelUsed = "gemini-3.5-flash-lite",
                        createdAt = System.currentTimeMillis()
                    )
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Transcription timed out", e)
                _studioState.update {
                    it.copy(
                        isTranscribing = false,
                        transcribeError = "Audio transcription timed out. Please try a shorter clip."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio transcription failed", e)
                _studioState.update {
                    it.copy(
                        isTranscribing = false,
                        transcribeError = e.localizedMessage ?: "Audio transcription failed."
                    )
                }
            }
        }
    }

    fun generateMusic(prompt: String, styleHint: String, onTrackReady: (MediaItem) -> Unit) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _studioState.value.isGeneratingMusic) return

        val modelChoice = _studioState.value.selectedLyriaModel
        musicJob?.cancel()
        musicJob = viewModelScope.launch {
            _studioState.update {
                it.copy(
                    isGeneratingMusic = true,
                    musicError = null
                )
            }
            try {
                val result = geminiService.generateMusicTrack(
                    context = getApplication(),
                    modelChoice = modelChoice,
                    prompt = cleanPrompt,
                    styleHint = styleHint
                )
                val title = cleanPrompt.take(72)
                val offlineEntity = OfflineMediaEntity(
                    id = "lyria_${System.currentTimeMillis()}",
                    title = title,
                    channel = modelChoice.label,
                    filePath = result.filePath,
                    mimeType = result.mimeType,
                    sizeBytes = result.sizeBytes
                )
                offlineRepo.saveEntity(offlineEntity)
                val playableItem = offlineEntity.toMediaItem()

                aiStudioDao.insertCreation(
                    AiCreationRecord(
                        id = UUID.randomUUID().toString(),
                        kind = "music",
                        title = title,
                        content = buildString {
                            append(cleanPrompt)
                            if (styleHint.isNotBlank()) append(" • Style: $styleHint")
                            if (result.captionText.isNotBlank()) append("\n${result.captionText}")
                        },
                        modelUsed = result.modelUsed,
                        createdAt = System.currentTimeMillis()
                    )
                )

                _studioState.update {
                    it.copy(
                        isGeneratingMusic = false,
                        latestMusicItem = playableItem,
                        latestMusicCaption = result.captionText,
                        cloudNotice = "Generated with ${modelChoice.label} and saved to Offline Library."
                    )
                }
                onTrackReady(playableItem)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Music generation timed out", e)
                _studioState.update {
                    it.copy(
                        isGeneratingMusic = false,
                        musicError = "Music generation timed out. Try Lyria 3 Clip for faster generation."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Music generation failed", e)
                _studioState.update {
                    it.copy(
                        isGeneratingMusic = false,
                        musicError = e.localizedMessage ?: "Music generation failed."
                    )
                }
            }
        }
    }

    fun deleteCloudCreation(creationId: String) {
        viewModelScope.launch {
            aiStudioDao.deleteCreation(creationId)
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCleared() {
        super.onCleared()
        chatJob?.cancel()
        liveJob?.cancel()
        recordTimerJob?.cancel()
        transcribeJob?.cancel()
        musicJob?.cancel()
        GlobalScope.launch(Dispatchers.IO + NonCancellable) {
            runCatching { geminiService.stopLiveVoiceConversation() }
        }
        wavRecorder.release()
    }
}
