package net.ragiljarvis.lara.ui.mobile.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import net.ragiljarvis.lara.AppConfig
import net.ragiljarvis.lara.R
import net.ragiljarvis.lara.enums.EConfigType
import net.ragiljarvis.lara.ui.mobile.compose.FormTextField

/**
 * Editor for a DNSTT DNS-tunnel profile.
 *
 * Field mapping (see DnsttFmt / toOutboundDnstt):
 *   address   = DNS resolver the tunnel queries are sent to
 *   port      = resolver port (defaults to 53)
 *   authority = tunnel domain / namespace ("ns")
 *   publicKey = server Noise public key ("pbk")
 *   username  = optional server-side SOCKS5 auth
 *   password  = optional server-side SOCKS5 auth
 */
class ServerDnsttActivity : BaseServerActivity() {

    override val serverConfigType: EConfigType = EConfigType.DNSTT

    @Composable
    override fun ScreenContent() {
        val scope = rememberCoroutineScope()
        val uiState = rememberSaveable(saver = ServerUiState.Saver) {
            ServerUiState.from(
                initialConfig = initialConfig
            )
        }.apply {
            configType = serverConfigType
            // A new DNSTT profile should default its resolver port to 53, not 443.
            if (port == AppConfig.DEFAULT_PORT.toString()) {
                port = "53"
            }
        }

        ServerEditorScaffold(
            title = serverConfigType.toString(),
            onSaveClick = { saveServer(uiState) }
        ) {
            CommonBasicFields(uiState)
            DnsttProtocolFields(uiState)
        }
    }

    @Composable
    private fun DnsttProtocolFields(state: ServerUiState) {
        FormTextField(
            stringResource(R.string.server_lab_dnstt_ns),
            state.authority,
            { state.authority = it }
        )
        FormTextField(
            stringResource(R.string.server_lab_dnstt_pbk),
            state.publicKey,
            { state.publicKey = it }
        )
        FormTextField(
            stringResource(R.string.server_lab_security4),
            state.username,
            { state.username = it }
        )
        FormTextField(
            stringResource(R.string.server_lab_id4),
            state.password,
            { state.password = it }
        )
    }
}
