package dev.hivens.http

import io.ktor.client.HttpClient

/** The [HttpClient] a request goes out on, asked for on every call. The launcher has one, a test hands its own. */
class HttpClientProvider(private val selector: () -> HttpClient) {
    val current: HttpClient get() = selector()
}
