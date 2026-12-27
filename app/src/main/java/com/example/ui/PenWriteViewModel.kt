package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppContainer
import com.example.data.BleConnectionState
import com.example.data.BleDeviceItem
import com.example.data.ConfusionReport
import com.example.data.DiagnosticLogEntity
import com.example.data.MicSource
import com.example.data.PredictionResult
import com.example.data.QualityGateResult
import com.example.data.TrainingSample
import com.example.data.TrainingStage
import com.example.data.WrittenTranscriptEntity
import com.example.ml.DspFeatureExtractor
import com.example.ml.HandwritingClassifier
import com.example.ml.WordPriorEngine
import com.example.sensors.AudioUiSnapshot
import com.example.sensors.BleUiSnapshot
import com.example.sensors.PhoneSensorsSnapshot
import com.example.sensors.ToneEngineState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PenWriteUiState(
    val activeStage: TrainingStage = TrainingStage.STAGE_1,
    val selectedTrainLabel: String = "a",
    val isCapturing: Boolean = false,
    val captureProgress: Float = 0f,
    val captureMode: String = "",
    val lastQualityGate: QualityGateResult? = null,
    val lastSavedMessage: String? = null,
    val writtenText: String = "",
    val lastPrediction: PredictionResult? = null,
    val wordSuggestions: List<String> = WordPriorEngine.suggest("", TrainingStage.STAGE_1),
    val confusionReport: ConfusionReport? = null,
    val isEvaluating: Boolean = false,
    val voicePromptsEnabled: Boolean = true,
    val showSetupSheet: Boolean = false,
    val inEarOffChecked: Boolean = false,
    val phoneSteadyChecked: Boolean = false,
    val statusBanner: String? = null,
)

class PenWriteViewModel(private val container: AppContainer) : ViewModel() {
    private val repository = container.repository
    val bleManager = container.blePenManager
    val audioEngine = container.audioEngine
    val toneEngine = container.toneEngine
    val phoneSensors = container.phoneSensors
    val feedback = container.feedback

    val bleState: StateFlow<BleUiSnapshot> = bleManager.state
    val audioState: StateFlow<AudioUiSnapshot> = audioEngine.state
    val toneState: StateFlow<ToneEngineState> = toneEngine.state
    val phoneSensorState: StateFlow<PhoneSensorsSnapshot> = phoneSensors.state

    val allSamples: StateFlow<List<TrainingSample>> = repository.allSamples
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentLogs: StateFlow<List<DiagnosticLogEntity>> = repository.recentLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedTranscripts: StateFlow<List<WrittenTranscriptEntity>> = repository.savedTranscripts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(PenWriteUiState())
    val uiState: StateFlow<PenWriteUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>()
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var captureJob: Job? = null

    init {
        phoneSensors.start()
        viewModelScope.launch {
            allSamples.collect { samples ->
                if (samples.size >= 2) {
                    evaluateModel(samples, silent = true)
                } else {
                    _uiState.update { it.copy(confusionReport = null) }
                }
            }
        }
    }

    fun openSetupSheet() {
        toneEngine.refreshVolume()
        bleManager.refreshPairedDevices()
        _uiState.update { it.copy(showSetupSheet = true) }
    }

    fun closeSetupSheet() {
        _uiState.update { it.copy(showSetupSheet = false) }
    }

    fun toggleInEarOffChecked() {
        _uiState.update { it.copy(inEarOffChecked = !it.inEarOffChecked) }
    }

    fun togglePhoneSteadyChecked() {
        _uiState.update { it.copy(phoneSteadyChecked = !it.phoneSteadyChecked) }
    }

    fun refreshVolume() {
        toneEngine.refreshVolume()
    }

    fun toggleVoicePrompts() {
        val next = !_uiState.value.voicePromptsEnabled
        feedback.voicePromptsEnabled = next
        _uiState.update { it.copy(voicePromptsEnabled = next) }
    }

    fun selectStage(stage: TrainingStage) {
        _uiState.update { state ->
            val label = if (state.selectedTrainLabel in stage.labels) state.selectedTrainLabel else stage.labels.first()
            state.copy(
                activeStage = stage,
                selectedTrainLabel = label,
                wordSuggestions = WordPriorEngine.suggest(state.writtenText, stage),
            )
        }
    }

    fun selectTrainLabel(label: String) {
        _uiState.update { it.copy(selectedTrainLabel = label, lastQualityGate = null) }
    }

    fun startBleScan(autoConnectCmf: Boolean = false) {
        bleManager.startScan(autoConnectCmf = autoConnectCmf)
    }

    fun stopBleScan() {
        bleManager.stopScan()
    }

    fun connectBleDevice(device: BleDeviceItem) {
        bleManager.connectByAddress(device.address)
    }

    fun disconnectBle() {
        bleManager.disconnect()
    }

    fun startScoMic() {
        audioEngine.start(preferBluetoothSco = true)
    }

    fun switchToPhoneMic() {
        audioEngine.switchToPhoneMic()
    }

    fun stopMic() {
        audioEngine.stop()
    }

