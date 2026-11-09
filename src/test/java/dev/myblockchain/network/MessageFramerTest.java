package dev.myblockchain.network;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class MessageFramerTest {

    @Test
    @DisplayName("Framing: Ghi và đọc lại thành công 1 bản tin trọn vẹn (Round-trip)")
    void testWriteAndReadSingleMessage() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Message originalMsg = new Message(MessageType.HELLO, "node-127.0.0.1:8000", "{\"height\":10}");

        MessageFramer.writeMessage(out, originalMsg);

        byte[] networkBytes = out.toByteArray();
        assertTrue(networkBytes.length > 4, "Gói tin trên dây phải gồm 4 byte length + JSON payload");

        ByteArrayInputStream in = new ByteArrayInputStream(networkBytes);
        Message deserializedMsg = MessageFramer.readMessage(in);

        assertNotNull(deserializedMsg);
        assertEquals(MessageType.HELLO, deserializedMsg.getType());
        assertEquals("node-127.0.0.1:8000", deserializedMsg.getSenderId());
        assertEquals("{\"height\":10}", deserializedMsg.getPayload());
        assertEquals(originalMsg.getTimestamp(), deserializedMsg.getTimestamp());
    }

    @Test
    @DisplayName("Chống dính gói (Packet Sticking): Ghi liên tiếp nhiều tin trên cùng stream và đọc ra chính xác")
    void testConsecutiveMessagesOnSameStream() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        Message msg1 = new Message(MessageType.PING, "node-A", "ping_payload");
        Message msg2 = new Message(MessageType.PONG, "node-B", "pong_payload");
        Message msg3 = new Message(MessageType.GET_PEERS, "node-A", "");

        // Ghi liền tù tì 3 tin nhắn vào cùng 1 stream TCP
        MessageFramer.writeMessage(out, msg1);
        MessageFramer.writeMessage(out, msg2);
        MessageFramer.writeMessage(out, msg3);

        // Phía nhận đọc lần lượt từng tin
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());

        Message received1 = MessageFramer.readMessage(in);
        assertNotNull(received1);
        assertEquals(MessageType.PING, received1.getType());
        assertEquals("node-A", received1.getSenderId());

        Message received2 = MessageFramer.readMessage(in);
        assertNotNull(received2);
        assertEquals(MessageType.PONG, received2.getType());
        assertEquals("node-B", received2.getSenderId());

        Message received3 = MessageFramer.readMessage(in);
        assertNotNull(received3);
        assertEquals(MessageType.GET_PEERS, received3.getType());
        assertEquals("node-A", received3.getSenderId());

        // Đọc tiếp khi stream đã cạn -> trả về null (EOF)
        Message received4 = MessageFramer.readMessage(in);
        assertNull(received4, "Hết stream phải trả về null êm dịu");
    }

    @Test
    @DisplayName("Xử lý êm dịu khi stream rỗng (Graceful EOF)")
    void testReadFromEmptyStreamReturnsNull() throws IOException {
        ByteArrayInputStream in = new ByteArrayInputStream(new byte[0]);
        Message msg = MessageFramer.readMessage(in);
        assertNull(msg, "Stream rỗng phải trả về null");
    }

    @Test
    @DisplayName("Kiểm tra tham số đầu vào (Guard Clauses)")
    void testInvalidInputsThrowException() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayInputStream in = new ByteArrayInputStream(new byte[0]);
        Message msg = new Message(MessageType.HELLO, "node-A", "");

        assertThrows(IllegalArgumentException.class, () -> MessageFramer.writeMessage(null, msg));
        assertThrows(IllegalArgumentException.class, () -> MessageFramer.writeMessage(out, null));
        assertThrows(IllegalArgumentException.class, () -> MessageFramer.readMessage(null));
    }

    @Test
    @DisplayName("Bảo vệ chống DoS/OOM: Gói tin khai báo kích thước vượt quá trần MAX_FRAME_SIZE phải bị từ chối")
    void testFrameExceedingMaxLimitThrowsException() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream dataOut = new DataOutputStream(out);

        // Kẻ tấn công cố tình gửi 4 byte length giả mạo là 10 MB (> 8 MB)
        int illegalLength = 10 * 1024 * 1024;
        dataOut.writeInt(illegalLength);
        dataOut.flush();

        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        assertThrows(IOException.class, () -> MessageFramer.readMessage(in),
                "Frame vượt quá 8MB phải ném ngoại lệ IOException");
    }
}