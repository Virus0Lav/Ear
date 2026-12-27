package com.example.data

import android.app.Application
import com.example.sensors.AcousticToneEngine
import com.example.sensors.AudioFrictionEngine
import com.example.sensors.BlePenManager
import com.example.sensors.FeedbackManager
import com.example.sensors.PhoneSensorFusion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: PenWriteDatabase = PenWriteDatabase.getInstance(application)
    val repository: PenRepository = PenRepository(
        sampleDao = database.trainingSampleDao(),
        logDao = database.diagnosticLogDao(),
        transcriptDao = database.transcriptDao(),
    )

    private val logger: (String, String, String, String) -> Unit = { channel, tag, message, hex ->
        appScope.launch(Dispatchers.IO) {
            repository.appendLog(channel = channel, tag = tag, message = message, payloadHex = hex)
        }
    }

    val blePenManager = BlePenManager(application, appScope, logger)
    val audioEngine = AudioFrictionEngine(application, appScope, logger)
    val toneEngine = AcousticToneEngine(application)
    val phoneSensors = PhoneSensorFusion(application, appScope)
    val feedback = FeedbackManager(application)
}
