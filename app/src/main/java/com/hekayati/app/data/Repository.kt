package com.hekayati.app.data

import android.graphics.Bitmap
import androidx.room.withTransaction
import com.hekayati.app.engine.anim.Motion
import com.hekayati.app.engine.render.Background
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class Repository(private val db: AppDatabase, val files: FileStore) {

    fun projectCards(): Flow<List<ProjectCard>> = db.projects().observeCards()

    suspend fun project(id: Long): ProjectEntity? = db.projects().get(id)

    fun scenes(projectId: Long): Flow<List<SceneEntity>> = db.scenes().observeForProject(projectId)

    /** Creates a project with one ready-to-use scene. */
    suspend fun createProject(title: String): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val id = db.projects().insert(ProjectEntity(title = title, createdAt = now, updatedAt = now))
        db.scenes().insert(
            SceneEntity(
                projectId = id,
                position = 0,
                background = Background.GARDEN.key,
                characterId = null,
                motion = Motion.JUMP.key,
                durationMs = 5_000,
            ),
        )
        id
    }

    /** Scenes go with the project (cascade). Characters stay in the library. */
    suspend fun deleteProject(id: Long) = db.projects().delete(id)

    suspend fun updateScene(scene: SceneEntity) {
        db.scenes().update(scene)
        db.projects().touch(scene.projectId, System.currentTimeMillis())
    }

    suspend fun character(id: Long): CharacterEntity? = db.characters().get(id)

    suspend fun saveCharacter(name: String, cutout: Bitmap, source: Bitmap): Long {
        val (cutoutPath, sourcePath) = withContext(Dispatchers.IO) { files.saveCharacter(cutout, source) }
        return db.characters().insert(
            CharacterEntity(
                name = name,
                cutoutPath = cutoutPath,
                sourcePath = sourcePath,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun assignCharacterToFirstScene(projectId: Long, characterId: Long) {
        val scene = db.scenes().forProject(projectId).firstOrNull() ?: return
        updateScene(scene.copy(characterId = characterId))
    }
}
