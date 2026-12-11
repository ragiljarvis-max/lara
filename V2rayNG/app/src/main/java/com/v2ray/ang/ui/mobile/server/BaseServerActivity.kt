package net.ragiljarvis.lara.ui.mobile.server

import android.os.Bundle
import android.view.WindowManager.LayoutParams
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.ragiljarvis.lara.AppConfig.REALITY
import net.ragiljarvis.lara.AppConfig.TLS
import net.ragiljarvis.lara.R
import net.ragiljarvis.lara.dto.entities.ProfileItem
import net.ragiljarvis.lara.enums.EConfigType
import net.ragiljarvis.lara.enums.NetworkType
import net.ragiljarvis.lara.handler.MmkvManager
import net.ragiljarvis.lara.ui.mobile.base.BaseComponentActivity
import net.ragiljarvis.lara.ui.mobile.compose.AppTopBar
import net.ragiljarvis.lara.ui.mobile.compose.DeleteConfirmDialog
import net.ragiljarvis.lara.ui.mobile.compose.FormDropdownField
import net.ragiljarvis.lara.ui.mobile.compose.FormTextField
import net.ragiljarvis.lara.ui.mobile.compose.LocalEditorFocus
import net.ragiljarvis.lara.ui.mobile.compose.NavigationBarsSpacer
import net.ragiljarvis.lara.ui.mobile.compose.SettingsSwitchItem
import net.ragiljarvis.lara.ui.mobile.compose.rememberEditorFocus
import net.ragiljarvis.lara.ui.mobile.compose.verticalScrollbar
import net.ragiljarvis.lara.ui.mobile.server.ProfileEditorResult.finishDeleted
import net.ragiljarvis.lara.ui.mobile.server.ProfileEditorResult.finishSaved
import net.ragiljarvis.lara.util.Utils
import net.ragiljarvis.lara.vm.ServerViewModel
import kotlinx.coroutines.CoroutineScope
import java.util.Calendar
import java.util.Locale

abstract class BaseServerActivity : BaseComponentActivity() {

    protected abstract val serverConfigType: EConfigType
    protected val viewModel: ServerViewModel by viewModels()

    protected val editGuid by lazy { intent.getStringExtra("guid").orEmpty() }
    protected val isRunning by lazy {
        intent.getBooleanExtra("isRunning", false)
                && editGuid.isNotEmpty()
                && editGuid == MmkvManager.getSelectServer()
    }
    protected val subscriptionId by lazy { intent.getStringExtra("subscriptionId") }

    protected lateinit var initialConfig: ProfileItem

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            // The previous window's IME state is not valid until the new editor has focus.
            val adjustment = window.attributes.softInputMode and LayoutParams.SOFT_INPUT_MASK_ADJUST
            window.setSoftInputMode(adjustment or LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        initialConfig = viewModel.loadConfig(editGuid, serverConfigType)
    }

    @Composable
    protected fun rememberFieldOptions(): FieldOptions =
        FieldOptions(
            networkOptions = stringArrayResource(R.array.networks).toList(),
            tcpHeaderOptions = stringArrayResource(R.array.header_type_tcp).toList(),
            kcpHeaderOptions = stringArrayResource(R.array.header_type_kcp_and_quic).toList(),
            grpcModeOptions = stringArrayResource(R.array.mode_type_grpc).toList(),
            xhttpModeOptions = stringArrayResource(R.array.xhttp_mode).toList(),
            xdriveServiceOptions = stringArrayResource(R.array.xdrive_service).toList(),
            streamSecurityOptions = stringArrayResource(R.array.streamsecurityxs).toList(),
            uTlsOptions = stringArrayResource(R.array.streamsecurity_utls).toList(),
            alpnOptions = stringArrayResource(R.array.streamsecurity_alpn).toList(),
            browserDialerOptions = stringArrayResource(R.array.browser_dialer_mode_value).toList()
        )

    data class FieldOptions(
        val networkOptions: List<String>,
        val tcpHeaderOptions: List<String>,
        val kcpHeaderOptions: List<String>,
        val grpcModeOptions: List<String>,
        val xhttpModeOptions: List<String>,
        val xdriveServiceOptions: List<String>,
        val streamSecurityOptions: List<String>,
        val uTlsOptions: List<String>,
        val alpnOptions: List<String>,
        val browserDialerOptions: List<String>
    )

