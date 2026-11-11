package dev.myblockchain.network.transport;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;


public class MessageFramer {
    private static final int MAX_FRAME_SIZE = 8 * 1024 * 1024;

    private MessageFramer(){}

    /**
     * Writes a framed message to the provided OutputStream.
     * The message is framed with a 4-byte length prefix.
     * format: [length (4 bytes)][message (JSON)]
     * @param out the OutputStream to write the framed message to
     * @param data the byte array containing the message data
     * @throws IOException 
     */
    public static void writeFrame(OutputStream out, byte[] data) throws IOException {
        if (out == null || data == null) {
            throw new IllegalArgumentException("OutputStream and data cannot be null");
        }
        if (data.length > MAX_FRAME_SIZE) {
            throw new IllegalArgumentException("Message size exceeds maximum frame size of " + MAX_FRAME_SIZE + " bytes");
        }
        DataOutputStream dataOut = (out instanceof DataOutputStream) ? (DataOutputStream) out 
            : new DataOutputStream(out);
        
        dataOut.writeInt(data.length); // Write the length prefix
        dataOut.write(data); // Write the data
        dataOut.flush(); // Ensure all data is sent out immediately on the stream
    }

    /**
     * Reads a framed message from the provided InputStream and deserializes it to a Message object.
     * The message is expected to be in the format: [length (4 bytes)][message (JSON)]
     * @param in the InputStream to read the framed message from
     * @return the deserialized Message object, or null if the end of stream is reached
     * @throws IOException 
     */
    public static byte[] readFrame(InputStream in) throws IOException {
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
        byte[] frameData = new byte[length];
        dataIn.readFully(frameData); // Read the framed data
        return frameData;
    }
}
