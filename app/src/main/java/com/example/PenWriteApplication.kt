package com.example

import android.app.Application
import com.example.data.AppContainer

class PenWriteApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        container.blePenManager.release()
        container.audioEngine.release()
        container.toneEngine.release()
        container.phoneSensors.release()
        container.feedback.release()
        super.onTerminate()
    }
}
