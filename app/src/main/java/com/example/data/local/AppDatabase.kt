package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import com.example.data.model.CopyTone
import com.example.data.model.ProcessingStatus
import com.example.data.model.ProductItem
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val orderIndex: Int,
    val sourceFileName: String,
    val screenshotPath: String,
    val cropPath: String?,
    val cropUsable: Boolean,
    val status: String,
    val progress: Float,
    val statusDetail: String,
    val errorMessage: String?,
    val retryCount: Int,
    val extractedJson: String,
    val slidesJson: String,
    val alternativeHooksJson: String,
    val captionPackJson: String,
    val complianceWarningsJson: String,
    val tone: String,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): ProductItem = ProductItem(
        id = id,
        orderIndex = orderIndex,
        sourceFileName = sourceFileName,
        screenshotPath = screenshotPath,
        cropPath = cropPath,
        cropUsable = cropUsable,
        status = runCatching { ProcessingStatus.valueOf(status) }.getOrDefault(ProcessingStatus.WAITING),
        progress = progress,
        statusDetail = statusDetail,
        errorMessage = errorMessage,
        retryCount = retryCount,
        extracted = ProductJsonCodec.decodeExtracted(extractedJson),
        slides = ProductJsonCodec.decodeSlides(slidesJson).ifEmpty { ProductItem.defaultEmptySlides() },
        alternativeHooks = ProductJsonCodec.decodeStringList(alternativeHooksJson),
        captionPack = ProductJsonCodec.decodeCaptionPack(captionPackJson),
        complianceWarnings = ProductJsonCodec.decodeWarnings(complianceWarningsJson),
        tone = CopyTone.fromName(tone),
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(item: ProductItem): ProductEntity = ProductEntity(
            id = item.id,
            orderIndex = item.orderIndex,
            sourceFileName = item.sourceFileName,
            screenshotPath = item.screenshotPath,
            cropPath = item.cropPath,
            cropUsable = item.cropUsable,
            status = item.status.name,
            progress = item.progress,
            statusDetail = item.statusDetail,
            errorMessage = item.errorMessage,
            retryCount = item.retryCount,
            extractedJson = ProductJsonCodec.encodeExtracted(item.extracted),
            slidesJson = ProductJsonCodec.encodeSlides(item.slides),
            alternativeHooksJson = ProductJsonCodec.encodeStringList(item.alternativeHooks),
            captionPackJson = ProductJsonCodec.encodeCaptionPack(item.captionPack),
            complianceWarningsJson = ProductJsonCodec.encodeWarnings(item.complianceWarnings),
            tone = item.tone.name,
            createdAt = item.createdAt,
            updatedAt = item.updatedAt
        )
    }
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY orderIndex ASC, createdAt ASC")
    fun observeAll(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY orderIndex ASC, createdAt ASC")
    suspend fun getAll(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ProductEntity>)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM products")
    suspend fun deleteAll()
}

@Database(
    entities = [ProductEntity::class, TikTokQueueEntity::class, TikTokLogEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun tikTokQueueDao(): TikTokQueueDao
    abstract fun tikTokLogDao(): TikTokLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tiktok_queue (
                        id TEXT NOT NULL PRIMARY KEY,
                        productId TEXT NOT NULL,
                        productTitle TEXT NOT NULL,
                        scheduledAtMs INTEGER NOT NULL,
                        approvedCaption TEXT NOT NULL,
                        approvedHashtagsJson TEXT NOT NULL,
                        approvedPinnedComment TEXT NOT NULL,
                        aiContentLabel INTEGER NOT NULL,
                        productLinkChecked INTEGER NOT NULL,
                        mode TEXT NOT NULL,
                        status TEXT NOT NULL,
                        publishId TEXT NOT NULL,
                        errorReason TEXT,
                        attempts INTEGER NOT NULL,
                        duplicateConfirmed INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tiktok_logs (
                        id TEXT NOT NULL PRIMARY KEY,
                        timestampMs INTEGER NOT NULL,
                        productId TEXT NOT NULL,
                        productTitle TEXT NOT NULL,
                        mode TEXT NOT NULL,
                        outcomeStatus TEXT NOT NULL,
                        tiktokPostId TEXT NOT NULL,
                        errorReason TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "carouselforge.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
