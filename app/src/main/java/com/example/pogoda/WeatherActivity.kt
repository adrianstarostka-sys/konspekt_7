package com.example.pogoda

import android.app.Activity
import android.content.Intent
import android.os.Bundle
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
        const val EXTRA_ERROR = "extra_error"
        const val PREFS_NAME = "weather_prefs"
        const val KEY_LAST_CITY = "last_valid_city"
        const val TAG = "WEATHER_HTTP"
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
    onFailed: (Int) -> Unit,
    weatherViewModel: WeatherViewModel = viewModel()
) {
    val uiState by weatherViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(city) {
        weatherViewModel.initCity(city)
    }

    LaunchedEffect(uiState.fatalErrorResId) {
        val errorResId = uiState.fatalErrorResId
        if (errorResId != null && uiState.weather == null) {
            onFailed(errorResId)
        }
    }

    when {
        uiState.isLoading && uiState.weather == null -> {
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

        uiState.weather != null -> {
            val data = uiState.weather!!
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
                WeatherDetailCard(stringResource(R.string.label_humidity), "${data.humidity}%")
                WeatherDetailCard(stringResource(R.string.label_pressure), "${data.pressure} hPa")
                WeatherDetailCard(
                    stringResource(R.string.label_wind),
                    String.format(Locale.getDefault(), "%.1f m/s", data.windSpeed)
                )
            }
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
