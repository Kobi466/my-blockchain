package dev.myblockchain.network;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.ObjectMapper;

public class MessageFramer {
    private static final int MAX_FRAME_SIZE = 8 * 1024 * 1024;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MessageFramer(){}

    /**
     * Serializes a Message object to JSON and writes it to the provided OutputStream.
     * The message is framed with a 4-byte length prefix.
     * format: [length (4 bytes)][message (JSON)]
     * @param out the OutputStream to write the framed message to
     * @param message the Message object to serialize and send
     * @throws IOException 
     */
    public static void writeMessage(OutputStream out, Message message) throws IOException {
        if (out == null || message == null) {
            throw new IllegalArgumentException("OutputStream and Message cannot be null");
        }
        byte[] jsonBytes = MAPPER.writeValueAsString(message).getBytes(StandardCharsets.UTF_8);
        if (jsonBytes.length > MAX_FRAME_SIZE) {
            throw new IllegalArgumentException("Message size exceeds maximum frame size of " + MAX_FRAME_SIZE + " bytes");
        }
        DataOutputStream dataOut = (out instanceof DataOutputStream) ? (DataOutputStream) out 
            : new DataOutputStream(out);
        
        dataOut.writeInt(jsonBytes.length); // Write the length prefix
        dataOut.write(jsonBytes); // Write the JSON message
        dataOut.flush(); // Ensure all data is sent out immediately on the stream
    }

    /**
     * Reads a framed message from the provided InputStream and deserializes it to a Message object.
     * The message is expected to be in the format: [length (4 bytes)][message (JSON)]
     * @param in the InputStream to read the framed message from
     * @return the deserialized Message object, or null if the end of stream is reached
     * @throws IOException 
     */
    public static Message readMessage(InputStream in) throws IOException {
        if (in == null) {
            throw new IllegalArgumentException("InputStream cannot be null");
        }
        DataInputStream dataIn = (in instanceof DataInputStream) ? (DataInputStream) in 
            : new DataInputStream(in);
        
        int length;
        try {
            length = dataIn.readInt(); // Read the length prefix
        } catch (IOException e) {
            return null; // End of stream reached, no more messages
        }
        if (length < 0 || length > MAX_FRAME_SIZE) {
            throw new IOException("Invalid message length: " + length);
        }
        byte[] jsonBytes = new byte[length];
        dataIn.readFully(jsonBytes); // Read the JSON message
        return MAPPER.readValue(jsonBytes, Message.class); // Deserialize to Message object
    }
}