    fun toggleTone17kHz() {
        toneEngine.toggle()
        val playing = toneEngine.state.value.isPlaying
        viewModelScope.launch(Dispatchers.IO) {
            repository.appendLog("TONE", if (playing) "17KHZ_ON" else "17KHZ_OFF", "17 kHz speaker tone ${if (playing) "started" else "stopped"} (vol=${toneEngine.state.value.mediaVolumePercent}%)")
        }
    }

    fun setVendorActionTag(tag: String) {
        bleManager.setActionTag(tag)
    }

    fun clearTouchLogs() {
        bleManager.clearTouchLogs()
    }

    fun toggleCmfFilter() {
        bleManager.setCmfOnlyFilter(!bleState.value.cmfOnlyFilter)
    }

    fun recordTrainingSample() {
        if (_uiState.value.isCapturing) return
        if (!audioEngine.state.value.isRunning) {
            // Auto-start mic if permission already granted
            if (audioEngine.hasRecordPermission()) {
                audioEngine.start(preferBluetoothSco = bleState.value.connectionState == BleConnectionState.CONNECTED)
            }
        }
        val targetLabel = _uiState.value.selectedTrainLabel
        val stage = _uiState.value.activeStage
        runTimedCapture(mode = "train") {
            val sample = extractCurrentWindow(label = targetLabel, stageId = stage.id)
            val isBleConnected = bleState.value.connectionState == BleConnectionState.CONNECTED
            val gate = DspFeatureExtractor.validateQuality(
                sample = sample,
                bleConnected = isBleConnected,
                isStillLabel = targetLabel == "still",
            )
            if (gate.accepted) {
                withContext(Dispatchers.IO) { repository.saveSample(sample) }
                feedback.playSampleAccepted()
                val newCount = allSamples.value.count { it.label == targetLabel } + 1
                var nextLabel = targetLabel
                var msg = "'$targetLabel' saved ($newCount/${stage.targetPerLabel})"
                if (newCount >= stage.targetPerLabel) {
                    val idx = stage.labels.indexOf(targetLabel)
                    if (idx >= 0 && idx + 1 < stage.labels.size) {
                        nextLabel = stage.labels[idx + 1]
                        msg = "'$targetLabel' complete! Next: '$nextLabel'"
                        feedback.speak("$targetLabel complete, next $nextLabel")
                    } else {
                        msg = "All ${stage.title} labels complete!"
                        feedback.speak("Calibration complete")
                    }
                }
                _uiState.update {
                    it.copy(
                        selectedTrainLabel = nextLabel,
                        lastQualityGate = gate,
                        lastSavedMessage = msg,
                    )
                }
            } else {
                feedback.playSampleRejected()
                feedback.speak("dobara likho")
                _uiState.update {
                    it.copy(
                        lastQualityGate = gate,
                        lastSavedMessage = gate.reason.hinglishMessage,
                    )
                }
            }
        }
    }

    fun captureAndRecognizeLetter() {
        if (_uiState.value.isCapturing) return
        val samples = allSamples.value
        if (samples.size < 2) {
            viewModelScope.launch {
                _toastEvents.emit("Pehle Train tab me kam se kam 2 samples record karo")
            }
            return
        }
        if (!audioEngine.state.value.isRunning && audioEngine.hasRecordPermission()) {
            audioEngine.start(preferBluetoothSco = bleState.value.connectionState == BleConnectionState.CONNECTED)
        }
        runTimedCapture(mode = "write") {
            val stage = _uiState.value.activeStage
            val query = extractCurrentWindow(label = "?", stageId = stage.id)
            val prediction = withContext(Dispatchers.Default) {
                HandwritingClassifier.predict(query, samples)
            }
            if (prediction == null) {
                feedback.playSampleRejected()
                _toastEvents.emit("Prediction failed — dobara likho")
                return@runTimedCapture
            }
            if (prediction.isLowConfidence) {
                feedback.playSampleRejected()
                feedback.speak("dobara likho")
            } else {
                feedback.playSampleAccepted()
            }

            _uiState.update { state ->
                val appended = when (prediction.topLabel) {
                    "still" -> state.writtenText
                    "space" -> if (state.writtenText.endsWith(" ") || state.writtenText.isEmpty()) state.writtenText else "${state.writtenText} "
                    else -> state.writtenText + prediction.topLabel
                }
                state.copy(
                    writtenText = appended,
                    lastPrediction = prediction,
                    wordSuggestions = WordPriorEngine.suggest(appended, state.activeStage),
                )
            }
        }
    }

    private fun runTimedCapture(mode: String, onComplete: suspend () -> Unit) {
        captureJob?.cancel()
        captureJob = viewModelScope.launch {
            feedback.playCaptureStart()
            _uiState.update { it.copy(isCapturing = true, captureProgress = 0f, captureMode = mode) }
            val durationMs = 2000L
            val steps = 25
            val stepMs = durationMs / steps
            for (i in 1..steps) {
                delay(stepMs)
                _uiState.update { it.copy(captureProgress = i.toFloat() / steps.toFloat()) }
            }
            try {
                onComplete()
            } finally {
                _uiState.update { it.copy(isCapturing = false, captureProgress = 0f, captureMode = "") }
            }
        }
    }

