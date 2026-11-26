package com.hekayati.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query(
        """
        SELECT p.id AS id, p.title AS title, p.updatedAt AS updatedAt, c.cutoutPath AS cutoutPath
        FROM projects p
        LEFT JOIN scenes s ON s.projectId = p.id AND s.position = 0
        LEFT JOIN characters c ON c.id = s.characterId
        ORDER BY p.updatedAt DESC
        """,
    )
    fun observeCards(): Flow<List<ProjectCard>>

    @Insert
    suspend fun insert(project: ProjectEntity): Long

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun get(id: Long): ProjectEntity?

    @Query("UPDATE projects SET updatedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SceneDao {
    @Insert
    suspend fun insert(scene: SceneEntity): Long

    @Update
    suspend fun update(scene: SceneEntity)

    @Query("SELECT * FROM scenes WHERE projectId = :projectId ORDER BY position")
    fun observeForProject(projectId: Long): Flow<List<SceneEntity>>

    @Query("SELECT * FROM scenes WHERE projectId = :projectId ORDER BY position")
    suspend fun forProject(projectId: Long): List<SceneEntity>
}

@Dao
interface CharacterDao {
    @Insert
    suspend fun insert(character: CharacterEntity): Long

    @Query("SELECT * FROM characters WHERE id = :id")
    suspend fun get(id: Long): CharacterEntity?
}
