// Package mobile provides a gomobile-friendly interface to the dnstt DNS-tunnel
// client for Lara (net.ragiljarvis.lara).
//
// It is derived from the public-domain dnstt project (bamsoftware.com/software/dnstt)
// and the public-domain mobile wrapper shipped with dnstt_xyz_app. It exposes a local
// TCP listener that pipes each accepted connection through the DNS tunnel to the
// dnstt-server. Destination handling is done server-side (the seller's dnstt-server
// forwards each stream to its SOCKS5 proxy) — so the local listener is a raw pipe and
// is meant to be pointed at by an Xray "socks" outbound.
package mobile

import (
	"bytes"
	"context"
	"crypto/rand"
	"encoding/base32"
	"encoding/binary"
	"fmt"
	"io"
	"log"
	"net"
	"strings"
	"sync"
	"time"

	"github.com/xtaci/kcp-go/v5"
	"github.com/xtaci/smux"
	"laradnstt/dns"
	"laradnstt/noise"
	"laradnstt/turbotunnel"
)

const (
	// idleTimeout closes smux streams idle for this long.
	idleTimeout = 2 * time.Minute

	// handshakeTimeout bounds the Noise handshake (fast feedback on bad config).
	handshakeTimeout = 10 * time.Second

	// Padding configuration for DNS queries.
	numPadding        = 3
	numPaddingForPoll = 8

	// Poll timing to keep the tunnel responsive without flooding.
	initPollDelay       = 500 * time.Millisecond
	maxPollDelay        = 10 * time.Second
	pollDelayMultiplier = 2.0
	pollLimit           = 16
)

// base32Encoding is base32 without padding (DNS label alphabet).
var base32Encoding = base32.StdEncoding.WithPadding(base32.NoPadding)

// ProtectSocketFunc is a callback to exclude a socket from VPN routing
// (prevents a routing loop when the app runs in full-device VPN mode).
type ProtectSocketFunc func(fd int) bool

// DnsttClient wraps a running dnstt tunnel client with a local TCP listener.
type DnsttClient struct {
	mu            sync.Mutex
	running       bool
	listener      net.Listener
	conn          net.PacketConn
	ctx           context.Context
	cancel        context.CancelFunc
	pubKey        []byte
	domain        string
	dnsAddr       string
	listenAddr    string
	sess          *smux.Session
	protectSocket ProtectSocketFunc
	shareProxy    bool // bind to 0.0.0.0 instead of 127.0.0.1
}

// NewClient creates a dnstt client. pubKeyHex is the server's Noise public key,
// dnsServer is the resolver to send DNS queries to, tunnelDomain is the tunnel
// namespace, listenAddr is the local TCP address to bind (e.g. 127.0.0.1:7000).
func NewClient(dnsServer, tunnelDomain, pubKeyHex, listenAddr string) (*DnsttClient, error) {
	pubKey, err := noise.DecodeKey(pubKeyHex)
	if err != nil {
		return nil, fmt.Errorf("invalid public key: %v", err)
	}
	return &DnsttClient{
		pubKey:     pubKey,
		domain:     tunnelDomain,
		dnsAddr:    dnsServer,
		listenAddr: listenAddr,
	}, nil
}

// SetProtectSocket installs a callback to exclude sockets from VPN routing.
func (c *DnsttClient) SetProtectSocket(protectFunc ProtectSocketFunc) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.protectSocket = protectFunc
}

// SetShareProxy binds the local listener to 0.0.0.0 (LAN sharing) when true.
func (c *DnsttClient) SetShareProxy(enabled bool) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.shareProxy = enabled
}

// IsShareProxyEnabled reports whether LAN sharing is enabled.
func (c *DnsttClient) IsShareProxyEnabled() bool {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.shareProxy
}

