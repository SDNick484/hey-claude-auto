package io.github.sdnick484.heyclaude.settings

import java.net.URI
import java.net.URISyntaxException

/** Where the relay is and the Access service token the phone shows it. Entered on the phone only. */
data class Settings(
    val relayUrl: String,
    val clientId: String,
    val clientSecret: String,
) {
    companion object
}

enum class SettingsProblem { URL_NOT_HTTPS, URL_HAS_QUERY_OR_FRAGMENT, URL_INVALID, CLIENT_ID_FORMAT, SECRET_EMPTY, SECRET_FORMAT }

/**
 * Trims what was typed and checks it. The [Settings] is non-null only when there are no problems.
 * Access service token Client IDs end in ".access".
 */
fun Settings.Companion.from(
    relayUrl: String,
    clientId: String,
    clientSecret: String,
): Pair<Settings?, List<SettingsProblem>> {
    val url = relayUrl.trim()
    val id = clientId.trim()
    val secret = clientSecret.trim()
    val problems = buildList {
        if (!url.startsWith("https://", ignoreCase = true)) add(SettingsProblem.URL_NOT_HTTPS)
        if ('?' in url || '#' in url) add(SettingsProblem.URL_HAS_QUERY_OR_FRAGMENT)
        if (!hasHost(url)) add(SettingsProblem.URL_INVALID)
        if (!id.endsWith(".access") || id.length == ".access".length || !id.isToken()) {
            add(SettingsProblem.CLIENT_ID_FORMAT)
        }
        if (secret.isEmpty()) add(SettingsProblem.SECRET_EMPTY) else if (!secret.isToken()) add(SettingsProblem.SECRET_FORMAT)
    }
    return (if (problems.isEmpty()) Settings(url, id, secret) else null) to problems
}

/** Whether [url] parses as an address with a host. A bad port, say, leaves no host. */
private fun hasHost(url: String): Boolean =
    try {
        !URI(url).host.isNullOrEmpty()
    } catch (_: URISyntaxException) {
        false
    }

/** Access tokens are printable ASCII with no spaces; anything else cannot go in a header. */
private fun String.isToken(): Boolean = all { it in '!'..'~' }
