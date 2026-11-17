package dev.myblockchain.network;

import dev.myblockchain.network.peer.PeerPersistence;
import dev.myblockchain.network.peer.PeerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PeerPersistenceTest {

    @Test
    @DisplayName("PeerPersistence: Lưu danh sách Peers vào tệp JSON và nạp lại chính xác")
    void testSaveAndLoadPeers(@TempDir Path tempDir) throws IOException {
        Path filePath = tempDir.resolve("peers-test.json");

        List<PeerRecord> records = List.of(
                new PeerRecord("node-1", "127.0.0.1", 8000, 1731800001000L),
                new PeerRecord("node-2", "192.168.1.10", 8001, 1731800002000L)
        );

        PeerPersistence.savePeers(filePath, records);
        assertTrue(Files.exists(filePath), "Tệp JSON phải được tạo ra");

        List<PeerRecord> loaded = PeerPersistence.loadPeers(filePath);
        assertEquals(2, loaded.size());
        assertEquals("node-1", loaded.get(0).nodeId());
        assertEquals("127.0.0.1", loaded.get(0).host());
        assertEquals(8000, loaded.get(0).port());
        assertEquals(1731800001000L, loaded.get(0).lastSeen());

        assertEquals("node-2", loaded.get(1).nodeId());
        assertEquals("192.168.1.10", loaded.get(1).host());
        assertEquals(8001, loaded.get(1).port());
    }

    @Test
    @DisplayName("PeerPersistence: Nạp tệp không tồn tại phải trả về danh sách rỗng an toàn")
    void testLoadNonExistentFile(@TempDir Path tempDir) {
        Path nonExistent = tempDir.resolve("does-not-exist.json");
        List<PeerRecord> loaded = PeerPersistence.loadPeers(nonExistent);
        assertNotNull(loaded);
        assertTrue(loaded.isEmpty());
    }

    @Test
    @DisplayName("PeerPersistence: Nạp tệp rỗng (0 bytes) phải trả về danh sách rỗng")
    void testLoadEmptyFile(@TempDir Path tempDir) throws IOException {
        Path emptyFile = tempDir.resolve("empty.json");
        Files.createFile(emptyFile);

        List<PeerRecord> loaded = PeerPersistence.loadPeers(emptyFile);
        assertNotNull(loaded);
        assertTrue(loaded.isEmpty());
    }

    @Test
    @DisplayName("PeerPersistence: Tệp JSON bị hỏng định dạng phải xử lý êm thấm không văng ngoại lệ")
    void testCorruptedFileGracefulHandling(@TempDir Path tempDir) throws IOException {
        Path corrupted = tempDir.resolve("corrupted.json");
        Files.writeString(corrupted, "{ this is not valid json @@@ }");

        List<PeerRecord> loaded = PeerPersistence.loadPeers(corrupted);
        assertNotNull(loaded);
        assertTrue(loaded.isEmpty());
    }

    @Test
    @DisplayName("PeerRecord: Kiểm tra thẩm định giá trị hợp lệ của cổng port")
    void testPeerRecordValidation() {
        assertThrows(IllegalArgumentException.class, () -> new PeerRecord("node", "127.0.0.1", 0, 1000L));
        assertThrows(IllegalArgumentException.class, () -> new PeerRecord("node", "127.0.0.1", 70000, 1000L));
        assertThrows(NullPointerException.class, () -> new PeerRecord(null, "127.0.0.1", 8000, 1000L));
        assertThrows(NullPointerException.class, () -> new PeerRecord("node", null, 8000, 1000L));
    }
}
