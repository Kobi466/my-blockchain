package dev.myblockchain.network;

import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class MessageSerializerTest {

    @Test
    @DisplayName("Message Serialization: Tuần tự hóa JSON hai chiều trọn vẹn")
    void testMessageRoundTrip() throws IOException {
        String reqId = Message.generateRequestId();
        Message originalMsg = new Message(MessageType.HANDSHAKE, reqId, "{\"nodeId\":\"node-1\",\"height\":5}");

        byte[] serializedBytes = MessageSerializer.serialize(originalMsg);
        assertTrue(serializedBytes.length > 0);

        Message deserializedMsg = MessageSerializer.deserialize(serializedBytes);

        assertNotNull(deserializedMsg);
        assertEquals(Message.DEFAULT_VERSION, deserializedMsg.getVersion());
        assertEquals(MessageType.HANDSHAKE, deserializedMsg.getType());
        assertEquals(reqId, deserializedMsg.getRequestId());
        assertEquals("{\"nodeId\":\"node-1\",\"height\":5}", deserializedMsg.getPayload());
    }

    @Test
    @DisplayName("Payload Helper: Chuyển đổi payload object sang JSON string và ngược lại")
    void testPayloadSerialization() throws IOException {
        TestDummyPayload dummy = new TestDummyPayload("Alice", 100);

        String json = MessageSerializer.serializePayload(dummy);
        assertTrue(json.contains("Alice"));
        assertTrue(json.contains("100"));

        TestDummyPayload restored = MessageSerializer.deserializePayload(json, TestDummyPayload.class);
        assertEquals("Alice", restored.name());
        assertEquals(100, restored.balance());
    }

    @Test
    @DisplayName("Kiểm tra tham số không hợp lệ trong Serialization")
    void testInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () -> MessageSerializer.serialize(null));
        assertThrows(IllegalArgumentException.class, () -> MessageSerializer.deserialize(null));
        assertThrows(IllegalArgumentException.class, () -> MessageSerializer.deserialize(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> MessageSerializer.deserializePayload(null, TestDummyPayload.class));
        assertThrows(IllegalArgumentException.class, () -> MessageSerializer.deserializePayload("   ", TestDummyPayload.class));
    }

    // Record dummy phục vụ test payload helper
    private record TestDummyPayload(String name, int balance) {}
}