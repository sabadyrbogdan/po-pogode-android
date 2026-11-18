package ru.sabadyr.weatherwear

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.sabadyr.weatherwear.data.AppDatabase
import ru.sabadyr.weatherwear.data.HistoryEntry
import ru.sabadyr.weatherwear.data.OutingPreferences
import ru.sabadyr.weatherwear.data.WeatherRepository
import ru.sabadyr.weatherwear.data.CitySearchRepository
import ru.sabadyr.weatherwear.data.RecentCity
import ru.sabadyr.weatherwear.domain.*

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val db = Room.databaseBuilder(application, AppDatabase::class.java, "weather-wear.db")
        .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).build()
    private val dao = db.dao()
    private val repository = WeatherRepository(dao)
    private val citySearch = CitySearchRepository()
    private val advisor = ClothingAdvisor()
    private var loadingJob: Job? = null
    private var searchJob: Job? = null
    private var searchGeneration = 0L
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
    var usingSavedForecast by mutableStateOf(false)
        private set
    var weatherRefreshFailed by mutableStateOf(false)
        private set
    var now by mutableStateOf(Instant.now().epochSecond)
        private set
    val history = dao.history().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentCities = dao.recentCities().map { rows -> rows.map { it.asCity() }.filter { it.isValid() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var searchQuery by mutableStateOf("")
        private set
    var searchResults by mutableStateOf<List<City>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchMessage by mutableStateOf<String?>(null)
        private set

    val selectedWeather get() = forecast?.let { weatherForOuting(it, outing, now) }.orEmpty()
    private val recommendationState = derivedStateOf<Recommendation?> {
        val data = selectedWeather
        if (data.isEmpty()) null else advisor.recommend(data, outing)
    }
    val recommendation get() = recommendationState.value

    init {
        viewModelScope.launch {
            try {
                dao.preferences()?.let { saved ->
                    city = dao.recentCity(saved.cityId)?.asCity()?.takeIf { it.isValid() }
                        ?: cities.firstOrNull { it.id == saved.cityId } ?: cities.first()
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
        if (!ready || !value.isValid()) return
        val changed = value != city
        city = value
        if (changed) {
            forecast = null
            usingSavedForecast = false
        }
        persist(rememberCity = true)
        if (changed) refresh()
    }

    fun searchCities(query: String) {
        searchJob?.cancel()
        val generation = ++searchGeneration
        searchQuery = query
        searchResults = emptyList()
        searchMessage = null
        val requested = query.trim()
        if (requested.length < 3) {
            searching = false
            return
        }
        searching = true
        searchJob = viewModelScope.launch {
            delay(400)
            try {
                val results = citySearch.search(requested)
                if (searchGeneration == generation) {
                    searchResults = results
                    searchMessage = if (results.isEmpty()) "Ничего не найдено. Попробуй другое название или добавь страну через запятую." else null
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (searchGeneration == generation) searchMessage = "Поиск недоступен. Проверь интернет или очисти запрос и выбери готовый город."
            } finally {
                if (searchGeneration == generation) searching = false
            }
        }
    }

    fun closeCitySearch() {
        searchJob?.cancel()
        searchGeneration++
        searchQuery = ""
        searchResults = emptyList()
        searchMessage = null
        searching = false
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

    private fun persist(rememberCity: Boolean = false) {
        val selectedCity = city
        val selectedOuting = outing
        viewModelScope.launch {
            try {
                preferencesMutex.withLock {
                    val preferences = OutingPreferences(
                        cityId = selectedCity.id,
                        activity = selectedOuting.activity.name,
                        intensity = selectedOuting.intensity.name,
                        startsInHours = selectedOuting.startsInHours,
                        durationMinutes = selectedOuting.durationMinutes,
                        longStops = selectedOuting.longStops,
                    )
                    if (rememberCity) dao.saveCitySelection(preferences, RecentCity.from(selectedCity))
                    else dao.savePreferences(preferences)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                noticeChannel.trySend("Не удалось сохранить настройки выхода.")
            }
        }
    }

    fun refresh() {
        loadingJob?.cancel()
        val requestedCity = city
        loadingJob = viewModelScope.launch {
            loading = true
            weatherRefreshFailed = false
            now = Instant.now().epochSecond
            try {
                if (forecast == null) {
                    try {
                        forecast = repository.cached(requestedCity)
                        usingSavedForecast = forecast != null
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        // A damaged or old cache must not prevent loading a new forecast.
                    }
                }
                forecast = repository.refresh(requestedCity)
                usingSavedForecast = false
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                usingSavedForecast = forecast != null
                weatherRefreshFailed = true
            } finally {
                if (isActive && city == requestedCity) loading = false
            }
        }
    }

    fun saveRecommendation() {
        if (saving) return
        val result = recommendation ?: return
        if (!result.canSave) return
        val weather = forecast ?: return
        val selectedOuting = outing
        val savedAt = Instant.now().epochSecond
        val entry = HistoryEntry(
            createdAt = savedAt,
            city = city.displayName,
            activity = selectedOuting.activity.label,
            startsAt = now + selectedOuting.startsInHours * 3600L,
            durationMinutes = selectedOuting.durationMinutes,
            weatherFetchedAt = weather.fetchedAt,
            timezone = weather.timezone,
            startsInHours = selectedOuting.startsInHours,
            intensity = selectedOuting.intensity.name.takeIf { selectedOuting.activity.adjustable },
            longStops = selectedOuting.longStops,
            // Snapshot the explanation and model version; old history never gets recalculated.
            description = (listOf("Подбор: ${result.calculation?.label ?: "Предварительные правила"}",
                "Версия расчёта: ${result.algorithmVersion}") +
                result.garments.map { "${it.category}: ${it.description}" } +
                result.takeAlong.map { "С собой: $it" } + result.reasons +
                result.calculation?.details.orEmpty()).joinToString("\n"),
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
