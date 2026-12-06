package app.captef

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin

actual fun platformHttpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(Darwin, config)

actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size) { platform.posix.arc4random().toByte() }
