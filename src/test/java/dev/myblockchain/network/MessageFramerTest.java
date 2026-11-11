package dev.myblockchain.network;

import dev.myblockchain.network.transport.MessageFramer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class MessageFramerTest {

    @Test
    @DisplayName("Transport: Ghi và đọc lại thành công 1 frame byte thuần (Round-trip)")
    void testWriteAndReadSingleFrame() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] payload = "Hello Blockchain Network!".getBytes(StandardCharsets.UTF_8);

        MessageFramer.writeFrame(out, payload);

        byte[] networkBytes = out.toByteArray();
        assertEquals(4 + payload.length, networkBytes.length, "Gói tin phải gồm 4 byte length prefix + payload bytes");

        ByteArrayInputStream in = new ByteArrayInputStream(networkBytes);
        byte[] receivedBytes = MessageFramer.readFrame(in);

        assertNotNull(receivedBytes);
        assertArrayEquals(payload, receivedBytes);
    }

    @Test
    @DisplayName("Chống dính gói (Packet Sticking): Ghi liên tiếp nhiều frame byte và bóc tách chính xác")
    void testConsecutiveFramesOnSameStream() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        byte[] frame1 = "Frame 1 Data".getBytes(StandardCharsets.UTF_8);
        byte[] frame2 = "Frame 2 Data".getBytes(StandardCharsets.UTF_8);
        byte[] frame3 = "Frame 3 Data".getBytes(StandardCharsets.UTF_8);

        // Ghi liền tù tì 3 frames vào cùng 1 stream TCP
        MessageFramer.writeFrame(out, frame1);
        MessageFramer.writeFrame(out, frame2);
        MessageFramer.writeFrame(out, frame3);

        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());

        assertArrayEquals(frame1, MessageFramer.readFrame(in));
        assertArrayEquals(frame2, MessageFramer.readFrame(in));
        assertArrayEquals(frame3, MessageFramer.readFrame(in));

        // Hết stream phải trả về null êm dịu (Graceful EOF)
        assertNull(MessageFramer.readFrame(in));
    }

    @Test
    @DisplayName("Xử lý êm dịu khi stream rỗng (Graceful EOF)")
    void testReadFromEmptyStreamReturnsNull() throws IOException {
        ByteArrayInputStream in = new ByteArrayInputStream(new byte[0]);
        assertNull(MessageFramer.readFrame(in));
    }

    @Test
    @DisplayName("Kiểm tra tham số đầu vào (Guard Clauses)")
    void testInvalidInputsThrowException() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayInputStream in = new ByteArrayInputStream(new byte[0]);

        assertThrows(IllegalArgumentException.class, () -> MessageFramer.writeFrame(null, new byte[10]));
        assertThrows(IllegalArgumentException.class, () -> MessageFramer.writeFrame(out, null));
        assertThrows(IllegalArgumentException.class, () -> MessageFramer.readFrame(null));
    }

    @Test
    @DisplayName("Bảo vệ chống DoS/OOM: Khung tin khai báo length > 8MB phải ném ngoại lệ")
    void testFrameExceedingMaxLimitThrowsException() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream dataOut = new DataOutputStream(out);

        // Giả lập kẻ tấn công gửi length 10MB
        int illegalLength = 10 * 1024 * 1024;
        dataOut.writeInt(illegalLength);
        dataOut.flush();

        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        assertThrows(IOException.class, () -> MessageFramer.readFrame(in));
    }
}