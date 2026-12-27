package com.syd.camqc.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface QcDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun getAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity): Long

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Delete
    suspend fun deleteProject(project: ProjectEntity)

    @Query("SELECT * FROM inspection_groups WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun getGroupsByProject(projectId: Long): Flow<List<InspectionGroupEntity>>

    @Query("SELECT * FROM inspection_groups WHERE id = :groupId LIMIT 1")
    suspend fun getGroupById(groupId: Long): InspectionGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: InspectionGroupEntity): Long

    @Update
    suspend fun updateGroup(group: InspectionGroupEntity)

    @Delete
    suspend fun deleteGroup(group: InspectionGroupEntity)

    @Query("SELECT * FROM photo_records WHERE groupId = :groupId ORDER BY timestamp DESC")
    fun getPhotosByGroup(groupId: Long): Flow<List<PhotoRecordEntity>>

    @Query("SELECT COUNT(*) FROM photo_records WHERE groupId = :groupId")
    fun getPhotoCountByGroup(groupId: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhoto(photo: PhotoRecordEntity): Long

    @Update
    suspend fun updatePhoto(photo: PhotoRecordEntity)

    @Delete
    suspend fun deletePhoto(photo: PhotoRecordEntity)
}
