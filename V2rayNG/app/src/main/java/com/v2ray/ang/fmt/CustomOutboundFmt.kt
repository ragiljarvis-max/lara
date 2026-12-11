package net.ragiljarvis.lara.fmt

import net.ragiljarvis.lara.AppConfig
import net.ragiljarvis.lara.dto.V2rayConfig
import net.ragiljarvis.lara.dto.entities.ProfileItem
import net.ragiljarvis.lara.enums.EConfigType
import net.ragiljarvis.lara.util.JsonUtil

object CustomOutboundFmt : FmtBase() {
    fun parse(str: String): Pair<ProfileItem, String> {
        val config = ProfileItem.create(EConfigType.CUSTOM_OUTBOUND)

        val outbound = JsonUtil.fromJson(str, V2rayConfig.OutboundBean::class.java)

        config.remarks = outbound?.tag ?: System.currentTimeMillis().toString()
        config.server = outbound?.getServerAddress()
        config.serverPort = outbound?.getServerPort()?.toString()

        outbound?.tag = AppConfig.TAG_PROXY
        val rawOutbound = outbound?.let { JsonUtil.toJsonPretty(it) } ?: ""
        return Pair(config, rawOutbound)
    }
}
