package com.jarvis.phone

/**
 * Closed native command catalogue for TV ADB.
 *
 * This is deliberately independent of Android and dadb so validation can be tested on
 * the JVM. Never accept a shell command from the WebView through this API.
 */
internal object TvOperationPolicy {
    data class Request(
        val operation: String,
        val value: Int = 0,
        val text: String = "",
        val packageName: String = "",
        val service: String = "",
        val contentId: String = "",
        val contentKind: String = "",
    )

    data class Validated(val command: String)

    private val packageId = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    private val youtubeId = Regex("^[A-Za-z0-9_-]{11}$")
    private val netflixId = Regex("^[0-9]{5,10}$")
    private val safeTextChars = Regex("^[\\p{L}\\p{N} .,!?@#%&()+_:/ '\"-]*$")

    fun validate(request: Request): Validated? {
        val command = when (request.operation) {
            "probe" -> "echo ok"
            "read_network_interfaces" -> "ip -o link"
            "read_focused_window" -> "dumpsys window"
            "list_installed_packages" -> "pm list packages"
            "read_media_sessions" -> "dumpsys media_session"
            "read_volume" -> "media volume --stream 3 --get"
            "read_mute_state" -> "dumpsys audio"
            "read_wakefulness" -> "dumpsys power"
            "set_volume" -> {
                if (request.value !in 0..100) return null
                "media volume --stream 3 --set ${request.value}"
            }
            "send_key" -> {
                if (request.value !in ALLOWED_KEYS) return null
                "input keyevent ${request.value}"
            }
            "read_app_process" -> {
                if (!packageId.matches(request.packageName)) return null
                "pidof ${request.packageName}"
            }
            "launch_app" -> {
                if (!packageId.matches(request.packageName)) return null
                "monkey -p ${request.packageName} -c android.intent.category.LEANBACK_LAUNCHER 1"
            }
            "launch_app_leanback" -> {
                if (!packageId.matches(request.packageName)) return null
                "monkey -p ${request.packageName} -c android.intent.category.LEANBACK_LAUNCHER 1"
            }
            "launch_app_launcher" -> {
                if (!packageId.matches(request.packageName)) return null
                "monkey -p ${request.packageName} -c android.intent.category.LAUNCHER 1"
            }
            "dispatch_play_pause" -> "cmd media_session dispatch play-pause"
            "dispatch_legacy_play_pause" -> "media dispatch play-pause"
            "dispatch_next" -> "cmd media_session dispatch next"
            "dispatch_legacy_next" -> "media dispatch next"
            "dispatch_previous" -> "cmd media_session dispatch previous"
            "dispatch_legacy_previous" -> "media dispatch previous"
            "dispatch_mute" -> "cmd media_session dispatch mute"
            "audio_mute_toggle" -> "cmd audio set-volume-mute 3 toggle"
            "type_text" -> {
                val normalized = request.text.replace(Regex("\\s+"), " ").trim()
                if (request.text.any { it.isISOControl() } || normalized.isEmpty() || normalized.length > 120 ||
                    !safeTextChars.matches(normalized)) return null
                "input text ${quoteShell(normalized.replace(" ", "%s"))}"
            }
            "search_youtube" -> {
                val query = request.text.trim()
                if (request.service != "youtube" || query.isEmpty() || query.length > 200 ||
                    query.any { it.isISOControl() }) return null
                val encoded = java.net.URLEncoder.encode(query, "UTF-8")
                "am start -a android.intent.action.VIEW -d ${quoteShell("https://www.youtube.com/results?search_query=$encoded")} com.google.android.youtube.tv"
            }
            "launch_media_link" -> when (request.service) {
                "youtube" -> {
                    if (!youtubeId.matches(request.contentId) || request.value !in 0..86400 || request.contentKind.isNotEmpty()) return null
                    "am start -a android.intent.action.VIEW -d ${quoteShell("https://www.youtube.com/watch?v=${request.contentId}" + if (request.value >= 5) "&t=${request.value}s" else "")} com.google.android.youtube.tv"
                }
                "netflix" -> {
                    if (!netflixId.matches(request.contentId) || request.value != 0 || request.contentKind !in setOf("watch", "title")) return null
                    "am start -a android.intent.action.VIEW -d ${quoteShell("https://www.netflix.com/${request.contentKind}/${request.contentId}")} -f 0x30000000 -e source 30 -n com.netflix.ninja/.MainActivity"
                }
                else -> return null
            }
            else -> return null
        }
        return Validated(command)
    }

    /** POSIX single-quote escaping. The input has already passed the operation policy. */
    internal fun quoteShell(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private val ALLOWED_KEYS = setOf(
        3, 4, 19, 20, 21, 22, 23, 24, 25, 66, 67, 82, 85, 86, 87, 88, 89, 90, 91, 92, 93, 126, 127, 164, 166, 167, 175, 176, 178, KEY_WAKEUP, KEY_SLEEP,
    )

    private const val KEY_WAKEUP = 224
    private const val KEY_SLEEP = 223
}
