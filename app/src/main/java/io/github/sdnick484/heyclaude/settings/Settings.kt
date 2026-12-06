package io.github.sdnick484.heyclaude.settings

/** Where the relay is and the Access service token the phone shows it. Entered on the phone only. */
data class Settings(
    val relayUrl: String,
    val clientId: String,
    val clientSecret: String,
) {
    companion object
}
