package app.museduo.android

import java.net.URI

/**
 * Navigation policy: Muse itself and official sign-in providers stay inside
 * the account's isolated WebView; ordinary web links go to the system
 * browser; dangerous schemes are blocked.
 */
object UrlPolicy {

    enum class Decision { IN_APP, EXTERNAL_BROWSER, EXTERNAL_APP, BLOCK }

    private val inAppHosts = listOf("muse.ai", "agent.meta.ai")

    // Official OAuth / sign-in providers Muse redirects through. These must
    // load in the same isolated profile or the login state would not land
    // back in the right account.
    private val authHosts = listOf(
        "accounts.google.com",
        "appleid.apple.com",
        "login.microsoftonline.com",
        "login.live.com",
        "facebook.com",
        "instagram.com",
        "meta.com",
        "auth.meta.com",
    )

    private fun hostMatches(host: String, domains: List<String>): Boolean =
        domains.any { host == it || host.endsWith(".$it") }

    fun decide(url: String?): Decision {
        if (url.isNullOrBlank()) return Decision.BLOCK
        val uri = runCatching { URI(url) }.getOrNull() ?: return Decision.BLOCK
        return when (uri.scheme?.lowercase()) {
            "https" -> {
                val host = uri.host?.lowercase() ?: return Decision.BLOCK
                if (hostMatches(host, inAppHosts) || hostMatches(host, authHosts)) {
                    Decision.IN_APP
                } else {
                    Decision.EXTERNAL_BROWSER
                }
            }
            // Plain http never loads in-app; hand it to the browser.
            "http" -> Decision.EXTERNAL_BROWSER
            "tel", "mailto", "sms", "geo" -> Decision.EXTERNAL_APP
            // file:, javascript:, data:, intent:, blob: (top-level), etc.
            else -> Decision.BLOCK
        }
    }

    fun isInApp(url: String?): Boolean = decide(url) == Decision.IN_APP
}
