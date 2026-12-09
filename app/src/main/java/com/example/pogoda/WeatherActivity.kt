package com.example.pogoda

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class WeatherData(
    val cityName: String,
    val description: String,
    val temp: Double,
    val feelsLike: Double,
    val humidity: Int,
    val pressure: Int,
    val windSpeed: Double
)

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Ready(val weather: WeatherData) : WeatherUiState
    data class Failed(val errorMessageResId: Int) : WeatherUiState
}

class WeatherActivity : ComponentActivity() {

    companion object {
        const val EXTRA_CITY = "extra_city"
        const val EXTRA_ERROR = "extra_error"
        const val PREFS_NAME = "weather_prefs"
        const val KEY_LAST_CITY = "last_valid_city"
        private const val TAG = "WEATHER_HTTP"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val city = intent.getStringExtra(EXTRA_CITY).orEmpty()

        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    WeatherScreen(
                        city = city,
                        onSuccess = { validCityName ->
                            // Zapis dopiero po sukcesie HTTP 200; apply() zapisuje asynchronicznie w tle
                            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(KEY_LAST_CITY, validCityName)
                                .apply()
                        },
                        onFailed = { errorResId ->
                            val resultIntent = Intent().apply {
                                putExtra(EXTRA_ERROR, getString(errorResId))
                            }
                            setResult(Activity.RESULT_CANCELED, resultIntent)
                            finish()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherScreen(
    city: String,
    onSuccess: (String) -> Unit,
    onFailed: (Int) -> Unit
) {
    var uiState by remember { mutableStateOf<WeatherUiState>(WeatherUiState.Loading) }

    LaunchedEffect(city) {
        uiState = WeatherUiState.Loading
        when (val result = fetchWeather(city)) {
            is WeatherUiState.Ready -> {
                onSuccess(result.weather.cityName)
                uiState = result
            }
            is WeatherUiState.Failed -> {
                onFailed(result.errorMessageResId)
            }
            is WeatherUiState.Loading -> Unit
        }
    }

    when (val state = uiState) {
        is WeatherUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.loading_weather),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }

        is WeatherUiState.Ready -> {
            val data = state.weather
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = data.cityName, style = MaterialTheme.typography.headlineLarge)
                Text(
                    text = data.description.replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.getDefault(), "%.0f°C", data.temp),
                    style = MaterialTheme.typography.displayLarge
                )

                WeatherDetailCard(
                    stringResource(R.string.label_feels_like),
                    String.format(Locale.getDefault(), "%.0f°C", data.feelsLike)
                )
                WeatherDetailCard(
                    stringResource(R.string.label_humidity),
                    "${data.humidity}%"
                )
                WeatherDetailCard(
                    stringResource(R.string.label_pressure),
                    "${data.pressure} hPa"
                )
                WeatherDetailCard(
                    stringResource(R.string.label_wind),
                    String.format(Locale.getDefault(), "%.1f m/s", data.windSpeed)
                )
            }
        }

        is WeatherUiState.Failed -> Unit
    }
}

@Composable
fun WeatherDetailCard(label: String, value: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(text = value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

private suspend fun fetchWeather(city: String): WeatherUiState = withContext(Dispatchers.IO) {
    val encodedCity = URLEncoder.encode(city.trim(), "UTF-8")
    val lang = Locale.getDefault().language.ifBlank { "pl" }
    val apiKey = BuildConfig.OPENWEATHER_API_KEY
    val urlString =
        "https://api.openweathermap.org/data/2.5/weather?q=$encodedCity&appid=$apiKey&units=metric&lang=$lang"

    val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10_000
        readTimeout = 10_000
    }

    try {
        val code = connection.responseCode
        Log.d("WEATHER_HTTP", "HTTP status: $code")

        when (code) {
            HttpURLConnection.HTTP_OK -> {
                val rawJson = connection.inputStream.bufferedReader().use { it.readText() }
                Log.d("WEATHER_HTTP", "Raw JSON: $rawJson")
                WeatherUiState.Ready(parseWeatherJson(rawJson))
            }

            HttpURLConnection.HTTP_NOT_FOUND -> {
                WeatherUiState.Failed(R.string.error_city_not_found)
            }

            HttpURLConnection.HTTP_UNAUTHORIZED -> {
                Log.e("WEATHER_HTTP", "Odrzucony klucz API (HTTP 401). Sprawdź OPENWEATHER_API_KEY w local.properties.")
                WeatherUiState.Failed(R.string.error_invalid_api_key)
            }

            else -> {
                Log.e("WEATHER_HTTP", "Nieoczekiwany kod HTTP: $code")
                WeatherUiState.Failed(R.string.error_unexpected_response)
            }
        }
    } catch (e: IOException) {
        Log.e("WEATHER_HTTP", "Błąd sieci lub przekroczony limit czasu", e)
        WeatherUiState.Failed(R.string.error_no_network)
    } catch (e: JSONException) {
        Log.e("WEATHER_HTTP", "Błąd rozbioru odpowiedzi JSON", e)
        WeatherUiState.Failed(R.string.error_unexpected_response)
    } finally {
        connection.disconnect()
    }
}

fun parseWeatherJson(rawJson: String): WeatherData {
    val root = JSONObject(rawJson)
    val weatherArray = root.getJSONArray("weather")
    val description = weatherArray.getJSONObject(0).getString("description")
    val main = root.getJSONObject("main")
    val wind = root.getJSONObject("wind")

    return WeatherData(
        cityName = root.getString("name"),
        description = description,
        temp = main.getDouble("temp"),
        feelsLike = main.getDouble("feels_like"),
        humidity = main.getInt("humidity"),
        pressure = main.getInt("pressure"),
        windSpeed = wind.getDouble("speed")
    )
}