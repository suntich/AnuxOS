package com.example

import android.app.Application
import com.example.data.ContainerRepository
import com.example.data.SettingsRepository
import com.example.root.RootShellManager

class AnuxApplication : Application() {

    lateinit var rootShellManager: RootShellManager
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var containerRepository: ContainerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        RootShellManager.configureLibsu()
        rootShellManager = RootShellManager()
        settingsRepository = SettingsRepository(applicationContext)
        containerRepository = ContainerRepository(
            context = applicationContext,
            rootShell = rootShellManager
        )
    }
}
