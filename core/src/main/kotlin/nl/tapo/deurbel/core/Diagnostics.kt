package nl.tapo.deurbel.core

import org.json.JSONObject

/**
 * "Verbinding testen": checks every step to a device and returns a readable report
 * without passwords, so a problem can be shared and fixed.
 */
object Diagnostics {
    fun run(host: String, password: String, https: CameraHttps): String {
        val r = StringBuilder()
        r.append("Apparaat: $host\n")
        // 1. which login does the device offer?
        val disc = try { TpapTransport.discover(host, https) } catch (e: Exception) { r.append("Discover: fout ${e.message}\n"); null }
        val tpap = TpapTransport.tpapFromDiscover(disc)
        r.append("Login-methode: " + when {
            tpap != null -> "TPAP (nieuwe firmware) ${tpap.toString().take(160)}"
            TpapTransport.legacyOffered(disc) -> "encrypt_type 3"
            disc != null -> "onbekend, discover-antwoord code ${disc.optInt("error_code")}"
            else -> "geen antwoord op poort 443"
        } + "\n")
        // 2. control API
        val client = TapoClient(host, password, https)
        val preferSha = try {
            val info = client.deviceInfo()
            r.append("Inloggen: OK – ${info.optString("device_model")} firmware ${info.optString("sw_version")} hardware ${info.optString("hw_version")}\n")
            client.preferSha256
        } catch (e: TapoException) {
            r.append("Inloggen: MISLUKT code ${e.code} ${e.message}\n"); null
        } catch (e: Exception) {
            r.append("Inloggen: MISLUKT ${e.javaClass.simpleName} ${e.message}\n"); null
        }
        // 3. media port (live view, talk, recordings)
        val m = MediaSession(host, password, preferSha ?: true)
        try {
            m.start()
            r.append("Mediapoort 8800: OK\n")
        } catch (e: Exception) {
            r.append("Mediapoort 8800: MISLUKT ${e.message}\n")
        } finally {
            m.close()
        }
        m.challenge?.let { r.append("Uitdaging: $it\n") }
        if (m.log.isNotEmpty()) r.append(m.log)
        return r.toString()
    }

    @Suppress("unused")
    private fun safe(o: JSONObject?) = o?.toString()?.take(200) ?: "-"
}
