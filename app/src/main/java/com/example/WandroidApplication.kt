package com.example

import android.app.Application
import com.example.data.local.SessionPreferences
import com.example.data.remote.WanAndroidApi
import com.example.data.repository.WandroidRepository

class WandroidApplication : Application() {
    lateinit var repository: WandroidRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val preferences = SessionPreferences(this)
        val api = WanAndroidApi(preferences)
        repository = WandroidRepository(api, preferences)
    }
}
