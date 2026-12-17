package org.splayer.atom

import java.net.URI

internal fun serverAddress(input: String): String? {
    val value = input.trim()
    val url = if ("://" in value) value else "http://$value"
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme.lowercase() !in listOf("http", "https") ||
        uri.host.isNullOrEmpty() || uri.userInfo != null ||
        uri.rawAuthority.endsWith(':') || uri.port != -1 && uri.port !in 1..65535
    ) return null
    return uri.scheme.lowercase() + url.substring(uri.scheme.length)
}
