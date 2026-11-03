package ru.sabadyr.weatherwear.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "weather_cache")
data class WeatherCache(
    @PrimaryKey val cityId: String,
    val payload: String,
    val fetchedAt: Long,
)

@Entity(tableName = "outing_preferences")
data class OutingPreferences(
    @PrimaryKey val id: Int = 1,
    val cityId: String,
    val activity: String,
    val intensity: String,
    val startsInHours: Int,
    val durationMinutes: Int,
    val longStops: Boolean,
)

@Entity(tableName = "recommendation_history")
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val city: String,
    val activity: String,
    val startsAt: Long,
    val durationMinutes: Int,
    val weatherFetchedAt: Long,
    val description: String,
)

@Dao
interface AppDao {
    @Query("SELECT * FROM weather_cache WHERE cityId = :cityId")
    suspend fun cachedWeather(cityId: String): WeatherCache?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun cacheWeather(weather: WeatherCache)

    @Query("SELECT * FROM outing_preferences WHERE id = 1")
    suspend fun preferences(): OutingPreferences?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePreferences(preferences: OutingPreferences)

    @Insert
    suspend fun saveHistory(entry: HistoryEntry)

    @Query("SELECT * FROM recommendation_history ORDER BY createdAt DESC, id DESC LIMIT 20")
    fun history(): Flow<List<HistoryEntry>>
}

@Database(entities = [WeatherCache::class, OutingPreferences::class, HistoryEntry::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}
