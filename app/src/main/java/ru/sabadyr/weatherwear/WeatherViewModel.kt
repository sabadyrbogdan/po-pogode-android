package ru.sabadyr.weatherwear

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.sabadyr.weatherwear.data.AppDatabase
import ru.sabadyr.weatherwear.data.HistoryEntry
import ru.sabadyr.weatherwear.data.OutingPreferences
import ru.sabadyr.weatherwear.data.WeatherRepository
import ru.sabadyr.weatherwear.domain.*

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val db = Room.databaseBuilder(application, AppDatabase::class.java, "weather-wear.db").build()
    private val dao = db.dao()
    private val repository = WeatherRepository(dao)
    private val advisor = ClothingAdvisor()
    private var loadingJob: Job? = null
    private val preferencesMutex = Mutex()
    private val noticeChannel = Channel<String>(Channel.BUFFERED)
    val notices = noticeChannel.receiveAsFlow()

    var city by mutableStateOf(cities.first())
        private set
    var outing by mutableStateOf(Outing())
        private set
    var forecast by mutableStateOf<Forecast?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var ready by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var now by mutableStateOf(Instant.now().epochSecond)
        private set
    val history = dao.history().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedWeather get() = forecast?.let { weatherForOuting(it, outing, now) }.orEmpty()
    val recommendation get(): Recommendation? {
        val data = selectedWeather
        if (data.isEmpty()) return null
        return advisor.recommend(data, outing)
    }

    init {
        viewModelScope.launch {
            try {
                dao.preferences()?.let { saved ->
                    city = cities.firstOrNull { it.id == saved.cityId } ?: cities.first()
                    outing = Outing(
                        activity = Activity.entries.firstOrNull { it.name == saved.activity } ?: Activity.WALK,
                        intensity = Intensity.entries.firstOrNull { it.name == saved.intensity } ?: Intensity.MODERATE,
                        startsInHours = saved.startsInHours.takeIf { it in listOf(0, 1, 3) } ?: 0,
                        durationMinutes = saved.durationMinutes.takeIf { it in listOf(15, 30, 60, 120, 240) } ?: 60,
                        longStops = saved.longStops,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                noticeChannel.trySend("Не удалось прочитать настройки. Использованы стандартные параметры.")
            }
            ready = true
            refresh()
        }
        viewModelScope.launch {
            while (isActive) {
                delay(60_000)
                now = Instant.now().epochSecond
            }
        }
    }

    fun selectCity(value: City) {
        if (!ready || value == city) return
        city = value
        forecast = null
        persist()
        refresh()
    }

    fun updateOuting(value: Outing) {
        if (!ready) return
        outing = value
        persist()
    }

    fun resetOuting() {
        if (!ready) return
        outing = Outing()
        persist()
    }

    private fun persist() {
        val selectedCity = city
        val selectedOuting = outing
        viewModelScope.launch {
            try {
                preferencesMutex.withLock { dao.savePreferences(OutingPreferences(
                    cityId = selectedCity.id,
                    activity = selectedOuting.activity.name,
                    intensity = selectedOuting.intensity.name,
                    startsInHours = selectedOuting.startsInHours,
                    durationMinutes = selectedOuting.durationMinutes,
                    longStops = selectedOuting.longStops,
                )) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message = "Не удалось сохранить настройки выхода."
            }
        }
    }

    fun refresh() {
        loadingJob?.cancel()
        val requestedCity = city
        loadingJob = viewModelScope.launch {
            loading = true
            message = null
            now = Instant.now().epochSecond
            try {
                if (forecast == null) {
                    try {
                        forecast = repository.cached(requestedCity)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        // A damaged or old cache must not prevent loading a new forecast.
                    }
                }
                forecast = repository.refresh(requestedCity)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message = if (forecast != null) "Обновить не получилось. Показан сохранённый прогноз."
                    else "Не удалось загрузить погоду. Проверь подключение и нажми «Обновить»."
            } finally {
                if (city == requestedCity) loading = false
            }
        }
    }

    fun saveRecommendation() {
        if (saving) return
        val result = recommendation ?: return
        val weather = forecast ?: return
        val savedAt = Instant.now().epochSecond
        val entry = HistoryEntry(
            createdAt = savedAt,
            city = city.name,
            activity = outing.activity.label,
            startsAt = now + outing.startsInHours * 3600L,
            durationMinutes = outing.durationMinutes,
            weatherFetchedAt = weather.fetchedAt,
            description = (result.garments.map { "${it.category}: ${it.description}" } +
                result.takeAlong.map { "С собой: $it" } + result.reasons).joinToString("\n"),
        )
        saving = true
        viewModelScope.launch {
            try {
                dao.saveHistory(entry)
                noticeChannel.send("Комплект сохранён в историю.")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                noticeChannel.trySend("Не удалось сохранить комплект.")
            } finally {
                saving = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        db.close()
    }
}
