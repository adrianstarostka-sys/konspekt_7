package com.example.pogoda

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@Serializable
data class WeatherResponse(
    val weather: List<WeatherConditionDto>,
    val main: MainWeatherDto,
    val wind: WindDto,
    val name: String
)

@Serializable
data class WeatherConditionDto(
    val description: String,
    val icon: String
)

@Serializable
data class MainWeatherDto(
    val temp: Double,
    @SerialName("feels_like") val feelsLike: Double,
    val pressure: Int,
    val humidity: Int
)

@Serializable
data class WindDto(
    val speed: Double
)

interface OpenWeatherApi {
    @GET("weather")
    suspend fun getCurrentWeather(
        @Query("q") cityQuery: String,
        @Query("appid") apiKey: String,
        @Query("units") units: String = "metric",
        @Query("lang") lang: String = "pl"
    ): WeatherResponse
}

object WeatherApiClient {
    private const val BASE_URL = "https://api.openweathermap.org/data/2.5/"

    val json = Json {
        ignoreUnknownKeys = true
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val service: OpenWeatherApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(
                json.asConverterFactory("application/json; charset=UTF8".toMediaType())
            )
            .build()
            .create(OpenWeatherApi::class.java)
    }
}

fun WeatherResponse.toWeatherData(): WeatherData {
    val condition = weather.firstOrNull()
    return WeatherData(
        cityName = name,
        description = condition?.description.orEmpty(),
        iconCode = condition?.icon.orEmpty(),
        temp = main.temp,
        feelsLike = main.feelsLike,
        humidity = main.humidity,
        pressure = main.pressure,
        windSpeed = wind.speed
    )
}

