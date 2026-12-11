package com.example

import android.app.Application
import com.example.data.local.JyStoryDatabase
import com.example.data.local.ReaderPreferences
import com.example.data.remote.DictionaryNetworkModule
import com.example.data.repository.StoryRepository
import com.example.player.AudioController
import com.example.player.TtsSpeaker
import com.example.util.CrashLog
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AppContainer(application: Application) {
    private val database by lazy { JyStoryDatabase.getInstance(application) }
    val preferences by lazy { ReaderPreferences(application) }
    val repository by lazy {
        StoryRepository(
            context = application,
            storyDao = database.storyDao(),
            chapterDao = database.chapterDao(),
            wordDao = database.wordDao(),
            dictionaryApi = DictionaryNetworkModule.dictionaryApi,
            translateApi = DictionaryNetworkModule.translateApi,
            sentenceProxy = DictionaryNetworkModule.egyptianProxy,
            preferences = preferences,
        )
    }
    val audioController by lazy { AudioController(application) }
    val ttsSpeaker by lazy { TtsSpeaker(application) }
}

class JyStoryApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        // Saves the stack trace of a crash so it can be read on the next launch.
        CrashLog.install(this)
        container = AppContainer(this)
    }
}
