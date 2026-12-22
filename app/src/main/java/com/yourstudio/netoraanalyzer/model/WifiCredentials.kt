package com.yourstudio.netoraanalyzer.model

/** Network details as carried by a WiFi QR code. */
data class WifiCredentials(
    val ssid: String,
    val password: String,
    val security: Security,
    val isHidden: Boolean = false
) {
    enum class Security(val code: String, val label: String) {
        WPA("WPA", "WPA/WPA2/WPA3"), WPA3("SAE", "WPA3"), WEP("WEP", "WEP"), NONE("nopass", "None")
    }

    enum class Problem { SSID_MISSING, SSID_TOO_LONG, PASSWORD_MISSING, PASSWORD_LENGTH }

    /** Why a phone would reject these details, or null if they are usable. */
    fun problem(): Problem? = when {
        ssid.isEmpty() -> Problem.SSID_MISSING
        ssid.toByteArray().size > 32 -> Problem.SSID_TOO_LONG
        security == Security.NONE -> null
        password.isEmpty() -> Problem.PASSWORD_MISSING
        security == Security.WPA && password.length !in 8..63 &&
            !password.matches(Regex("[0-9a-fA-F]{64}")) -> Problem.PASSWORD_LENGTH
        else -> null
    }

    /** Format defined by ZXing and read by the Android and iOS cameras. */
    fun encode(): String = buildString {
        append("WIFI:T:").append(security.code)
        append(";S:").append(escape(ssid))
        if (security != Security.NONE) append(";P:").append(escape(password))
        if (isHidden) append(";H:true")
        append(";;")
    }

    companion object {
        private const val SPECIAL = "\\;,:\""

        /** Null when [text] is not a WiFi code or describes a network type that needs more than a password. */
        fun parse(text: String): WifiCredentials? {
            if (!text.startsWith("WIFI:", ignoreCase = true)) return null
            val fields = split(text.substring(5))
            val security = when (fields["T"]?.uppercase()) {
                null, "", "NOPASS" -> Security.NONE
                "WPA", "WPA2", "WPA/WPA2" -> Security.WPA
                "SAE", "WPA3" -> Security.WPA3
                "WEP" -> Security.WEP
                else -> return null
            }
            val ssid = fields["S"]?.takeIf { it.isNotEmpty() } ?: return null
            return WifiCredentials(
                ssid = ssid,
                password = if (security == Security.NONE) "" else fields["P"].orEmpty(),
                security = security,
                isHidden = fields["H"].equals("true", ignoreCase = true)
            )
        }

        private fun escape(value: String) =
            value.map { if (it in SPECIAL) "\\$it" else it.toString() }.joinToString("")

        /** Splits "T:WPA;S:name;;" while honoring backslash escapes. */
        private fun split(body: String): Map<String, String> {
            val fields = mutableMapOf<String, String>()
            var key: String? = null
            val current = StringBuilder()
            var i = 0
            while (i < body.length) {
                val c = body[i]
                when {
                    c == '\\' && i + 1 < body.length -> current.append(body[++i])
                    c == ':' && key == null -> {
                        key = current.toString().uppercase()
                        current.clear()
                    }
                    c == ';' -> {
                        key?.let { fields.putIfAbsent(it, current.toString()) }
                        key = null
                        current.clear()
                    }
                    else -> current.append(c)
                }
                i++
            }
            key?.let { fields.putIfAbsent(it, current.toString()) }
            return fields
        }
    }
}
