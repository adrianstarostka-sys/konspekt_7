package com.example.pogoda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeatherResponseParsingTest {

    private fun readTestResource(fileName: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream(fileName)
        assertNotNull("Nie znaleziono pliku zasobów testowych: $fileName", stream)
        return stream!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun parsesSavedWeatherResponseIntoExpectedFields() {
        val rawJson = readTestResource("weather_warszawa.json")

        val response = WeatherApiClient.json.decodeFromString<WeatherResponse>(rawJson)
        val data = response.toWeatherData()

        assertEquals("Warszawa", response.name)
        assertEquals(1, response.weather.size)
        assertEquals("rozproszone chmury", response.weather.first().description)
        assertEquals("03d", response.weather.first().icon)
        assertEquals(14.62, response.main.temp, 0.0001)
        assertEquals(13.85, response.main.feelsLike, 0.0001)
        assertEquals(1016, response.main.pressure)
        assertEquals(67, response.main.humidity)
        assertEquals(4.12, response.wind.speed, 0.0001)

        assertEquals("Warszawa", data.cityName)
        assertEquals("rozproszone chmury", data.description)
        assertEquals("03d", data.iconCode)
        assertEquals("https://openweathermap.org/img/wn/03d@2x.png", data.iconUrl)
        assertEquals(14.62, data.temp, 0.0001)
        assertEquals(13.85, data.feelsLike, 0.0001)
        assertEquals(67, data.humidity)
        assertEquals(1016, data.pressure)
        assertEquals(4.12, data.windSpeed, 0.0001)
    }

    @Test
    fun ignoresAdditionalUnknownFieldsWithoutProductionCodeChanges() {
        val rawJson = readTestResource("weather_warszawa.json")
        val jsonWithUnknownFields = rawJson
            .replaceFirst(
                "{",
                """{"unknown_extra_field": "unexpected_value", "unknown_nested_object": {"uv_index": 5.2, "alerts": ["wind"]},"""
            )
            .replaceFirst(
                """"temp": 14.62,""",
                """"temp": 14.62, "unknown_main_metric": 999,"""
            )

        val response = WeatherApiClient.json.decodeFromString<WeatherResponse>(jsonWithUnknownFields)
        val data = response.toWeatherData()

        assertEquals("Warszawa", data.cityName)
        assertEquals("rozproszone chmury", data.description)
        assertEquals("03d", data.iconCode)
        assertEquals(14.62, data.temp, 0.0001)
        assertEquals(13.85, data.feelsLike, 0.0001)
        assertEquals(67, data.humidity)
        assertEquals(1016, data.pressure)
        assertEquals(4.12, data.windSpeed, 0.0001)
    }
}
