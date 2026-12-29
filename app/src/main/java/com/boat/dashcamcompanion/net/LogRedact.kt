package com.boat.dashcamcompanion.net

/**
 * Masks passwords, login tokens and API keys with "***" before text goes to Logcat.
 * Always redact the full text first and shorten it afterwards, never the other way round.
 */
object LogRedact {
    private const val MASK = "***"
    private const val SECRET = "passphrase|password|passwd|pwd|psk|token|secret|api[_-]?key"

    /** Camera commands whose request or whole answer holds the Wi-Fi password (3029 read, 3004 set). */
    private val secretCommand = Regex("[?&]cmd=(?:3029|3004)(?!\\d)")
    private val commandText = Regex("([?&]str=)[^&\\s]*")

    private val xml = Regex("<([\\w-]*(?:$SECRET)[\\w-]*)>.*?(?:</\\1>|\\z)",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val json = Regex("(\"(?:[\\w-]*(?:$SECRET)[\\w-]*|otp|authorization)\"\\s*:\\s*)(?:\"(?:\\\\.|[^\"\\\\])*\"?|[^\",}\\s]+)",
        RegexOption.IGNORE_CASE)
    /** {"name":"wifi_pwd","value":"..."} as used by the camera's /app/ API. */
    private val jsonPair = Regex("(\"(?:name|param|key)\"\\s*:\\s*\"[^\"]*(?:$SECRET)[^\"]*\"\\s*,\\s*\"value\"\\s*:\\s*)(?:\"(?:\\\\.|[^\"\\\\])*\"?|[^\",}\\s]+)",
        RegexOption.IGNORE_CASE)
    private val query = Regex("([?&](?:[\\w-]*(?:$SECRET)[\\w-]*|key|otp)=)[^&\\s]*", RegexOption.IGNORE_CASE)
    private val bearer = Regex("(Bearer\\s+)[^\\s\"]+", RegexOption.IGNORE_CASE)
    /** Values recognisable on their own: JWT login tokens, Google keys, OpenAI keys. */
    private val bare = Regex("eyJ[\\w-]+(?:\\.[\\w-]*)*|AIza[\\w-]{10,}|AQ\\.[\\w-]{10,}|\\bsk-[\\w*-]{8,}")

    /** Masks secrets in any text: camera XML, JSON, URLs, error messages. */
    fun text(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        return s.replace(xml) { "<${it.groupValues[1]}>$MASK</${it.groupValues[1]}>" }
            .replace(jsonPair) { it.groupValues[1] + "\"$MASK\"" }
            .replace(json) { it.groupValues[1] + "\"$MASK\"" }
            .replace(query) { it.groupValues[1] + MASK }
            .replace(bearer) { it.groupValues[1] + MASK }
            .replace(bare, MASK)
    }

    /** A camera request path; hides the new password in the "set Wi-Fi password" command. */
    fun path(path: String): String =
        text(if (secretCommand.containsMatchIn(path)) path.replace(commandText) { it.groupValues[1] + MASK } else path)

    /** The camera's answer to [path]; answers to the Wi-Fi password commands are hidden completely. */
    fun reply(path: String, body: String?): String = when {
        body.isNullOrEmpty() -> ""
        secretCommand.containsMatchIn(path) -> MASK
        else -> text(body)
    }
}
