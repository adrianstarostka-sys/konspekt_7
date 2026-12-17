package com.example.pogoda

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WeatherScreenState(
    val weather: WeatherData? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOnline: Boolean = true,
    val fatalErrorResId: Int? = null,
    val refreshErrorResId: Int? = null,
    val lastUpdatedMillis: Long? = null
)

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val AUTO_REFRESH_INTERVAL_MS = 5 * 60 * 1000L
    }

    private val networkMonitor = NetworkMonitor(application)

    private val _uiState = MutableStateFlow(
        WeatherScreenState(isOnline = networkMonitor.isCurrentlyOnline())
    )
    val uiState: StateFlow<WeatherScreenState> = _uiState.asStateFlow()

    private var loadedCity: String? = null
    private var autoRefreshJob: Job? = null
    private var networkObserverJob: Job? = null
    private var fetchJob: Job? = null

    fun initCity(city: String) {
        if (city.isBlank() || loadedCity == city) return
        loadedCity = city
        if (_uiState.value.isOnline) {
            fetchWeather(city = city, isManualRefresh = false)
        } else {
            Log.d(
                WeatherActivity.TAG,
                "Brak połączenia z internetem dla '$city' — zapytanie wstrzymane do odzyskania sieci"
            )
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun refresh() {
        val city = loadedCity ?: return
        val state = _uiState.value
        if (!state.isOnline) {
            Log.d(WeatherActivity.TAG, "Zablokowano ręczne odświeżenie — brak połączenia z internetem")
            return
        }
        if (state.isRefreshing || state.isLoading) return
        fetchWeather(city = city, isManualRefresh = true)
    }

    fun onAppForegrounded() {
        if (networkObserverJob?.isActive != true) {
            networkObserverJob = viewModelScope.launch {
                networkMonitor.isOnline.collect { nowOnline ->
                    val previousState = _uiState.value
                    val wasOnline = previousState.isOnline
                    _uiState.update { state ->
                        state.copy(
                            isOnline = nowOnline,
                            refreshErrorResId = if (nowOnline) state.refreshErrorResId else null
                        )
                    }

                    if (!nowOnline) {
                        stopAutoRefresh()
                    } else {
                        startAutoRefresh()
                        val city = loadedCity
                        val waitingForInitialData =
                            previousState.weather == null &&
                                previousState.fatalErrorResId == null &&
                                !previousState.isLoading
                        if (city != null && (!wasOnline || waitingForInitialData)) {
                            Log.d(
                                NetworkMonitor.TAG,
                                "Odzyskano połączenie z internetem — automatyczne odświeżenie dla: $city"
                            )
                            fetchWeather(
                                city = city,
                                isManualRefresh = previousState.weather != null
                            )
                        }
                    }
                }
            }
        }
        if (_uiState.value.isOnline) {
            startAutoRefresh()
        }
    }

    fun onAppBackgrounded() {
        stopAutoRefresh()
        networkObserverJob?.cancel()
        networkObserverJob = null
    }

    private fun startAutoRefresh() {
        if (autoRefreshJob?.isActive == true) return
        autoRefreshJob = viewModelScope.launch {
            while (true) {
                delay(AUTO_REFRESH_INTERVAL_MS)
                val city = loadedCity
                val state = _uiState.value
                if (city != null && state.weather != null && state.isOnline && !state.isLoading && !state.isRefreshing) {
                    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                    Log.d(WeatherActivity.TAG, "Auto-odświeżanie (5 min) o $timeStr dla: $city")
                    fetchWeather(city = city, isManualRefresh = false)
                } else if (!state.isOnline) {
                    Log.d(WeatherActivity.TAG, "Pominięto auto-odświeżanie (5 min) — brak połączenia z internetem")
                }
            }
        }
    }

    private fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    private fun fetchWeather(city: String, isManualRefresh: Boolean) {
        if (!_uiState.value.isOnline) {
            Log.d(WeatherActivity.TAG, "Zablokowano zapytanie dla '$city' — brak połączenia z internetem")
            _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
            return
        }
        if (fetchJob?.isActive == true) return

        fetchJob = viewModelScope.launch {
            val hasExistingData = _uiState.value.weather != null
            _uiState.update {
                it.copy(
                    isLoading = !hasExistingData,
                    isRefreshing = isManualRefresh,
                    fatalErrorResId = null,
                    refreshErrorResId = null
                )
            }

            val lang = Locale.getDefault().language.ifBlank { "pl" }
            try {
                val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                Log.d(WeatherActivity.TAG, "GET weather ($timeStr) dla: $city")
                val response = WeatherApiClient.service.getCurrentWeather(
                    cityQuery = "${city.trim()},pl",
                    apiKey = BuildConfig.OPENWEATHER_API_KEY,
                    lang = lang
                )
                val data = response.toWeatherData()

                getApplication<Application>()
                    .getSharedPreferences(WeatherActivity.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(WeatherActivity.KEY_LAST_CITY, data.cityName)
                    .apply()

                _uiState.update {
                    it.copy(
                        weather = data,
                        fatalErrorResId = null,
                        refreshErrorResId = null,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                }
            } catch (e: HttpException) {
                Log.e(WeatherActivity.TAG, "Błąd HTTP: ${e.code()}", e)
                val errorRes = when (e.code()) {
                    404 -> R.string.error_city_not_found
                    401 -> {
                        Log.e(WeatherActivity.TAG, "Odrzucony klucz API (401).")
                        R.string.error_invalid_api_key
                    }
                    else -> R.string.error_unexpected_response
                }
                handleError(errorRes)
            } catch (e: IOException) {
                Log.e(WeatherActivity.TAG, "Błąd sieci", e)
                handleError(R.string.error_no_network)
            } catch (e: SerializationException) {
                Log.e(WeatherActivity.TAG, "Błąd deserializacji JSON", e)
                handleError(R.string.error_unexpected_response)
            } finally {
                // Zdejmowanie wskaźnika niezależnie od powodzenia lub błędu
                _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false)
                }
            }
        }
    }

    private fun handleError(errorResId: Int) {
        _uiState.update { state ->
            if (state.weather == null) {
                state.copy(fatalErrorResId = errorResId)
            } else {
                // Nieudane odświeżenie nie kasuje dotychczasowych danych
                state.copy(refreshErrorResId = errorResId)
            }
        }
    }
}
