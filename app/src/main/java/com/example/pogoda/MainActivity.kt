package com.example.pogoda

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CityInputScreen()
                }
            }
        }
    }
}

@Composable
fun CityInputScreen() {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(WeatherActivity.PREFS_NAME, Context.MODE_PRIVATE)
    }
    val networkMonitor = remember(context) { NetworkMonitor(context) }
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle(
        initialValue = remember(networkMonitor) { networkMonitor.isCurrentlyOnline() }
    )

    // Odczyt ostatniego poprawnego miasta przy starcie ekranu
    var city by rememberSaveable {
        mutableStateOf(prefs.getString(WeatherActivity.KEY_LAST_CITY, "") ?: "")
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isLaunching by remember { mutableStateOf(false) }

    val weatherLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isLaunching = false
        if (result.resultCode == Activity.RESULT_CANCELED) {
            val returnedError = result.data?.getStringExtra(WeatherActivity.EXTRA_ERROR)
            if (!returnedError.isNullOrBlank()) {
                errorMessage = returnedError
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.title_weather),
            style = MaterialTheme.typography.headlineMedium
        )

        if (!isOnline) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = stringResource(R.string.offline_banner_main),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        OutlinedTextField(
            value = city,
            onValueChange = {
                city = it
                if (errorMessage != null) {
                    errorMessage = null
                }
            },
            label = { Text(stringResource(R.string.label_city)) },
            isError = errorMessage != null,
            supportingText = {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                if (city.isNotBlank() && isOnline && !isLaunching) {
                    isLaunching = true
                    errorMessage = null
                    val intent = Intent(context, WeatherActivity::class.java).apply {
                        putExtra(WeatherActivity.EXTRA_CITY, city.trim())
                    }
                    weatherLauncher.launch(intent)
                }
            },
            enabled = city.isNotBlank() && isOnline && !isLaunching,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.btn_check_weather))
        }
    }
}