package com.example.pogoda

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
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

    private val weatherViewModel: WeatherViewModel by viewModels()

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
                        weatherViewModel = weatherViewModel,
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

    override fun onStart() {
        super.onStart()
        weatherViewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        // Obrót ekranu nie zatrzymuje odliczania; przejście w tło zatrzymuje
        if (!isChangingConfigurations) {
            weatherViewModel.onAppBackgrounded()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    city: String,
    weatherViewModel: WeatherViewModel,
    onFailed: (Int) -> Unit
) {
    val uiState by weatherViewModel.uiState.collectAsStateWithLifecycle()
    val pullToRefreshState = rememberPullToRefreshState()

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
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { weatherViewModel.refresh() },
                state = pullToRefreshState,
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    uiState.refreshErrorResId?.let { errorResId ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = stringResource(errorResId),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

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

                    uiState.lastUpdatedMillis?.let { millis ->
                        val formattedTime = SimpleDateFormat("HH:mm", Locale.getDefault())
                            .format(Date(millis))
                        Text(
                            text = stringResource(R.string.updated_at, formattedTime),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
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
