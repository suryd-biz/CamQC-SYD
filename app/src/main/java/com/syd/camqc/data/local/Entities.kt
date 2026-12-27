package com.syd.camqc.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "inspection_groups",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class InspectionGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val division: String, // Jenis Pekerjaan: Struktur, Arsitektur, MEP, K3, Defect List
    val itemName: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "photo_records",
    foreignKeys = [
        ForeignKey(
            entity = InspectionGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId")]
)
data class PhotoRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val filePath: String,
    val asLocation: String,
    val status: String, // Progress, Before, After, Approved
    val note: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timestamp: Long = System.currentTimeMillis()
)
