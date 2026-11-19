package dev.myblockchain.network;

import dev.myblockchain.network.nat.UpnpManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UpnpManagerTest {

    @Test
    @DisplayName("Kiểm tra lọc IP riêng tư và dải CGNAT (100.64.0.0/10)")
    void testIsPrivateOrCgnatIp() {
        // CGNAT (RFC 6598: 100.64.0.0 - 100.127.255.255)
        assertTrue(UpnpManager.isPrivateOrCgnatIp("100.64.0.1"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("100.100.50.25"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("100.127.255.255"));

        // Không phải CGNAT (vẫn thuộc dải 100.x nhưng ngoài khoảng 64..127)
        assertFalse(UpnpManager.isPrivateOrCgnatIp("100.63.255.255"));
        assertFalse(UpnpManager.isPrivateOrCgnatIp("100.128.0.1"));

        // Private IP cục bộ
        assertTrue(UpnpManager.isPrivateOrCgnatIp("127.0.0.1"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("localhost"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("192.168.1.1"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("192.168.0.100"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("10.0.0.5"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("172.16.0.1"));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("172.31.255.255"));

        // Public IP thật ngoài Internet
        assertFalse(UpnpManager.isPrivateOrCgnatIp("14.225.10.20"));
        assertFalse(UpnpManager.isPrivateOrCgnatIp("113.160.5.10"));
        assertFalse(UpnpManager.isPrivateOrCgnatIp("8.8.8.8"));
        assertFalse(UpnpManager.isPrivateOrCgnatIp("1.1.1.1"));

        // Null hoặc chuỗi rỗng
        assertTrue(UpnpManager.isPrivateOrCgnatIp(null));
        assertTrue(UpnpManager.isPrivateOrCgnatIp(""));
        assertTrue(UpnpManager.isPrivateOrCgnatIp("invalid.ip"));
    }

    @Test
    @DisplayName("UpnpManager close() an toàn và idempotent")
    void testCloseIdempotent() {
        try (UpnpManager manager = new UpnpManager()) {
            assertDoesNotThrow(manager::close);
            assertDoesNotThrow(manager::close); // Gọi lần 2 không văng lỗi
        }
    }
}