// Start brings up the DNS tunnel and begins listening locally.
func (c *DnsttClient) Start() error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.running {
		return nil
	}

	domain, err := dns.ParseName(c.domain)
	if err != nil {
		return fmt.Errorf("invalid domain: %v", err)
	}

	dnsAddr := c.dnsAddr
	if _, _, err := net.SplitHostPort(dnsAddr); err != nil {
		dnsAddr = net.JoinHostPort(dnsAddr, "53")
	}
	remoteAddr, err := net.ResolveUDPAddr("udp", dnsAddr)
	if err != nil {
		return fmt.Errorf("failed to resolve DNS server: %v", err)
	}

	// IPv4-only UDP socket bound to 0.0.0.0 to avoid IPv6 routing issues.
	pconn, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4zero, Port: 0})
	if err != nil {
		return fmt.Errorf("failed to create UDP socket: %v", err)
	}

	if c.protectSocket != nil {
		rawConn, err := pconn.SyscallConn()
		if err != nil {
			pconn.Close()
			return fmt.Errorf("failed to get socket control: %v", err)
		}
		var protectErr error
		err = rawConn.Control(func(fd uintptr) {
			if !c.protectSocket(int(fd)) {
				protectErr = fmt.Errorf("failed to protect socket")
			}
		})
		if err != nil {
			pconn.Close()
			return fmt.Errorf("failed to control socket: %v", err)
		}
		if protectErr != nil {
			pconn.Close()
			return protectErr
		}
	}
	c.conn = pconn

	c.ctx, c.cancel = context.WithCancel(context.Background())

	mtu := dnsNameCapacity(domain) - 8 - 1 - numPadding - 1
	if mtu < 80 {
		pconn.Close()
		return fmt.Errorf("domain %s leaves only %d bytes for payload", domain, mtu)
	}

	dnsConn := newDNSPacketConn(pconn, remoteAddr, domain)

	kcpConn, err := kcp.NewConn2(remoteAddr, nil, 0, 0, dnsConn)
	if err != nil {
		pconn.Close()
		return fmt.Errorf("opening KCP conn: %v", err)
	}
	kcpConn.SetStreamMode(true)
	kcpConn.SetNoDelay(0, 0, 0, 1)
	kcpConn.SetWindowSize(turbotunnel.QueueSize/2, turbotunnel.QueueSize/2)
	if !kcpConn.SetMtu(mtu) {
		kcpConn.Close()
		pconn.Close()
		return fmt.Errorf("failed to set MTU")
	}

	type noiseResult struct {
		conn io.ReadWriteCloser
		err  error
	}
	noiseResultChan := make(chan noiseResult, 1)
	go func() {
		conn, err := noise.NewClient(kcpConn, c.pubKey)
		noiseResultChan <- noiseResult{conn, err}
	}()

	var noiseConn io.ReadWriteCloser
	select {
	case result := <-noiseResultChan:
		if result.err != nil {
			kcpConn.Close()
			pconn.Close()
			return fmt.Errorf("failed to create noise session: %v", result.err)
		}
		noiseConn = result.conn
	case <-time.After(handshakeTimeout):
		kcpConn.Close()
		pconn.Close()
		return fmt.Errorf("connection timeout: DNS server not responding")
	}

	smuxConfig := smux.DefaultConfig()
	smuxConfig.Version = 2
	smuxConfig.KeepAliveTimeout = idleTimeout
	smuxConfig.MaxStreamBuffer = 1 * 1024 * 1024
	sess, err := smux.Client(noiseConn, smuxConfig)
	if err != nil {
		noiseConn.Close()
		pconn.Close()
		return fmt.Errorf("opening smux session: %v", err)
	}
	c.sess = sess

	listenAddr := c.listenAddr
	if c.shareProxy && strings.HasPrefix(listenAddr, "127.0.0.1:") {
		port := strings.TrimPrefix(listenAddr, "127.0.0.1:")
		listenAddr = "0.0.0.0:" + port
	}

	listener, err := net.Listen("tcp", listenAddr)
	if err != nil {
		sess.Close()
		pconn.Close()
		return fmt.Errorf("failed to start listener: %v", err)
	}
	c.listener = listener

	go c.acceptLoop()
	c.running = true
	log.Printf("dnstt client started, listening on %s", listenAddr)
	return nil
}

