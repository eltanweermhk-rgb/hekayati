package com.hekayati.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ProjectEntity::class, CharacterEntity::class, SceneEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    abstract fun scenes(): SceneDao
    abstract fun characters(): CharacterDao
}
