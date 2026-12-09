package com.example.pogoda

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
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

class WeatherActivity : ComponentActivity() {

    companion object {
        const val EXTRA_CITY = "extra_city"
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
                    WeatherBasicScreen(city = city)
                }
            }
        }
    }
}

@Composable
fun WeatherBasicScreen(city: String) {
    var weather by remember { mutableStateOf<WeatherData?>(null) }

    LaunchedEffect(city) {
        if (city.isNotBlank()) {
            weather = fetchWeatherBasic(city)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val data = weather
        if (data != null) {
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

            WeatherDetailCard("Odczuwalna", String.format(Locale.getDefault(), "%.0f°C", data.feelsLike))
            WeatherDetailCard("Wilgotność", "${data.humidity}%")
            WeatherDetailCard("Ciśnienie", "${data.pressure} hPa")
            WeatherDetailCard("Wiatr", String.format(Locale.getDefault(), "%.1f m/s", data.windSpeed))
        } else {
            Text(text = city, style = MaterialTheme.typography.headlineLarge)
            Text(text = "Pobieranie danych...", style = MaterialTheme.typography.bodyLarge)
        }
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

private suspend fun fetchWeatherBasic(city: String): WeatherData? = withContext(Dispatchers.IO) {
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
        Log.d("WEATHER_HTTP", "HTTP code: $code")
        if (code == HttpURLConnection.HTTP_OK) {
            val rawJson = connection.inputStream.bufferedReader().use { it.readText() }
            Log.d("WEATHER_HTTP", "Raw JSON: $rawJson")
            parseWeatherJson(rawJson)
        } else {
            null
        }
    } catch (e: Exception) {
        Log.e("WEATHER_HTTP", "Błąd połączenia", e)
        null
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