// Stop tears down the tunnel and closes the local listener.
func (c *DnsttClient) Stop() {
	c.mu.Lock()
	defer c.mu.Unlock()
	if !c.running {
		return
	}
	if c.cancel != nil {
		c.cancel()
	}
	if c.sess != nil {
		c.sess.Close()
	}
	if c.listener != nil {
		c.listener.Close()
	}
	if c.conn != nil {
		c.conn.Close()
	}
	c.running = false
	log.Printf("dnstt client stopped")
}

// IsRunning reports whether the client is running.
func (c *DnsttClient) IsRunning() bool {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.running
}

func (c *DnsttClient) acceptLoop() {
	for {
		select {
		case <-c.ctx.Done():
			return
		default:
		}
		conn, err := c.listener.Accept()
		if err != nil {
			if c.ctx.Err() != nil {
				return
			}
			continue
		}
		go c.handleConnection(conn.(*net.TCPConn))
	}
}

// handleConnection pipes a local TCP connection through one smux stream to the
// dnstt-server (destination is resolved server-side).
func (c *DnsttClient) handleConnection(local *net.TCPConn) {
	defer local.Close()

	c.mu.Lock()
	sess := c.sess
	c.mu.Unlock()
	if sess == nil {
		return
	}

	stream, err := sess.OpenStream()
	if err != nil {
		log.Printf("failed to open stream: %v", err)
		return
	}
	defer stream.Close()

	var wg sync.WaitGroup
	wg.Add(2)
	go func() {
		defer wg.Done()
		io.Copy(stream, local)
		local.CloseRead()
		stream.Close()
	}()
	go func() {
		defer wg.Done()
		io.Copy(local, stream)
		local.CloseWrite()
	}()
	wg.Wait()
}

// dnsNameCapacity returns the payload bytes available given the tunnel domain length.
func dnsNameCapacity(domain dns.Name) int {
	capacity := 255
	capacity -= 1 // null terminator
	for _, label := range domain {
		capacity -= len(label) + 1
	}
	capacity = capacity * 63 / 64
	capacity = capacity * 5 / 8
	return capacity
}

// dnsPacketConn wraps a PacketConn to encode/decode the dnstt DNS protocol.
type dnsPacketConn struct {
	clientID turbotunnel.ClientID
	domain   dns.Name
	pollChan chan struct{}
	*turbotunnel.QueuePacketConn
}

func newDNSPacketConn(transport net.PacketConn, addr net.Addr, domain dns.Name) *dnsPacketConn {
	clientID := turbotunnel.NewClientID()
	c := &dnsPacketConn{
		clientID:        clientID,
		domain:          domain,
		pollChan:        make(chan struct{}, pollLimit),
		QueuePacketConn: turbotunnel.NewQueuePacketConn(clientID, 0),
	}
	go c.recvLoop(transport)
	go c.sendLoop(transport, addr)
	return c
}

func (c *dnsPacketConn) recvLoop(transport net.PacketConn) {
	for {
		var buf [4096]byte
		n, addr, err := transport.ReadFrom(buf[:])
		if err != nil {
			if err, ok := err.(net.Error); ok && err.Temporary() {
				continue
			}
			return
		}
		resp, err := dns.MessageFromWireFormat(buf[:n])
		if err != nil {
			continue
		}
		payload := c.dnsResponsePayload(&resp)
		if payload == nil {
			continue
		}
		r := bytes.NewReader(payload)
		any := false
		for {
			p, err := c.nextPacket(r)
			if err != nil {
				break
			}
			any = true
			c.QueuePacketConn.QueueIncoming(p, addr)
		}
		if any {
			select {
			case c.pollChan <- struct{}{}:
			default:
			}
		}
	}
}