    @Composable
    protected fun CommonBasicFields(
        state: ServerUiState
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FormTextField(
                label = stringResource(R.string.server_lab_remarks),
                value = state.remarks,
                onValueChange = { state.remarks = it },
                isError = state.isRemarksError
            )
            FormTextField(
                label = stringResource(R.string.server_lab_address),
                value = state.address,
                onValueChange = { state.address = it },
                isError = state.isAddressError
            )
            FormTextField(
                label = stringResource(R.string.server_lab_port),
                value = state.port,
                onValueChange = { state.port = it },
                keyboardType = KeyboardType.Number,
                isError = state.isPortError
            )
            ExpiryField(state)
        }
    }

    /**
     * Expiry is an informational label on the profile: it never triggers deletion and no background
     * job reads it. Picking a date stores the end of that day in epoch millis.
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    protected fun ExpiryField(state: ServerUiState) {
        var showPicker by rememberSaveable { mutableStateOf(false) }
        val expiryMillis = state.expiry.toLongOrNull()?.takeIf { it > 0L }
        val displayed = if (expiryMillis == null) {
            stringResource(R.string.expiry_none)
        } else {
            Utils.formatTimestamp(expiryMillis, "yyyy-MM-dd")
        }

        OutlinedTextField(
            value = displayed,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.server_lab_expiry)) },
            trailingIcon = {
                IconButton(onClick = { showPicker = true }) {
                    Icon(
                        painterResource(R.drawable.ic_edit_24dp),
                        contentDescription = stringResource(R.string.server_lab_expiry)
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                cursorColor = MaterialTheme.colorScheme.secondary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showPicker = true }
        )

        if (expiryMillis != null) {
            TextButton(onClick = { state.expiry = "" }) {
                Text(stringResource(R.string.action_clear_expiry))
            }
        }

        if (showPicker) {
            val pickerState = remember(expiryMillis) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = expiryMillis ?: System.currentTimeMillis()
                }
                DatePickerState(
                    locale = Locale.getDefault(),
                    initialSelectedDateMillis = cal.timeInMillis,
                    initialDisplayedMonthMillis = cal.timeInMillis
                )
            }
            DatePickerDialog(
                onDismissRequest = { showPicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        pickerState.selectedDateMillis?.let { selected ->
                            val cal = Calendar.getInstance().apply { timeInMillis = selected }
                            cal.set(Calendar.HOUR_OF_DAY, 23)
                            cal.set(Calendar.MINUTE, 59)
                            cal.set(Calendar.SECOND, 59)
                            cal.set(Calendar.MILLISECOND, 0)
                            state.expiry = cal.timeInMillis.toString()
                        }
                        showPicker = false
                    }) {
                        Text(stringResource(R.string.action_ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPicker = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            ) {
                DatePicker(state = pickerState)
            }
        }
    }

    @Composable
    protected fun CommonNetworkFields(
        state: ServerUiState,
        options: FieldOptions
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FormDropdownField(
                stringResource(R.string.server_lab_network),
                state.network,
                options.networkOptions,
                { state.network = it }
            )

            val headerOptions = when (state.network) {
                NetworkType.TCP.type -> options.tcpHeaderOptions
                NetworkType.KCP.type -> options.kcpHeaderOptions
                NetworkType.GRPC.type -> options.grpcModeOptions
                NetworkType.XHTTP.type -> options.xhttpModeOptions
                NetworkType.XDRIVE.type -> options.xdriveServiceOptions
                else -> listOf("---")
            }
            if (headerOptions.size > 1) {
                FormDropdownField(
                    stringResource(
                        when (state.network) {
                            NetworkType.GRPC.type -> R.string.server_lab_mode_type
                            NetworkType.XHTTP.type -> R.string.server_lab_xhttp_mode
                            NetworkType.XDRIVE.type -> R.string.server_lab_xdrive_service
                            else -> R.string.server_lab_head_type
                        }
                    ),
                    when (state.network) {
                        NetworkType.GRPC.type -> state.mode
                        NetworkType.XHTTP.type -> state.xhttpMode
                        NetworkType.XDRIVE.type -> state.xdriveService.ifBlank { headerOptions.first() }
                        else -> state.headerType
                    },
                    headerOptions,
                    {
                        when (state.network) {
                            NetworkType.GRPC.type -> state.mode = it
                            NetworkType.XHTTP.type -> state.xhttpMode = it
                            NetworkType.XDRIVE.type -> state.xdriveService = it
                            else -> state.headerType = it
                        }
                    }
                )
            }

            // xdrive reaches a storage service, not an HTTP host, so it has no host field.
            if (state.network != NetworkType.XDRIVE.type) {
                FormTextField(
                    stringResource(
                        when (state.network) {
                            NetworkType.TCP.type,
                            NetworkType.HTTP_UPGRADE.type,
                            NetworkType.XHTTP.type,
                            NetworkType.H2.type -> R.string.server_lab_request_host_http

                            NetworkType.WS.type -> R.string.server_lab_request_host_ws
                            NetworkType.GRPC.type -> R.string.server_lab_request_host_grpc
                            else -> R.string.server_lab_request_host6
                        }
                    ),
                    if (state.network == NetworkType.GRPC.type) state.authority else state.host,
                    { if (state.network == NetworkType.GRPC.type) state.authority = it else state.host = it }
                )
            }

            if (state.network != NetworkType.KCP.type) {
                FormTextField(
                    stringResource(
                        when (state.network) {
                            NetworkType.WS.type -> R.string.server_lab_path_ws
                            NetworkType.HTTP_UPGRADE.type -> R.string.server_lab_path_httpupgrade
                            NetworkType.XHTTP.type -> R.string.server_lab_path_xhttp
                            NetworkType.H2.type -> R.string.server_lab_path_h2
                            NetworkType.GRPC.type -> R.string.server_lab_path_grpc
                            NetworkType.XDRIVE.type -> R.string.server_lab_xdrive_remote_folder
                            else -> R.string.server_lab_path
                        }
                    ),
                    if (state.network == NetworkType.GRPC.type) state.serviceName else state.path,
                    { if (state.network == NetworkType.GRPC.type) state.serviceName = it else state.path = it }
                )
            }

            if (state.network == NetworkType.XHTTP.type) {
                FormTextField(
                    stringResource(R.string.server_lab_xhttp_extra),
                    state.xhttpExtra,
                    { state.xhttpExtra = it }
                )
            }
            if (state.network == NetworkType.XDRIVE.type) {
                FormTextField(
                    stringResource(R.string.server_lab_xdrive_secrets),
                    state.xdriveSecrets,
                    { state.xdriveSecrets = it }
                )
                FormTextField(
                    stringResource(R.string.server_lab_xdrive_extra),
                    state.xdriveExtra,
                    { state.xdriveExtra = it }
                )
            }
            if (state.network == NetworkType.KCP.type) {
                FormTextField(
                    stringResource(R.string.server_lab_path_kcp),
                    state.seed,
                    { state.seed = it }
                )
                FormTextField(
                    stringResource(R.string.server_lab_kcp_mtu),
                    state.kcpMtu,
                    { state.kcpMtu = it },
                    keyboardType = KeyboardType.Number
                )
                FormTextField(
                    stringResource(R.string.server_lab_kcp_tti),
                    state.kcpTti,
                    { state.kcpTti = it },
                    keyboardType = KeyboardType.Number
                )
            }
            FormTextField(
                stringResource(R.string.server_lab_final_mask),
                state.finalMask,
                { state.finalMask = it }
            )
            if (state.network == NetworkType.WS.type || state.network == NetworkType.XHTTP.type) {
                FormDropdownField(
                    stringResource(R.string.server_lab_browser_dialer),
                    state.browserDialerMode,
                    options.browserDialerOptions,
                    { state.browserDialerMode = it }
                )
            }
        }
    }

    @Composable
    protected fun CommonStreamSecurityFields(
        state: ServerUiState,
        options: FieldOptions,
        scope: CoroutineScope,
        buildProfileItem: () -> ProfileItem,
        showSecuritySelector: Boolean = true,
        showFingerprint: Boolean = true,
        showAllowInsecure: Boolean = true,
        showEchConfigList: Boolean = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showSecuritySelector) {
                FormDropdownField(
                    stringResource(R.string.server_lab_stream_security),
                    state.streamSecurity,
                    options.streamSecurityOptions,
                    { state.streamSecurity = it }
                )
            }

            if (state.streamSecurity.isBlank()) {
                return@Column
            }

            FormTextField(
                stringResource(R.string.server_lab_sni),
                state.sni,
                { state.sni = it }
            )
            if (showFingerprint) {
                FormDropdownField(
                    stringResource(R.string.server_lab_stream_fingerprint),
                    state.fingerPrint,
                    options.uTlsOptions,
                    { state.fingerPrint = it }
                )
            }

            if (state.streamSecurity == TLS) {
                if (showAllowInsecure) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.server_lab_allow_insecure),
                        checked = state.allowInsecure,
                        onCheckedChange = { state.allowInsecure = it }
                    )
                }
                FormDropdownField(
                    stringResource(R.string.server_lab_stream_alpn),
                    state.alpn,
                    options.alpnOptions,
                    { state.alpn = it }
                )
                if (showEchConfigList) {
                    FormTextField(
                        stringResource(R.string.server_lab_ech_config_list),
                        state.echConfigList,
                        { state.echConfigList = it }
                    )
                }
                FormTextField(
                    stringResource(R.string.server_lab_verify_peer_cert_by_name),
                    state.verifyPeerCertByName,
                    { state.verifyPeerCertByName = it }
                )
                FormTextField(
                    stringResource(R.string.server_lab_pinned_ca256),
                    state.pinnedCA256,
                    { state.pinnedCA256 = it }
                )
                Button(
                    onClick = { viewModel.fetchCertificateFingerprint(buildProfileItem(), state) },
                    enabled = !state.isFetchingCert,
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .then(LocalEditorFocus.current?.target() ?: Modifier)
                ) {
                    Text(stringResource(R.string.pinned_ca256_action_fetch))
                }
            } else if (state.streamSecurity == REALITY) {
                FormTextField(
                    stringResource(R.string.server_lab_public_key),
                    state.publicKeyReality,
                    { state.publicKeyReality = it }
                )
                FormTextField(
                    stringResource(R.string.server_lab_short_id),
                    state.shortId,
                    { state.shortId = it }
                )
                FormTextField(
                    stringResource(R.string.server_lab_spider_x),
                    state.spiderX,
                    { state.spiderX = it }
                )
                FormTextField(
                    stringResource(R.string.server_lab_mldsa65_verify),
                    state.mldsa65Verify,
                    { state.mldsa65Verify = it }
                )
            }
        }
    }

    protected fun validateBasicConfig(state: ServerUiState): Boolean {
        return viewModel.validateBasicConfig(state)
    }

    protected open fun validateProtocolConfig(config: ProfileItem): Boolean = true

    protected open fun validateCommonConfig(state: ServerUiState, config: ProfileItem): Boolean {
        return viewModel.validateCommonConfig(state, config)
    }

    protected fun saveServer(state: ServerUiState): Boolean {
        return viewModel.saveServer(
            editGuid = editGuid,
            isRunning = isRunning,
            subscriptionId = subscriptionId,
            state = state,
            initialConfig = initialConfig,
            validateProtocolConfig = ::validateProtocolConfig,
            onSaved = { savedGuid, running ->
                finishSaved(savedGuid, running)
            }
        )
    }

    @Composable
    protected fun ServerEditorScaffold(
        title: String,
        onSaveClick: () -> Unit,
        content: @Composable ColumnScope.() -> Unit
    ) {
        var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
        val scrollState = rememberScrollState()
        val focus = rememberEditorFocus()
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            topBar = {
                AppTopBar(
                    title = title,
                    onBackClick = { finish() },
                    navigationIcon = {
                        IconButton(onClick = ::finish, modifier = focus.target()) {
                            Icon(painterResource(R.drawable.ic_arrow_back_24dp), stringResource(R.string.acc_back))
                        }
                    },
                    actions = {
                        if (editGuid.isNotEmpty() && !isRunning) {
                            IconButton(onClick = { showDeleteDialog = true }, modifier = focus.target()) {
                                Icon(
                                    painterResource(R.drawable.ic_delete_24dp),
                                    stringResource(R.string.acc_delete)
                                )
                            }
                        }
                        IconButton(onClick = onSaveClick, modifier = focus.target()) {
                            Icon(
                                painterResource(R.drawable.ic_fab_check),
                                stringResource(R.string.acc_save)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(scrollState)
                    .verticalScrollbar(scrollState)
                    .padding(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompositionLocalProvider(LocalEditorFocus provides focus) { content() }
                NavigationBarsSpacer()
            }
        }
        if (showDeleteDialog) {
            DeleteConfirmDialog(
                message = stringResource(R.string.confirm_delete_profile),
                itemName = initialConfig.remarks,
                onConfirm = {
                    showDeleteDialog = false
                    deleteServer(editGuid)
                },
                onDismiss = { showDeleteDialog = false }
            )
        }
    }

    private fun deleteServer(guid: String) {
        viewModel.deleteServer(guid) { deletedGuid ->
            finishDeleted(deletedGuid)
        }
    }
}
