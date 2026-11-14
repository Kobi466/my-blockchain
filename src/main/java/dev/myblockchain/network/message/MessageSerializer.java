package dev.myblockchain.network.message;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;


public class MessageSerializer {
    private static final ObjectMapper MAPPER = new ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private MessageSerializer() {}

    public static byte[] serialize(Message message) throws IOException {
        if (message == null) {
            throw new IllegalArgumentException("Message cannot be null");
        }
        try {
            return MAPPER.writeValueAsBytes(message);
        } catch (JsonProcessingException e) {
            throw new IOException("Failed to serialize Message to JSON bytes", e);
        }
    }

    public static Message deserialize(byte[] data) throws IOException {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("Byte data cannot be null or empty");
        }
        return MAPPER.readValue(data, Message.class);
    }

    public static <T> String serializePayload(T payloadObj) throws IOException {
        if (payloadObj == null) {
            return "";
        }
        return MAPPER.writeValueAsString(payloadObj);
    }

    public static <T> T deserializePayload(String payloadJson, Class<T> clazz) throws IOException {
        if (payloadJson == null || payloadJson.trim().isEmpty()) {
            throw new IllegalArgumentException("Payload JSON cannot be null or empty");
        }
        return MAPPER.readValue(payloadJson, clazz);
    }
}