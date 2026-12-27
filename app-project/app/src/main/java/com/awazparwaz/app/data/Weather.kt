package com.awazparwaz.app.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Awaz Parwaz weather helper.
 *
 * Live weather comes from the free Open-Meteo forecast API, which needs
 * no API key. The response is parsed with plain regular expressions so
 * this file needs no JSON library and no Android imports.
 *
 * [fetchMetarLike] performs blocking network I/O. Call it from a
 * background thread or a coroutine dispatcher, never from the UI thread.
 * If the network is unavailable, [simulated] gives a deterministic
 * offline fallback for the same airport code.
 */
object WeatherClient {

    /**
     * Fetches current weather for [lat] / [lon] and returns one human
     * sentence suitable for speech, for example:
     * "Clear sky, temperature 31 degrees Celsius, wind from the west
     * at 8 knots, humidity 42 percent, pressure 1012 hectopascals."
     *
     * Returns null on any network or parsing failure.
     */
    fun fetchMetarLike(lat: Double, lon: Double): String? {
        if (!lat.isFinite() || !lon.isFinite() ||
            lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0
        ) {
            return null
        }
        var connection: HttpURLConnection? = null
        return try {
            val urlText = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code," +
                    "wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl" +
                    "&wind_speed_unit=kn",
                lat,
                lon
            )
            connection = URL(urlText).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "AwazParwaz/1.0 (Android)")

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return null
            }

            // Bounded read: the real reply is a few hundred bytes; never
            // load an unbounded body into memory.
            val body = BufferedReader(InputStreamReader(connection.inputStream, "UTF-8"))
                .use { reader ->
                    val limit = 65536
                    val builder = StringBuilder()
                    val buffer = CharArray(8192)
                    while (builder.length < limit) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        builder.append(buffer, 0, minOf(count, limit - builder.length))
                    }
                    builder.toString()
                }

            // Sanity ranges: an out-of-range value means a changed or
            // corrupt reply, so drop that field (or fail to simulated).
            val temperature = numberField(body, "temperature_2m")
                ?.takeIf { it in -90.0..60.0 } ?: return null
            val humidity = numberField(body, "relative_humidity_2m")
                ?.takeIf { it in 0.0..100.0 }
            val weatherCode = numberField(body, "weather_code")
                ?.roundToInt()?.takeIf { it in 0..99 }
            val windSpeed = numberField(body, "wind_speed_10m")
                ?.takeIf { it in 0.0..300.0 }
            val windDirection = numberField(body, "wind_direction_10m")?.roundToInt()
            val windGusts = numberField(body, "wind_gusts_10m")
                ?.takeIf { it in 0.0..300.0 }
            val pressure = numberField(body, "pressure_msl")
                ?.takeIf { it in 800.0..1100.0 }

            val parts = mutableListOf<String>()
            parts.add(conditionText(weatherCode))
            parts.add("temperature ${temperature.roundToInt()} degrees Celsius")

            if (windSpeed != null) {
                val knots = windSpeed.roundToInt()
                if (knots <= 1) {
                    parts.add("wind calm")
                } else if (windDirection != null) {
                    val dir = ((windDirection % 360) + 360) % 360
                    parts.add(
                        "wind from ${compassName(dir)} at $knots knots" +
                            " (direction $dir degrees)"
                    )
                } else {
                    parts.add("wind $knots knots")
                }
                if (windGusts != null && windGusts.roundToInt() >= knots + 8) {
                    parts.add("gusting to ${windGusts.roundToInt()} knots")
                }
            }
            if (humidity != null) {
                parts.add("humidity ${humidity.roundToInt()} percent")
            }
            if (pressure != null) {
                parts.add("pressure ${pressure.roundToInt()} hectopascals")
            }

            parts.joinToString(", ") + "."
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Deterministic offline weather for an airport [seedCode].
     * The same code always produces the same sentence, so a flight can
     * be replayed or tested without a network connection. Different
     * codes normally produce different weather.
     */
    fun simulated(seedCode: String): String {
        var state = seedCode.trim().uppercase().hashCode().toLong()
        if (state == 0L) state = 0x5DEECE66DL

        // Small linear congruential generator; stable across runs and devices.
        fun next(bound: Int): Int {
            state = (state * 6364136223846793005L + 1442695040888963407L)
            val value = (state ushr 33).toInt()
            return abs(value % bound)
        }

        val conditions = listOf(
            "Clear sky",
            "Mainly clear",
            "Partly cloudy",
            "Overcast",
            "Light haze",
            "Light rain",
            "Scattered showers"
        )
        val condition = conditions[next(conditions.size)]
        val temperature = 5 + next(31)
        val windDirection = next(36) * 10
        val windKnots = 2 + next(18)
        val humidity = 25 + next(61)
        val pressure = 995 + next(36)
        val visibilityKm = 4 + next(17)

        return "$condition, temperature $temperature degrees Celsius, " +
            "wind from ${compassName(windDirection)} at $windKnots knots " +
            "(direction $windDirection degrees), humidity $humidity percent, " +
            "pressure $pressure hectopascals, visibility about $visibilityKm kilometres. " +
            "Simulated weather."
    }

    /**
     * Reads a numeric field from the Open-Meteo JSON body.
     * Unit entries such as "temperature_2m":"°C" are skipped because
     * the pattern requires a number after the colon.
     */
    private fun numberField(body: String, field: String): Double? {
        val pattern = Regex(
            "\"" + Regex.escape(field) + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)"
        )
        val match = pattern.find(body) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }

    /** WMO weather-code wording used by Open-Meteo. */
    private fun conditionText(code: Int?): String {
        return when (code) {
            0 -> "Clear sky"
            1 -> "Mainly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            56, 57 -> "Freezing drizzle"
            61 -> "Light rain"
            63 -> "Moderate rain"
            65 -> "Heavy rain"
            66, 67 -> "Freezing rain"
            71 -> "Light snow"
            73 -> "Moderate snow"
            75 -> "Heavy snow"
            77 -> "Snow grains"
            80, 81, 82 -> "Rain showers"
            85, 86 -> "Snow showers"
            95 -> "Thunderstorm"
            96, 99 -> "Thunderstorm with hail"
            else -> "Weather reported"
        }
    }

    private fun compassName(degrees: Int): String {
        val names = listOf(
            "the north",
            "the north-east",
            "the east",
            "the south-east",
            "the south",
            "the south-west",
            "the west",
            "the north-west"
        )
        val index = (((degrees % 360) + 360) % 360 + 22) / 45 % 8
        return names[index]
    }
}
