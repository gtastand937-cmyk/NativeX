package com.example.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Update
    suspend fun update(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface BuildDao {
    @Query("SELECT * FROM builds ORDER BY startedAtMs DESC")
    fun observeAllBuilds(): Flow<List<BuildRecordEntity>>

    @Query("SELECT * FROM builds WHERE projectId = :projectId ORDER BY startedAtMs DESC")
    fun observeBuildsForProject(projectId: String): Flow<List<BuildRecordEntity>>

    @Query("SELECT * FROM builds WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BuildRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(build: BuildRecordEntity)

    @Query("DELETE FROM builds WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ApkArtifactDao {
    @Query("SELECT * FROM apk_artifacts ORDER BY createdAtMs DESC")
    fun observeAllApks(): Flow<List<ApkArtifactEntity>>

    @Query("SELECT * FROM apk_artifacts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ApkArtifactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(artifact: ApkArtifactEntity)

    @Query("DELETE FROM apk_artifacts WHERE id = :id")
    suspend fun deleteById(id: String)
}
