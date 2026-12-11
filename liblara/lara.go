package lara

import (
	"github.com/2dust/AndroidLibXrayLite"
	"laradnstt/mobile"
)

// ---------------------------------------------------------------------------
// Callback interfaces.
//
// gobind cannot marshal a Go func type, and it cannot generate bindings for
// types that merely live inside an imported package. So we re-declare the two
// callback interfaces HERE (in package `lara`) and adapt them to the real
// interfaces inside libv2ray through unexported adapter structs.
// ---------------------------------------------------------------------------

// CoreCallbackHandler receives lifecycle/status notifications from the Xray core.
type CoreCallbackHandler interface {
	Startup() int
	Shutdown() int
	OnEmitStatus(status int, msg string) int
}

// ProcessFinder maps a connection to the UID of the owning Android process.
type ProcessFinder interface {
	FindProcessByConnection(network, srcIP string, srcPort int, destIP string, destPort int) int
}

// xrayCallbackAdapter forwards libv2ray.CoreCallbackHandler calls to the
// lara.CoreCallbackHandler implementation supplied from Kotlin.
type xrayCallbackAdapter struct{ impl CoreCallbackHandler }

func (a xrayCallbackAdapter) Startup() int                 { return a.impl.Startup() }
func (a xrayCallbackAdapter) Shutdown() int                { return a.impl.Shutdown() }
func (a xrayCallbackAdapter) OnEmitStatus(s int, m string) int { return a.impl.OnEmitStatus(s, m) }

// xrayProcessFinderAdapter forwards libv2ray.ProcessFinder calls to the
// lara.ProcessFinder implementation supplied from Kotlin.
type xrayProcessFinderAdapter struct{ impl ProcessFinder }

func (a xrayProcessFinderAdapter) FindProcessByConnection(network, srcIP string, srcPort int, destIP string, destPort int) int {
	return a.impl.FindProcessByConnection(network, srcIP, srcPort, destIP, destPort)
}

// ---------------------------------------------------------------------------
// CoreController wrapper.
//
// The real controller carries an exported bool field (IsRunning). gobind
// errors on exported struct fields, so we keep the underlying pointer
// unexported and expose the flag through a GetIsRunning() method instead.
// ---------------------------------------------------------------------------

// CoreController manages the lifecycle of a single Xray core instance.
type CoreController struct {
	ctrl *libv2ray.CoreController
}

// NewCoreController creates a controller bound to the given callback handler.
func NewCoreController(s CoreCallbackHandler) *CoreController {
	return &CoreController{ctrl: libv2ray.NewCoreController(xrayCallbackAdapter{impl: s})}
}

// RegisterProcessFinder installs a per-app (UID) process finder. Pass nil to unregister.
func (c *CoreController) RegisterProcessFinder(finder ProcessFinder) {
	if finder == nil {
		c.ctrl.RegisterProcessFinder(nil)
		return
	}
	c.ctrl.RegisterProcessFinder(xrayProcessFinderAdapter{impl: finder})
}

// StartLoop configures and starts the Xray core. tunFd 0 means "no TUN".
func (c *CoreController) StartLoop(configContent string, tunFd int32) error {
	return c.ctrl.StartLoop(configContent, tunFd)
}

// StopLoop shuts the core down and releases its resources.
func (c *CoreController) StopLoop() error {
	return c.ctrl.StopLoop()
}

// GetIsRunning reports whether the core instance is currently running.
func (c *CoreController) GetIsRunning() bool {
	return c.ctrl.IsRunning
}

// MeasureDelay measures round-trip latency through the running core (ms, -1 on failure).
func (c *CoreController) MeasureDelay(url string) (int64, error) {
	return c.ctrl.MeasureDelay(url)
}

// QueryAllOutboundTrafficStats returns and resets outbound counters as
// "tag,direction,value;..." (empty string when stats are unavailable).
func (c *CoreController) QueryAllOutboundTrafficStats() string {
	return c.ctrl.QueryAllOutboundTrafficStats()
}

// ---------------------------------------------------------------------------
// Package-level (static on the generated Java `Lara` class) functions.
// ---------------------------------------------------------------------------

// InitCoreEnv sets the asset/cert path and the XUDP base key, and enables
// reading missing files from the Android asset system.
func InitCoreEnv(envPath, key string) {
	libv2ray.InitCoreEnv(envPath, key)
}

// ReconcileBrowserDialer updates (or, when empty, disables) the browser dialer.
func ReconcileBrowserDialer(dialerAddr string) {
	libv2ray.ReconcileBrowserDialer(dialerAddr)
}

// CheckVersionX returns the library and Xray-core version string.
func CheckVersionX() string {
	return libv2ray.CheckVersionX()
}

// MeasureOutboundDelay measures outbound latency for a config + URL (ms, -1 on failure).
func MeasureOutboundDelay(configureFileContent, url string) (int64, error) {
	return libv2ray.MeasureOutboundDelay(configureFileContent, url)
}

// FetchTlsCertSha256 probes a TLS endpoint and returns its leaf-cert SHA-256 JSON.
func FetchTlsCertSha256(requestJSON string) string {
	return libv2ray.FetchTlsCertSha256(requestJSON)
}

// FetchQuicCertSha256 probes a QUIC endpoint and returns its leaf-cert SHA-256 JSON.
func FetchQuicCertSha256(requestJSON string) string {
	return libv2ray.FetchQuicCertSha256(requestJSON)
}

// ---------------------------------------------------------------------------
// DnsttClient wrapper (DNSTT DNS-tunnel client).
// SetProtectSocket is deliberately NOT exposed: gobind cannot marshal func types.
// ---------------------------------------------------------------------------

// DnsttClient wraps a running dnstt tunnel client with a local TCP listener.
type DnsttClient struct {
	client *mobile.DnsttClient
}

// NewDnsttClient creates a dnstt client (static on `Lara`).
func NewDnsttClient(dnsServer, tunnelDomain, pubKeyHex, listenAddr string) (*DnsttClient, error) {
	client, err := mobile.NewClient(dnsServer, tunnelDomain, pubKeyHex, listenAddr)
	if err != nil {
		return nil, err
	}
	return &DnsttClient{client: client}, nil
}

// Start brings up the DNS tunnel and begins listening locally.
func (c *DnsttClient) Start() error {
	return c.client.Start()
}

// Stop tears down the tunnel and closes the local listener.
func (c *DnsttClient) Stop() {
	c.client.Stop()
}

// IsRunning reports whether the client is running.
func (c *DnsttClient) IsRunning() bool {
	return c.client.IsRunning()
}

// SetShareProxy binds the local listener to 0.0.0.0 (LAN sharing) when true.
func (c *DnsttClient) SetShareProxy(enabled bool) {
	c.client.SetShareProxy(enabled)
}

// IsShareProxyEnabled reports whether LAN sharing is enabled.
func (c *DnsttClient) IsShareProxyEnabled() bool {
	return c.client.IsShareProxyEnabled()
}