    private fun extractCurrentWindow(label: String, stageId: String): TrainingSample {
        val pcm = audioEngine.sliceRecentSamples(2000)
        val rssi = bleManager.sliceRecentRssi(2000L)
        val accel = phoneSensors.sliceRecentAccel(2000L)
        val wifiDelta = phoneSensors.recentWifiDelta(2000L)
        val touches = bleManager.countRecentTouchEvents(2000L)
        val micSrc = audioEngine.state.value.source.takeIf { it != MicSource.NONE }?.badge ?: "NONE"
        return DspFeatureExtractor.extractSample(
            label = label,
            stageId = stageId,
            micSource = micSrc,
            pcm = pcm,
            rssiRaw = rssi,
            accelRaw = accel,
            wifiRssiDelta = wifiDelta,
            touchEventCount = touches,
        )
    }

    fun replaceLastChar(replacement: String) {
        _uiState.update { state ->
            val base = if (state.writtenText.isNotEmpty()) state.writtenText.dropLast(1) else ""
            val updated = when (replacement) {
                "still" -> base
                "space" -> "$base "
                else -> base + replacement
            }
            state.copy(
                writtenText = updated,
                wordSuggestions = WordPriorEngine.suggest(updated, state.activeStage),
            )
        }
    }

    fun applyWordSuggestion(word: String) {
        _uiState.update { state ->
            val prefix = if (state.writtenText.contains(" ")) {
                state.writtenText.substringBeforeLast(" ") + " "
            } else ""
            val updated = "$prefix$word "
            state.copy(
                writtenText = updated,
                wordSuggestions = WordPriorEngine.suggest(updated, state.activeStage),
            )
        }
    }

    fun appendSpace() {
        _uiState.update { state ->
            val updated = "${state.writtenText} "
            state.copy(
                writtenText = updated,
                wordSuggestions = WordPriorEngine.suggest(updated, state.activeStage),
            )
        }
    }

    fun backspace() {
        _uiState.update { state ->
            val updated = state.writtenText.dropLast(1)
            state.copy(
                writtenText = updated,
                wordSuggestions = WordPriorEngine.suggest(updated, state.activeStage),
            )
        }
    }

    fun clearWrittenText() {
        _uiState.update { state ->
            state.copy(
                writtenText = "",
                lastPrediction = null,
                wordSuggestions = WordPriorEngine.suggest("", state.activeStage),
            )
        }
    }

    fun speakWrittenText() {
        val text = _uiState.value.writtenText.trim()
        if (text.isEmpty()) {
            viewModelScope.launch { _toastEvents.emit("Read karne ke liye pehle kuch likho") }
        } else {
            feedback.speak(text, force = true)
        }
    }

    fun saveWrittenTranscript() {
        val text = _uiState.value.writtenText.trim()
        if (text.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveTranscript(text)
            _toastEvents.emit("Saved locally")
        }
    }

    fun deleteTranscript(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteTranscript(id)
        }
    }

    fun deleteLastSample() {
        val label = _uiState.value.selectedTrainLabel
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.deleteLastForLabel(label)
            _toastEvents.emit(if (count > 0) "Deleted last '$label' sample" else "No sample for '$label'")
        }
    }

    fun clearCurrentLabel() {
        val label = _uiState.value.selectedTrainLabel
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.clearLabel(label)
            _toastEvents.emit("Cleared $count samples for '$label'")
        }
    }

    fun triggerEvaluation() {
        evaluateModel(allSamples.value, silent = false)
    }

    private fun evaluateModel(samples: List<TrainingSample>, silent: Boolean) {
        if (samples.size < 2) {
            if (!silent) {
                viewModelScope.launch { _toastEvents.emit("LOO-CV ke liye kam se kam 2 samples chahiye") }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isEvaluating = true) }
            val report = withContext(Dispatchers.Default) {
                HandwritingClassifier.leaveOneOutEvaluate(samples)
            }
            _uiState.update { it.copy(confusionReport = report, isEvaluating = false) }
            if (!silent && report != null) {
                _toastEvents.emit("LOO-CV: ${"%.1f".format(report.accuracyPercent)}% (${report.correctCount}/${report.evaluatedCount})")
            }
        }
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        repository.exportBackupJson()
    }

    fun restoreBackupJson(json: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = repository.importBackupJson(json)
            res.onSuccess { count ->
                _toastEvents.emit("Restored $count samples")
            }.onFailure { err ->
                _toastEvents.emit("Restore failed: ${err.message}")
            }
        }
    }

    suspend fun buildLogsText(): String = withContext(Dispatchers.IO) {
        repository.formatLogsForShare()
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearLogs()
            _toastEvents.emit("Diagnostic logs cleared")
        }
    }

    override fun onCleared() {
        captureJob?.cancel()
        phoneSensors.stop()
        super.onCleared()
    }
}

class PenWriteViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PenWriteViewModel::class.java)) {
            return PenWriteViewModel(container) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
