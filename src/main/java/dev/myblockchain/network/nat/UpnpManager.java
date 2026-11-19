package dev.myblockchain.network.nat;

import org.bitlet.weupnp.GatewayDevice;
import org.bitlet.weupnp.GatewayDiscover;
import org.bitlet.weupnp.PortMappingEntry;

import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Quản lý mở/đóng cổng tự động trên Router Wi-Fi qua giao thức UPnP IGD.
 * Tự động phát hiện mạng CGNAT của nhà mạng và dọn dẹp port mapping khi tắt node.
 */
public class UpnpManager implements AutoCloseable {
    private GatewayDevice activeGateway;
    private int mappedPort = -1;
    private String externalIp;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /**
     * Cố gắng mở cổng TCP trên Router bằng UPnP.
     *
     * @param localPort Cổng TCP local cần mở
     * @return Public IP nếu mở cổng thành công và là IP public thật, ngược lại trả về null.
     */
    public synchronized String openPort(int localPort) {
        if (closed.get()) {
            return null;
        }
        try {
            System.out.println("[UPnP] Đang tìm kiếm Router hỗ trợ UPnP trong mạng LAN...");
            GatewayDiscover discover = new GatewayDiscover();
            discover.setTimeout(2500); // 2.5s timeout tránh block lâu
            discover.discover();

            GatewayDevice gateway = discover.getValidGateway();
            if (gateway == null) {
                System.out.println("[UPnP] Không tìm thấy Router hỗ trợ UPnP trong mạng LAN.");
                return null;
            }

            InetAddress localAddress = gateway.getLocalAddress();
            String wanIp = gateway.getExternalIPAddress();

            if (wanIp == null || isPrivateOrCgnatIp(wanIp)) {
                System.out.println("[UPnP] Router đang nằm sau CGNAT/NAT nhiều lớp (WAN IP: " + wanIp + "). Không thể nhận kết nối Inbound công khai.");
                return null;
            }

            // Kiểm tra xem cổng này đã được map bởi thiết bị khác chưa
            PortMappingEntry existing = new PortMappingEntry();
            if (gateway.getSpecificPortMappingEntry(localPort, "TCP", existing)) {
                if (existing.getInternalClient() != null && !localAddress.getHostAddress().equals(existing.getInternalClient())) {
                    System.err.println("[UPnP] Cổng " + localPort + " đang bị thiết bị khác chiếm dụng: " + existing.getInternalClient());
                    return null;
                }
            }

            boolean mapped = gateway.addPortMapping(
                    localPort,
                    localPort,
                    localAddress.getHostAddress(),
                    "TCP",
                    "MyBlockchain P2P Node"
            );

            if (mapped) {
                this.activeGateway = gateway;
                this.mappedPort = localPort;
                this.externalIp = wanIp;
                System.out.println("[UPnP] Mở cổng thành công: " + wanIp + ":" + localPort
                        + " -> " + localAddress.getHostAddress() + ":" + localPort);
                return wanIp;
            } else {
                System.err.println("[UPnP] Router từ chối yêu cầu mở cổng " + localPort);
                return null;
            }
        } catch (Exception e) {
            System.err.println("[UPnP] Lỗi khi cấu hình UPnP: " + e.getMessage());
            return null;
        }
    }

    /**
     * Kiểm tra xem WAN IP có phải IP nội bộ hoặc dải CGNAT (100.64.0.0/10) của nhà mạng không.
     */
    public static boolean isPrivateOrCgnatIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return true;
        }
        try {
            InetAddress addr = InetAddress.getByName(ip.trim());
            if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress()) {
                return true;
            }
            byte[] bytes = addr.getAddress();
            if (bytes.length == 4) {
                int first = bytes[0] & 0xFF;
                int second = bytes[1] & 0xFF;
                // 10.0.0.0/8
                if (first == 10) return true;
                // 172.16.0.0/12
                if (first == 172 && (second >= 16 && second <= 31)) return true;
                // 192.168.0.0/16
                if (first == 192 && second == 168) return true;
                // CGNAT chuẩn RFC 6598: 100.64.0.0/10 (100.64.0.0 - 100.127.255.255)
                if (first == 100 && (second >= 64 && second <= 127)) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    public String getExternalIp() {
        return externalIp;
    }

    public int getMappedPort() {
        return mappedPort;
    }

    @Override
    public synchronized void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        if (activeGateway != null && mappedPort > 0) {
            try {
                activeGateway.deletePortMapping(mappedPort, "TCP");
                System.out.println("[UPnP] Đã gỡ Port Mapping cho cổng " + mappedPort);
            } catch (Exception e) {
                System.err.println("[UPnP] Không thể gỡ Port Mapping: " + e.getMessage());
            } finally {
                activeGateway = null;
                mappedPort = -1;
            }
        }
    }
}
