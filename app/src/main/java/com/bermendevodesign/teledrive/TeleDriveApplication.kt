package com.bermendevodesign.teledrive

import android.app.Application
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository

class TeleDriveApplication : Application() {
    lateinit var repository: TeleDriveRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = TeleDriveRepository(this)
    }
}
