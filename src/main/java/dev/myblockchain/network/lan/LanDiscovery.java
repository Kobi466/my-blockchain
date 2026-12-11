package dev.myblockchain.network.lan;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.StandardSocketOptions;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Tự động tìm kiếm các Node ngang hàng trong cùng mạng LAN bằng UDP Multicast
 * (không cần cấu hình IP thủ công hay Seed Node).
 *
 * Định dạng gói tin beacon (UTF-8, tối đa 256 bytes):
 *   MYBC_LAN_V1|<nodeId>|<tcpPort>|<genesisHashPrefix>
 */
public class LanDiscovery implements AutoCloseable {
    public static final String MULTICAST_GROUP = "239.255.42.99";
    public static final int DEFAULT_DISCOVERY_PORT = 8888;
    public static final long DEFAULT_ANNOUNCE_INTERVAL_MS = 3_000L;
    public static final String PROTOCOL_MAGIC = "MYBC_LAN_V1";
    public static final int MAX_PACKET_BYTES = 256;
    private static final int GENESIS_PREFIX_LENGTH = 12;

    /**
     * Thông tin peer được phát hiện qua beacon UDP.
     * Lưu ý: IP luôn được lấy từ địa chỉ nguồn của DatagramPacket, không tin dữ liệu tự khai báo.
     */
    public record DiscoveredPeer(String nodeId, String host, int tcpPort, String genesisHashPrefix) {}

    @FunctionalInterface
    public interface DiscoveryListener {
        void onPeerDiscovered(DiscoveredPeer peer);
    }

    private final String localNodeId;
    private final int localTcpPort;
    private final String localGenesisPrefix;
    private final int discoveryPort;
    private final long announceIntervalMs;
    private final DiscoveryListener listener;
    private final BooleanSupplier shouldAnnounce;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private MulticastSocket socket;
    private InetAddress groupAddress;
    private List<NetworkInterface> joinedInterfaces = List.of();
    private Thread listenerThread;
    private ScheduledExecutorService announcerExecutor;

    public LanDiscovery(
            String localNodeId,
            int localTcpPort,
            String genesisHash,
            DiscoveryListener listener,
            BooleanSupplier shouldAnnounce
    ) {
        this(localNodeId, localTcpPort, genesisHash, DEFAULT_DISCOVERY_PORT, DEFAULT_ANNOUNCE_INTERVAL_MS, listener, shouldAnnounce);
    }

    public LanDiscovery(
            String localNodeId,
            int localTcpPort,
            String genesisHash,
            int discoveryPort,
            long announceIntervalMs,
            DiscoveryListener listener,
            BooleanSupplier shouldAnnounce
    ) {
        this.localNodeId = Objects.requireNonNull(localNodeId, "localNodeId cannot be null");
        if (localTcpPort <= 0 || localTcpPort > 65535) {
            throw new IllegalArgumentException("localTcpPort must be in 1..65535");
        }
        if (discoveryPort <= 0 || discoveryPort > 65535) {
            throw new IllegalArgumentException("discoveryPort must be in 1..65535");
        }
        if (announceIntervalMs < 100) {
            throw new IllegalArgumentException("announceIntervalMs must be >= 100ms");
        }
        this.localTcpPort = localTcpPort;
        this.localGenesisPrefix = normalizeGenesisPrefix(genesisHash);
        this.discoveryPort = discoveryPort;
        this.announceIntervalMs = announceIntervalMs;
        this.listener = Objects.requireNonNull(listener, "listener cannot be null");
        this.shouldAnnounce = shouldAnnounce != null ? shouldAnnounce : () -> true;
    }

    public static String normalizeGenesisPrefix(String genesisHash) {
        if (genesisHash == null || genesisHash.isBlank()) {
            return "";
        }
        String trimmed = genesisHash.trim();
        return trimmed.length() > GENESIS_PREFIX_LENGTH
                ? trimmed.substring(0, GENESIS_PREFIX_LENGTH)
                : trimmed;
    }

    public String buildBeaconMessage() {
        return PROTOCOL_MAGIC + "|" + localNodeId + "|" + localTcpPort + "|" + localGenesisPrefix;
    }

