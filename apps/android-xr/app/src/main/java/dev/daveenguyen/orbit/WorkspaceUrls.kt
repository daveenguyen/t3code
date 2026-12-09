package dev.daveenguyen.orbit

import java.net.URI
import java.util.Locale

internal object WorkspaceUrls {
    fun parse(value: String): URI? = runCatching {
        URI(value.trim()).takeIf {
            it.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") &&
                !it.host.isNullOrBlank() && it.rawUserInfo == null &&
                (it.port == -1 || it.port in 1..65535)
        }
    }.getOrNull()

    fun origin(value: String): String? = parse(value)?.let {
        val scheme = it.scheme.lowercase(Locale.ROOT)
        val port = if (it.port == -1 || (scheme == "https" && it.port == 443) ||
            (scheme == "http" && it.port == 80)) "" else ":${it.port}"
        "$scheme://${it.host.lowercase(Locale.ROOT)}$port"
    }
}
