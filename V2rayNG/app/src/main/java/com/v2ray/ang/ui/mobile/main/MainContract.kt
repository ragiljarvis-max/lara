package net.ragiljarvis.lara.ui.mobile.main

import android.graphics.Bitmap
import net.ragiljarvis.lara.dto.ConnectionTestResult
import net.ragiljarvis.lara.dto.LocateTarget
import net.ragiljarvis.lara.dto.RealPingResult
import net.ragiljarvis.lara.dto.UserGroupItem
import net.ragiljarvis.lara.dto.entities.ProfileItem
import net.ragiljarvis.lara.enums.EConfigType
import java.util.UUID

/**
 * Protocol filter for the main card list. Complex profiles (policy group, proxy chain, raw custom)
 * are bucketed under [Other] so they stay reachable while a protocol is selected.
 */
enum class ProtocolFilterOption(val matches: (EConfigType) -> Boolean) {
    All({ true }),
    VMESS({ it == EConfigType.VMESS }),
    VLESS({ it == EConfigType.VLESS }),
    TROJAN({ it == EConfigType.TROJAN }),
    SHADOWSOCKS({ it == EConfigType.SHADOWSOCKS }),
    HYSTERIA2({ it == EConfigType.HYSTERIA2 }),
    WIREGUARD({ it == EConfigType.WIREGUARD }),
    HTTP({ it == EConfigType.HTTP }),
    SOCKS({ it == EConfigType.SOCKS }),
    MASQUE({ it == EConfigType.MASQUE }),
    DNSTT({ it == EConfigType.DNSTT }),
    Other({ it in COMPLEX_CONFIG_TYPES });

    companion object {
        val COMPLEX_CONFIG_TYPES = setOf(
            EConfigType.CUSTOM,
            EConfigType.CUSTOM_OUTBOUND,
            EConfigType.POLICYGROUP,
            EConfigType.PROXYCHAIN,
        )

        fun from(configType: EConfigType?): ProtocolFilterOption =
            entries.firstOrNull { it != All && it.matches(configType ?: EConfigType.CUSTOM) } ?: Other

        fun fromName(name: String?): ProtocolFilterOption =
            entries.firstOrNull { it.name == name } ?: All
    }
}

/** Locale-neutral state formatted only when it reaches the main UI. */
sealed interface MainStatus {
    data object Disconnected : MainStatus
    data object Connected : MainStatus
    data object Testing : MainStatus
    data class TestProgress(val progress: String) : MainStatus
    data class ConnectionTest(val result: ConnectionTestResult) : MainStatus
}

/**
 * Main UI state
 */
data class MainUiState(
    val groups: List<UserGroupItem> = emptyList(),
    val selectedGroupId: String = "",
    val selectedGuid: String? = null,
    val isRunning: Boolean = false,
    val isTesting: Boolean = false,
    val status: MainStatus = MainStatus.Disconnected,
    val searchQuery: String = "",
    /** Protocol filter for the card list; [ProtocolFilterOption.All] means unfiltered. */
    val protocolFilter: ProtocolFilterOption = ProtocolFilterOption.All,
    val locateTarget: LocateTarget? = null,
    val confirmRemove: Boolean = false,
    val doubleColumnDisplay: Boolean = false,
    val shareQRCodeBitmap: Bitmap? = null
)

/**
 * All possible user interaction intents
 */
sealed interface MainAction {
    data object Initialize : MainAction
    data object RefreshGroups : MainAction
    data object ToggleService : MainAction
    data object TestCurrentServer : MainAction
    data object TestAllServers : MainAction
    data object TestRealAllServers : MainAction
    data object RemoveAllServers : MainAction
    data object RemoveDuplicateServers : MainAction
    data object RemoveInvalidServers : MainAction
    data object SortByTestResults : MainAction
    data object UpdateSubscriptions : MainAction
    data object ExportAll : MainAction

    data object ImportQRcode : MainAction
    data object ImportClipboard : MainAction
    data object ImportConfigLocal : MainAction
    data class ImportManually(val type: Int) : MainAction
    data object RestartService : MainAction
    data object LocateSelectedServer : MainAction

    data class SelectGroup(val groupId: String) : MainAction
    data class SelectServer(val guid: String) : MainAction
    data class RemoveServer(val guid: String) : MainAction
    data class EditServer(val guid: String, val profile: ProfileItem) : MainAction
    data class Search(val query: String) : MainAction
    data class FilterProtocol(val option: ProtocolFilterOption) : MainAction
    data class ShareQRCode(val guid: String) : MainAction
    data class ShareClipboard(val guid: String) : MainAction
    data class ShareFullContent(val guid: String) : MainAction
    data object DismissQRCodeDialog : MainAction

    data class ImportBatchConfig(val configText: String) : MainAction

    data class LocateHandled(val target: LocateTarget) : MainAction
    data class MoveServer(val groupId: String, val fromGuid: String, val toGuid: String) : MainAction
    data object Exit : MainAction

    // ----- User-defined groups -----
    data class CreateGroup(val name: String, val parentId: String = "") : MainAction
    data class RenameGroup(val groupId: String, val name: String) : MainAction
    data class DeleteGroup(val groupId: String) : MainAction
    data class ToggleGroupCollapsed(val groupId: String) : MainAction
    data class MoveServerToGroup(val serverGuid: String, val groupId: String) : MainAction
    data class CloneServerToGroup(val serverGuid: String, val groupId: String) : MainAction
    data class PingAllInGroup(val groupId: String) : MainAction
}

/**
 * Events received from background V2Ray Core and Test services
 */
sealed class MainServiceEvent {
    data object StateRunning : MainServiceEvent()
    data object StateNotRunning : MainServiceEvent()
    data object StateStartSuccess : MainServiceEvent()
    data class StateStartFailure(val message: String? = null) : MainServiceEvent()
    data object StateStopSuccess : MainServiceEvent()
    data class MeasureDelayResult(val result: ConnectionTestResult, val requestId: String) : MainServiceEvent()
    data class MeasureDelayCancelled(val requestId: String) : MainServiceEvent()
    data class MeasureConfigSuccess(val result: RealPingResult, val requestId: String) : MainServiceEvent()
    data class MeasureConfigNotify(val progress: String, val requestId: String) : MainServiceEvent()
    data class MeasureConfigFinish(val requestId: String) : MainServiceEvent()
    data class MeasureConfigCancelled(val requestId: String) : MainServiceEvent()
    data object SubUpdateFinish : MainServiceEvent()
}

/** Main-thread request ownership; a late reply must not complete a newer test. */
internal class MainTestRequests {
    data class Bulk(val id: String, val groupId: String)

    private var current: String? = null
    var bulk: Bulk? = null
        private set
    val isTesting: Boolean get() = current != null || bulk != null

    fun beginCurrent(): String = UUID.randomUUID().toString().also { current = it }

    fun completeCurrent(id: String): Boolean {
        if (id != current) return false
        current = null
        return true
    }

    fun invalidateCurrent() {
        current = null
    }

    fun beginBulk(groupId: String): Bulk = Bulk(UUID.randomUUID().toString(), groupId).also { bulk = it }

    fun completeBulk(id: String): Bulk? {
        val request = bulk?.takeIf { it.id == id } ?: return null
        bulk = null
        return request
    }

    fun cancelBulk() {
        bulk = null
    }
}
