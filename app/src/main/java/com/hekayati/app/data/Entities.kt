package com.hekayati.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/** A character lives in the shared library and can be reused across films. */
@Entity(tableName = "characters")
data class CharacterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val cutoutPath: String,
    val sourcePath: String,
    val createdAt: Long,
)

@Entity(
    tableName = "scenes",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("projectId")],
)
data class SceneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val position: Int,
    val background: String,
    val characterId: Long?,
    val motion: String,
    val durationMs: Long,
)

/** Row for the projects grid: the project plus its first scene's character image. */
data class ProjectCard(
    val id: Long,
    val title: String,
    val updatedAt: Long,
    val cutoutPath: String?,
)
