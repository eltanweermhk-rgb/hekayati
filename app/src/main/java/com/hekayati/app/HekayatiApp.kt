package com.hekayati.app

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.room.Room
import com.hekayati.app.data.AppDatabase
import com.hekayati.app.data.FileStore
import com.hekayati.app.data.Repository
import com.hekayati.app.pipeline.PipelineSession
import org.opencv.android.OpenCVLoader

class HekayatiApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (!OpenCVLoader.initLocal()) Log.e("Hekayati", "OpenCV failed to load")
        container = AppContainer(this)
    }
}

/** Manual dependency container: small app, no DI framework needed yet. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "hekayati.db").build()
    val files = FileStore(context)
    val repo = Repository(db, files)

    /** Hands the photo from capture → enhance → cutout without writing temp files. */
    val pipeline = PipelineSession()
}
