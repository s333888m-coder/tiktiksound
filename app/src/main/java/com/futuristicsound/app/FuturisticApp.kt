package com.futuristicsound.app

import android.app.Application
import com.futuristicsound.app.audio.FuturisticSoundEngine
import com.futuristicsound.app.data.SoundRepository

class FuturisticApp : Application() {

    lateinit var repository: SoundRepository
        private set

    lateinit var soundEngine: FuturisticSoundEngine
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        repository = SoundRepository(this)
        soundEngine = FuturisticSoundEngine(this, repository)
        soundEngine.initializeAsync()
    }

    companion object {
        lateinit var instance: FuturisticApp
            private set
    }
}
