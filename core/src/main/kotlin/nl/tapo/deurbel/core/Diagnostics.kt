package nl.tapo.deurbel.core

/**
 * "Verbinding testen": checks every step to a device and returns a readable report
 * without passwords, so a problem can be shared and fixed. Makes at most one login
 * attempt per step and none while the device blocks us.
 */
object Diagnostics {
    const val THIRD_PARTY_TIP =
        "Tip: na een firmware-update staat in de Tapo-app soms 'Compatibiliteit met derden' (Third-Party Compatibility) uit. " +
            "Zet die aan via Ik → Tapo Lab, of zet hem uit en weer aan, en herstart daarna de deurbel."

    fun run(host: String, password: String, https: CameraHttps, methodHint: String? = null, onMethod: (String) -> Unit = {}): String {
        val r = StringBuilder()
        r.append("Apparaat: $host\n")
        Guard.clear(host)
        Guard.blockedUntil(host)?.let {
            r.append("Geblokkeerd door het apparaat tot ${Guard.hhmm(it)}. De app probeert tot dan niets, zodat de blokkade niet langer wordt.\n")
            r.append("Test daarna opnieuw.\n")
            return r.toString()
        }
        // 1. which login does the device offer?
        val disc = try { TpapTransport.discover(host, https) } catch (e: Exception) { r.append("Discover: fout ${e.message}\n"); null }
        val tpap = TpapTransport.tpapFromDiscover(disc)
        r.append("Aankondiging: " + when {
            tpap != null -> "TPAP (nieuwe firmware)"
            TpapTransport.legacyOffered(disc) -> "encrypt_type 3"
            disc != null -> "geen, discover-antwoord code ${disc.optInt("error_code")}"
            else -> "geen antwoord op poort 443"
        } + "\n")
        // 2. control API
        val client = TapoClient(host, password, https, methodHint, onMethod)
        var authProblem = false
        val preferSha = try {
            val info = client.deviceInfo()
            r.append("Inloggen (${client.method}): OK – ${info.optString("device_model")} firmware ${info.optString("sw_version")} hardware ${info.optString("hw_version")}\n")
            client.preferSha256
        } catch (e: TapoException) {
            authProblem = e.code in setOf(-40401, -40411, -40404, -40408)
            r.append("Inloggen (${client.method ?: "?"}): MISLUKT code ${e.code} ${e.message}\n"); null
        } catch (e: Exception) {
            r.append("Inloggen (${client.method ?: "?"}): MISLUKT ${e.javaClass.simpleName} ${e.message}\n"); null
        }
        // 3. media port (live view, talk, recordings) – skipped after a refused login to avoid a lockout
        if (authProblem) {
            r.append("Mediapoort 8800: overgeslagen (eerst inloggen oplossen)\n")
        } else {
            val m = MediaSession(host, password, preferSha ?: true)
            try {
                m.start()
                r.append("Mediapoort 8800: OK\n")
            } catch (e: Exception) {
                authProblem = authProblem || e.message?.contains("401") == true
                r.append("Mediapoort 8800: MISLUKT ${e.message}\n")
            } finally {
                m.close()
            }
            m.challenge?.let { r.append("Uitdaging: $it\n") }
            if (m.log.isNotEmpty()) r.append(m.log)
        }
        if (authProblem) r.append(THIRD_PARTY_TIP + "\n")
        return r.toString()
    }
}
