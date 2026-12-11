package net.ragiljarvis.lara.fmt

import net.ragiljarvis.lara.dto.entities.ProfileItem
import net.ragiljarvis.lara.enums.EConfigType
import net.ragiljarvis.lara.extension.idnHost
import net.ragiljarvis.lara.extension.isNotNullEmpty
import net.ragiljarvis.lara.util.Utils
import java.net.URI

/**
 * Parse/serialize a DNSTT DNS-tunnel profile.
 *
 * URI form:
 *   dnstt://<dns-resolver>:<port>?ns=<tunnel-domain>&pbk=<public-key>&user=<u>&pass=<p>#<remarks>
 *
 * Field mapping onto ProfileItem (reuses existing columns; no schema change):
 *   server    = DNS resolver the client sends tunnel queries to ("dns")
 *   serverPort= resolver port (default 53)
 *   authority = tunnel domain / namespace ("ns")
 *   publicKey = server Noise public key ("pbk")
 *   username  = optional SOCKS5 auth on the seller's server-side proxy
 *   password  = optional SOCKS5 auth on the seller's server-side proxy
 */
object DnsttFmt : FmtBase() {

    fun parse(str: String): ProfileItem? {
        val config = ProfileItem.create(EConfigType.DNSTT)
        val uri = URI(Utils.fixIllegalUrl(str))
        if (uri.idnHost.isEmpty()) return null

        config.remarks = Utils.decodeURIComponent(uri.fragment.orEmpty()).let { it.ifEmpty { "none" } }
        config.server = uri.idnHost
        config.serverPort = (if (uri.port > 0) uri.port else 53).toString()

        val query = getQueryParam(uri)
        config.authority = query["ns"].orEmpty()
        config.publicKey = query["pbk"].orEmpty()
        config.username = query["user"].orEmpty()
        config.password = query["pass"].orEmpty()

        if (config.authority.isNullOrEmpty() || config.publicKey.isNullOrEmpty()) return null
        return config
    }

    fun toUri(config: ProfileItem): String {
        val dicQuery = HashMap<String, String>()
        dicQuery["ns"] = config.authority.orEmpty()
        dicQuery["pbk"] = config.publicKey.orEmpty()
        if (config.username.isNotNullEmpty()) {
            dicQuery["user"] = config.username.orEmpty()
            dicQuery["pass"] = config.password.orEmpty()
        }
        val query = "?" + dicQuery.toList().joinToString("&") {
            it.first + "=" + Utils.encodeURIComponent(it.second)
        }
        val host = Utils.getIpv6Address(config.server.orEmpty())
        val port = config.serverPort ?: "53"
        // Body only (no scheme): shareConfig prepends EConfigType.DNSTT.protocolScheme.
        return "${host}:${port}${query}#${Utils.encodeURIComponent(config.remarks)}"
    }
}
