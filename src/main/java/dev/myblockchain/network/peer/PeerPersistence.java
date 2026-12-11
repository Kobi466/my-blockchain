package dev.myblockchain.network.peer;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Tiện ích đọc và ghi danh bạ P2P Peers bền vững vào tệp peers.json.
 */
public class PeerPersistence {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .enable(SerializationFeature.INDENT_OUTPUT);

    private PeerPersistence() {}

    /**
     * Lưu danh sách các PeerRecord vào tệp tin chỉ định bằng cơ chế ghi nguyên tử (atomic write)
     * để tránh hỏng file JSON nếu tiến trình bị dừng đột ngột giữa chừng.
     */
    public static void savePeers(Path filePath, Collection<PeerRecord> peers) throws IOException {
        if (filePath == null || peers == null) {
            return;
        }
        Path parent = filePath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tmpFile = filePath.resolveSibling(filePath.getFileName().toString() + ".tmp");
        try {
            MAPPER.writeValue(tmpFile.toFile(), peers);
            try {
                Files.move(tmpFile, filePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmpFile, filePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmpFile);
        }
    }

    /**
     * Nạp danh sách PeerRecord từ tệp tin chỉ định.
     * Trả về danh sách rỗng nếu tệp không tồn tại hoặc rỗng.
     */
    public static List<PeerRecord> loadPeers(Path filePath) {
        if (filePath == null || !Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            return Collections.emptyList();
        }
        try {
            if (Files.size(filePath) == 0) {
                return Collections.emptyList();
            }
            return MAPPER.readValue(filePath.toFile(), new TypeReference<List<PeerRecord>>() {});
        } catch (Exception e) {
            System.err.println("Cảnh báo: Không thể nạp peers từ tệp " + filePath + ": " + e.getMessage());
            return Collections.emptyList();
        }
    }
}