    /**
     * Phân tích và thẩm định gói tin UDP nhận được từ mạng LAN.
     * Trả về Optional.empty() nếu gói tin sai định dạng, là của chính mình, hoặc khác chuỗi Genesis.
     */
    public static Optional<DiscoveredPeer> parseBeacon(
            String rawMessage,
            String senderHost,
            String localNodeId,
            String localGenesisPrefix
    ) {
        if (rawMessage == null || senderHost == null || senderHost.isBlank()) {
            return Optional.empty();
        }
        String trimmed = rawMessage.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_PACKET_BYTES) {
            return Optional.empty();
        }
        String[] parts = trimmed.split("\\|", -1);
        if (parts.length != 4) {
            return Optional.empty();
        }
        if (!PROTOCOL_MAGIC.equals(parts[0])) {
            return Optional.empty();
        }
        String remoteNodeId = parts[1].trim();
        if (remoteNodeId.isEmpty() || remoteNodeId.length() > 64 || remoteNodeId.equals(localNodeId)) {
            return Optional.empty();
        }
        int remotePort;
        try {
            remotePort = Integer.parseInt(parts[2].trim());
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        if (remotePort <= 0 || remotePort > 65535) {
            return Optional.empty();
        }
        String remoteGenesisPrefix = parts[3].trim();
        if (localGenesisPrefix != null && !localGenesisPrefix.isEmpty() && !localGenesisPrefix.equals(remoteGenesisPrefix)) {
            return Optional.empty();
        }
        return Optional.of(new DiscoveredPeer(remoteNodeId, senderHost, remotePort, remoteGenesisPrefix));
    }

