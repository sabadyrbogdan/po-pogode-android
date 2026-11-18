package ru.sabadyr.weatherwear.data

import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import ru.sabadyr.weatherwear.domain.City
import ru.sabadyr.weatherwear.domain.cities

@Entity(tableName = "recent_cities")
data class RecentCity(
    @PrimaryKey val cityId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val region: String,
    val country: String,
    val lastSelectedAt: Long,
) {
    fun asCity() = City(cityId, name, latitude, longitude, timezone, region, country)
    companion object {
        fun from(city: City) = RecentCity(city.id, city.name, city.latitude, city.longitude,
            city.timezone, city.region, city.country, System.currentTimeMillis())
    }
}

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
    @ColumnInfo(defaultValue = "'Europe/Moscow'") val timezone: String = "Europe/Moscow",
    val startsInHours: Int? = null,
    val intensity: String? = null,
    val longStops: Boolean? = null,
)

@Dao
interface AppDao {
    @Query("SELECT * FROM recent_cities ORDER BY lastSelectedAt DESC, cityId ASC LIMIT 10")
    fun recentCities(): Flow<List<RecentCity>>

    @Query("SELECT * FROM recent_cities WHERE cityId = :id")
    suspend fun recentCity(id: String): RecentCity?

    @Query("SELECT COALESCE(MAX(lastSelectedAt), 0) FROM recent_cities")
    suspend fun latestCitySelection(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun rememberCity(city: RecentCity)

    @Query("DELETE FROM recent_cities WHERE cityId NOT IN (SELECT cityId FROM recent_cities ORDER BY lastSelectedAt DESC, cityId ASC LIMIT 10)")
    suspend fun trimRecentCities()

    @Transaction
    suspend fun saveCitySelection(preferences: OutingPreferences, city: RecentCity) {
        // Monotonic ordering also survives correcting an emulator's clock backwards.
        rememberCity(city.copy(lastSelectedAt = maxOf(city.lastSelectedAt, latestCitySelection() + 1)))
        savePreferences(preferences)
        trimRecentCities()
    }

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

@Database(entities = [WeatherCache::class, OutingPreferences::class, HistoryEntry::class, RecentCity::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS recent_cities (
                    cityId TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL,
                    latitude REAL NOT NULL, longitude REAL NOT NULL, timezone TEXT NOT NULL,
                    region TEXT NOT NULL, country TEXT NOT NULL, lastSelectedAt INTEGER NOT NULL)""")
                db.execSQL("ALTER TABLE recommendation_history ADD COLUMN timezone TEXT NOT NULL DEFAULT 'Europe/Moscow'")
                // Legacy history used only the four built-in cities, all in Europe/Moscow.
                // Restore known previous choices without guessing coordinates for other names.
                for (city in cities) {
                    db.execSQL("""INSERT OR IGNORE INTO recent_cities
                        SELECT ?, ?, ?, ?, ?, '', '', MAX(createdAt) * 1000
                        FROM recommendation_history WHERE city = ? HAVING COUNT(*) > 0""",
                        arrayOf<Any>(city.id, city.name, city.latitude, city.longitude, city.timezone, city.name))
                    db.execSQL("""INSERT OR REPLACE INTO recent_cities
                        SELECT ?, ?, ?, ?, ?, '', '', CAST(strftime('%s','now') AS INTEGER) * 1000
                        FROM outing_preferences WHERE id = 1 AND cityId = ?""",
                        arrayOf<Any>(city.id, city.name, city.latitude, city.longitude, city.timezone, city.id))
                }
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Старые записи не содержат этих параметров. Оставляем их неизвестными.
                db.execSQL("ALTER TABLE recommendation_history ADD COLUMN startsInHours INTEGER")
                db.execSQL("ALTER TABLE recommendation_history ADD COLUMN intensity TEXT")
                db.execSQL("ALTER TABLE recommendation_history ADD COLUMN longStops INTEGER")
            }
        }
    }
}
