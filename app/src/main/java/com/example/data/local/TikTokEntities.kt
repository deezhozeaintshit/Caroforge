package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.data.tiktok.TikTokLogEntry
import com.example.data.tiktok.TikTokPostStatus
import com.example.data.tiktok.TikTokPostingMode
import com.example.data.tiktok.TikTokQueueItem
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tiktok_queue")
data class TikTokQueueEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val productTitle: String,
    val scheduledAtMs: Long,
    val approvedCaption: String,
    val approvedHashtagsJson: String,
    val approvedPinnedComment: String,
    val aiContentLabel: Boolean,
    val productLinkChecked: Boolean,
    val mode: String,
    val status: String,
    val publishId: String,
    val errorReason: String?,
    val attempts: Int,
    val duplicateConfirmed: Boolean,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): TikTokQueueItem = TikTokQueueItem(
        id = id,
        productId = productId,
        productTitle = productTitle,
        scheduledAtMs = scheduledAtMs,
        approvedCaption = approvedCaption,
        approvedHashtags = ProductJsonCodec.decodeStringList(approvedHashtagsJson),
        approvedPinnedComment = approvedPinnedComment,
        aiContentLabel = aiContentLabel,
        productLinkChecked = productLinkChecked,
        mode = TikTokPostingMode.fromName(mode),
        status = TikTokPostStatus.fromName(status),
        publishId = publishId,
        errorReason = errorReason,
        attempts = attempts,
        duplicateConfirmed = duplicateConfirmed,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(item: TikTokQueueItem): TikTokQueueEntity = TikTokQueueEntity(
            id = item.id,
            productId = item.productId,
            productTitle = item.productTitle,
            scheduledAtMs = item.scheduledAtMs,
            approvedCaption = item.approvedCaption,
            approvedHashtagsJson = ProductJsonCodec.encodeStringList(item.approvedHashtags),
            approvedPinnedComment = item.approvedPinnedComment,
            aiContentLabel = item.aiContentLabel,
            productLinkChecked = item.productLinkChecked,
            mode = item.mode.name,
            status = item.status.name,
            publishId = item.publishId,
            errorReason = item.errorReason,
            attempts = item.attempts,
            duplicateConfirmed = item.duplicateConfirmed,
            createdAt = item.createdAt,
            updatedAt = System.currentTimeMillis()
        )
    }
}

@Entity(tableName = "tiktok_logs")
data class TikTokLogEntity(
    @PrimaryKey val id: String,
    val timestampMs: Long,
    val productId: String,
    val productTitle: String,
    val mode: String,
    val outcomeStatus: String,
    val tiktokPostId: String,
    val errorReason: String
) {
    fun toDomain(): TikTokLogEntry = TikTokLogEntry(
        id = id,
        timestampMs = timestampMs,
        productId = productId,
        productTitle = productTitle,
        mode = TikTokPostingMode.fromName(mode),
        outcomeStatus = TikTokPostStatus.fromName(outcomeStatus),
        tiktokPostId = tiktokPostId,
        errorReason = errorReason
    )

    companion object {
        fun fromDomain(entry: TikTokLogEntry): TikTokLogEntity = TikTokLogEntity(
            id = entry.id,
            timestampMs = entry.timestampMs,
            productId = entry.productId,
            productTitle = entry.productTitle,
            mode = entry.mode.name,
            outcomeStatus = entry.outcomeStatus.name,
            tiktokPostId = entry.tiktokPostId,
            errorReason = entry.errorReason
        )
    }
}

@Dao
interface TikTokQueueDao {
    @Query("SELECT * FROM tiktok_queue ORDER BY scheduledAtMs ASC, createdAt ASC")
    fun observeAll(): Flow<List<TikTokQueueEntity>>

    @Query("SELECT * FROM tiktok_queue ORDER BY scheduledAtMs ASC, createdAt ASC")
    suspend fun getAll(): List<TikTokQueueEntity>

    @Query("SELECT * FROM tiktok_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TikTokQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TikTokQueueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TikTokQueueEntity>)

    @Query("DELETE FROM tiktok_queue WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tiktok_queue WHERE status IN ('QUEUED', 'FAILED')")
    suspend fun clearPending()
}

@Dao
interface TikTokLogDao {
    @Query("SELECT * FROM tiktok_logs ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TikTokLogEntity>>

    @Query("SELECT * FROM tiktok_logs ORDER BY timestampMs DESC")
    suspend fun getAll(): List<TikTokLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TikTokLogEntity)
}