func (c *dnsPacketConn) dnsResponsePayload(resp *dns.Message) []byte {
	if resp.Flags&0x8000 != 0x8000 {
		return nil
	}
	if resp.Flags&0x000f != dns.RcodeNoError {
		return nil
	}
	if len(resp.Answer) != 1 {
		return nil
	}
	answer := resp.Answer[0]
	if _, ok := answer.Name.TrimSuffix(c.domain); !ok {
		return nil
	}
	if answer.Type != dns.RRTypeTXT {
		return nil
	}
	payload, err := dns.DecodeRDataTXT(answer.Data)
	if err != nil {
		return nil
	}
	return payload
}

func (c *dnsPacketConn) nextPacket(r *bytes.Reader) ([]byte, error) {
	var n uint16
	if err := binary.Read(r, binary.BigEndian, &n); err != nil {
		return nil, err
	}
	p := make([]byte, n)
	if _, err := io.ReadFull(r, p); err == io.EOF {
		return p, io.ErrUnexpectedEOF
	}
	return p, nil
}

func (c *dnsPacketConn) sendLoop(transport net.PacketConn, addr net.Addr) {
	pollDelay := initPollDelay
	pollTimer := time.NewTimer(pollDelay)
	for {
		var p []byte
		outgoing := c.QueuePacketConn.OutgoingQueue(addr)
		pollTimerExpired := false

		select {
		case p = <-outgoing:
		default:
			select {
			case p = <-outgoing:
			case <-c.pollChan:
			case <-pollTimer.C:
				pollTimerExpired = true
			}
		}

		if len(p) > 0 {
			select {
			case <-c.pollChan:
			default:
			}
		}

		if pollTimerExpired {
			pollDelay = time.Duration(float64(pollDelay) * pollDelayMultiplier)
			if pollDelay > maxPollDelay {
				pollDelay = maxPollDelay
			}
		} else {
			if !pollTimer.Stop() {
				<-pollTimer.C
			}
			pollDelay = initPollDelay
		}
		pollTimer.Reset(pollDelay)

		if err := c.send(transport, p, addr); err != nil {
			log.Printf("send: %v", err)
		}
	}
}

func (c *dnsPacketConn) send(transport net.PacketConn, p []byte, addr net.Addr) error {
	if len(p) >= 224 {
		return fmt.Errorf("packet too long")
	}
	var buf bytes.Buffer
	buf.Write(c.clientID[:])
	n := numPadding
	if len(p) == 0 {
		n = numPaddingForPoll
	}
	buf.WriteByte(byte(224 + n))
	io.CopyN(&buf, rand.Reader, int64(n))
	if len(p) > 0 {
		buf.WriteByte(byte(len(p)))
		buf.Write(p)
	}
	decoded := buf.Bytes()

	encoded := make([]byte, base32Encoding.EncodedLen(len(decoded)))
	base32Encoding.Encode(encoded, decoded)
	encoded = bytes.ToLower(encoded)
	labels := chunks(encoded, 63)
	labels = append(labels, c.domain...)
	name, err := dns.NewName(labels)
	if err != nil {
		return err
	}

	var id uint16
	binary.Read(rand.Reader, binary.BigEndian, &id)
	query := &dns.Message{
		ID:    id,
		Flags: 0x0100,
		Question: []dns.Question{
			{Name: name, Type: dns.RRTypeTXT, Class: dns.ClassIN},
		},
		Additional: []dns.RR{
			{Name: dns.Name{}, Type: dns.RRTypeOPT, Class: 4096, TTL: 0, Data: []byte{}},
		},
	}
	wireData, err := query.WireFormat()
	if err != nil {
		return err
	}
	_, err = transport.WriteTo(wireData, addr)
	if err != nil && !isNetworkClosedError(err) {
		return err
	}
	return nil
}

func isNetworkClosedError(err error) bool {
	if err == nil {
		return false
	}
	errStr := err.Error()
	return strings.Contains(errStr, "closed network connection") ||
		strings.Contains(errStr, "broken pipe") ||
		strings.Contains(errStr, "connection refused")
}

func chunks(p []byte, n int) [][]byte {
	var result [][]byte
	for len(p) > 0 {
		sz := len(p)
		if sz > n {
			sz = n
		}
		result = append(result, p[:sz])
		p = p[sz:]
	}
	return result
}