    public synchronized void start() throws IOException {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            this.groupAddress = InetAddress.getByName(MULTICAST_GROUP);
            this.socket = new MulticastSocket(null);
            this.socket.setReuseAddress(true);
            this.socket.bind(new InetSocketAddress(discoveryPort));
            this.socket.setOption(StandardSocketOptions.IP_MULTICAST_TTL, 1);
            this.socket.setOption(StandardSocketOptions.IP_MULTICAST_LOOP, true);

            InetSocketAddress groupSocketAddress = new InetSocketAddress(groupAddress, discoveryPort);
            List<NetworkInterface> multicastInterfaces = findMulticastInterfaces();
            List<NetworkInterface> joined = new ArrayList<>();
            for (NetworkInterface nif : multicastInterfaces) {
                try {
                    this.socket.joinGroup(groupSocketAddress, nif);
                    joined.add(nif);
                } catch (IOException ignored) {
                    // Bỏ qua interface không hỗ trợ join multicast IPv4
                }
            }
            if (joined.isEmpty()) {
                this.socket.joinGroup(groupSocketAddress, null);
            }
            this.joinedInterfaces = joined;

            this.listenerThread = new Thread(this::listenLoop, "lan-discovery-listener-" + localNodeId);
            this.listenerThread.setDaemon(true);
            this.listenerThread.start();

            this.announcerExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "lan-discovery-announcer-" + localNodeId);
                t.setDaemon(true);
                return t;
            });
            this.announcerExecutor.scheduleAtFixedRate(
                    this::sendBeaconSafe,
                    150L,
                    announceIntervalMs,
                    TimeUnit.MILLISECONDS
            );
        } catch (IOException e) {
            running.set(false);
            closeSocketQuietly();
            throw e;
        }
    }

    private void listenLoop() {
        byte[] buffer = new byte[MAX_PACKET_BYTES];
        while (running.get() && socket != null && !socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String raw = new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8);
                String senderIp = packet.getAddress() != null ? packet.getAddress().getHostAddress() : null;
                Optional<DiscoveredPeer> parsed = parseBeacon(raw, senderIp, localNodeId, localGenesisPrefix);
                if (parsed.isPresent()) {
                    try {
                        listener.onPeerDiscovered(parsed.get());
                    } catch (Exception e) {
                        System.err.println("[LAN Discovery] Lỗi xử lý peer phát hiện: " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("[LAN Discovery] Lỗi nhận gói UDP: " + e.getMessage());
                }
            }
        }
    }

    private void sendBeaconSafe() {
        if (!running.get() || socket == null || socket.isClosed()) {
            return;
        }
        try {
            if (!shouldAnnounce.getAsBoolean()) {
                return;
            }
            byte[] payload = buildBeaconMessage().getBytes(StandardCharsets.UTF_8);
            if (joinedInterfaces.isEmpty()) {
                DatagramPacket packet = new DatagramPacket(payload, payload.length, groupAddress, discoveryPort);
                socket.send(packet);
                return;
            }
            for (NetworkInterface nif : joinedInterfaces) {
                try {
                    socket.setOption(StandardSocketOptions.IP_MULTICAST_IF, nif);
                    DatagramPacket packet = new DatagramPacket(payload, payload.length, groupAddress, discoveryPort);
                    socket.send(packet);
                } catch (IOException ignored) {
                    // Bỏ qua interface tạm thời không gửi được
                }
            }
        } catch (Throwable t) {
            if (running.get()) {
                System.err.println("[LAN Discovery] Lỗi phát beacon UDP: " + t.getMessage());
            }
        }
    }

    private static List<NetworkInterface> findMulticastInterfaces() throws SocketException {
        List<NetworkInterface> physical = new ArrayList<>();
        List<NetworkInterface> fallback = new ArrayList<>();
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        if (interfaces == null) {
            return List.of();
        }
        while (interfaces.hasMoreElements()) {
            NetworkInterface nif = interfaces.nextElement();
            if (!nif.isUp() || !nif.supportsMulticast() || nif.isVirtual()) {
                continue;
            }
            if (!hasIpv4Address(nif)) {
                continue;
            }
            if (nif.isLoopback() || isVirtualOrTunnelInterface(nif.getName())) {
                fallback.add(nif);
            } else {
                physical.add(nif);
            }
        }
        return !physical.isEmpty() ? physical : fallback;
    }

    /**
     * Tự động phát hiện địa chỉ IPv4 LAN thật của máy (ví dụ 192.168.x.x hoặc 10.x.x.x),
     * ưu tiên card mạng vật lý và bỏ qua loopback/docker/VPN ảo.
     */
    public static String detectLocalLanIp() {
        try {
            String fallbackSiteLocal = null;
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) {
                return null;
            }
            while (interfaces.hasMoreElements()) {
                NetworkInterface nif = interfaces.nextElement();
                if (!nif.isUp() || nif.isLoopback() || nif.isVirtual()) {
                    continue;
                }
                boolean virtualName = isVirtualOrTunnelInterface(nif.getName());
                Enumeration<InetAddress> addresses = nif.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress() && !addr.isLinkLocalAddress()) {
                        if (!virtualName && addr.isSiteLocalAddress()) {
                            return addr.getHostAddress();
                        }
                        if (fallbackSiteLocal == null && addr.isSiteLocalAddress()) {
                            fallbackSiteLocal = addr.getHostAddress();
                        }
                    }
                }
            }
            return fallbackSiteLocal;
        } catch (SocketException e) {
            return null;
        }
    }

    private static boolean hasIpv4Address(NetworkInterface nif) {
        Enumeration<InetAddress> addresses = nif.getInetAddresses();
        while (addresses.hasMoreElements()) {
            if (addresses.nextElement() instanceof Inet4Address) {
                return true;
            }
        }
        return false;
    }

    private static boolean isVirtualOrTunnelInterface(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        return lower.startsWith("docker")
                || lower.startsWith("br-")
                || lower.startsWith("veth")
                || lower.startsWith("virbr")
                || lower.startsWith("vbox")
                || lower.startsWith("vmnet")
                || lower.startsWith("tailscale")
                || lower.startsWith("wg")
                || lower.startsWith("tun")
                || lower.startsWith("tap");
    }

    public boolean isRunning() {
        return running.get();
    }

    public int getDiscoveryPort() {
        return discoveryPort;
    }

    private void closeSocketQuietly() {
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }

    @Override
    public synchronized void close() {
        if (!running.getAndSet(false)) {
            return;
        }
        if (announcerExecutor != null) {
            announcerExecutor.shutdownNow();
            announcerExecutor = null;
        }
        closeSocketQuietly();
    }
}
