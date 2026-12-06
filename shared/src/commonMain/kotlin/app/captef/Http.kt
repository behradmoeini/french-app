package app.captef

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/** An HTTP client on the platform's own engine (named explicitly, so code shrinkers keep it). */
expect fun platformHttpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient

/** Cryptographically secure random bytes (for OAuth PKCE). */
expect fun secureRandomBytes(size: Int): ByteArray
