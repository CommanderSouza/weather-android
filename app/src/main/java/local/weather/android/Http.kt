package local.weather.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import local.weather.core.BadAnswerException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A site refused to answer, or could not. */
class RefusedException(val code: Int) : IOException("HTTP $code")

/** Gets what is at an address. */
fun interface Web {
    suspend fun get(url: String): String
}

/** Asks the sites. They learn the phone's address, the place in the question and that this app asks; there are no cookies. */
class Http(version: String) : Web {
    private val agent = "weather-android/$version (+https://github.com/CommanderSouza/weather-android)"

    override suspend fun get(url: String): String = runInterruptible(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", agent)
            connection.setRequestProperty("Accept", "application/json, application/xml;q=0.9")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != 203) throw RefusedException(code)
            connection.inputStream.use { stream ->
                val bytes = ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    bytes.write(buffer, 0, count)
                    if (bytes.size() > LIMIT) throw BadAnswerException("Too long")
                }
                bytes.toString("UTF-8")
            }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        /** A forecast has some 100 kB. */
        const val LIMIT = 8_000_000
    }
}
