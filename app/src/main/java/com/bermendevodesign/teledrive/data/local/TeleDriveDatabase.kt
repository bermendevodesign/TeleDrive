package com.bermendevodesign.teledrive.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [FolderEntity::class, FileEntity::class, TransferEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class TeleDriveDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun fileDao(): FileDao
    abstract fun transferDao(): TransferDao

    companion object {
        @Volatile private var INSTANCE: TeleDriveDatabase? = null

        fun get(context: Context): TeleDriveDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                TeleDriveDatabase::class.java,
                "teledrive.db"
            ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
        }
    }
}
