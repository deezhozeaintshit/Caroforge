package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.AspectRatioMode
import com.example.data.model.CarouselTheme
import com.example.data.model.CopyTone
import com.example.data.model.ProductItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BatchRepository(
    context: Context,
    private val dao: ProductDao,
    val imageStorage: ImageStorageManager
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("carouselforge_prefs", Context.MODE_PRIVATE)

    val productsFlow: Flow<List<ProductItem>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAllProducts(): List<ProductItem> =
        dao.getAll().map { it.toDomain() }

    suspend fun getProduct(id: String): ProductItem? =
        dao.getById(id)?.toDomain()

    suspend fun saveProduct(item: ProductItem) {
        dao.upsert(ProductEntity.fromDomain(item.copy(updatedAt = System.currentTimeMillis())))
    }

    suspend fun saveAll(items: List<ProductItem>) {
        dao.upsertAll(items.map { ProductEntity.fromDomain(it) })
    }

    suspend fun deleteProduct(item: ProductItem) {
        dao.deleteById(item.id)
        imageStorage.deleteFileQuietly(item.screenshotPath)
        imageStorage.deleteFileQuietly(item.cropPath)
        item.slides.forEach { imageStorage.deleteFileQuietly(it.customImagePath) }
    }

    suspend fun clearAll() {
        dao.deleteAll()
        imageStorage.clearAllImages()
    }

    fun getSelectedTheme(): CarouselTheme =
        CarouselTheme.fromName(prefs.getString(KEY_THEME, CarouselTheme.BOLD_COMMERCE.name))

    fun setSelectedTheme(theme: CarouselTheme) {
        prefs.edit().putString(KEY_THEME, theme.name).apply()
    }

    fun getAspectRatio(): AspectRatioMode =
        AspectRatioMode.fromName(prefs.getString(KEY_RATIO, AspectRatioMode.PORTRAIT_4_5.name))

    fun setAspectRatio(ratio: AspectRatioMode) {
        prefs.edit().putString(KEY_RATIO, ratio.name).apply()
    }

    fun getDefaultTone(): CopyTone =
        CopyTone.fromName(prefs.getString(KEY_TONE, CopyTone.HYPE.name))

    fun setDefaultTone(tone: CopyTone) {
        prefs.edit().putString(KEY_TONE, tone.name).apply()
    }

    companion object {
        private const val KEY_THEME = "selected_theme"
        private const val KEY_RATIO = "aspect_ratio"
        private const val KEY_TONE = "default_tone"
    }
}
