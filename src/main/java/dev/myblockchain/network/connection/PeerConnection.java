package dev.myblockchain.network.connection;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.payload.HandshakePayload;
import dev.myblockchain.network.protocol.MessageDispatcher;
import dev.myblockchain.network.transport.MessageFramer;

public class PeerConnection implements AutoCloseable {

    private final Socket socket;
    private final OutputStream out;
    private final InputStream in;
    private final MessageDispatcher dispatcher;

    private volatile ConnectionState state;
    private volatile HandshakePayload remotePeerInfo;
    private volatile long lastSeen = System.currentTimeMillis();

    private AtomicBoolean running = new AtomicBoolean(false);
    private Thread listenerThread;
    private Runnable onDisconnectCallback; 

    public PeerConnection(Socket socket, MessageDispatcher dispatcher) throws IOException {
        this.socket = Objects.requireNonNull(socket, "Socket cannot be null");
        this.dispatcher = Objects.requireNonNull(dispatcher, "MessageDispatcher cannot be null");
        this.out = socket.getOutputStream();
        this.in = socket.getInputStream();
        this.state = ConnectionState.CONNECTED;
    }

    public synchronized void send(Message message) throws IOException{
        if (state == ConnectionState.DISCONNECTED || this.socket.isClosed()) {
            throw new IllegalStateException("Cannot send message: connection is disconnected");
        }
        byte[] serializedMessage = MessageSerializer.serialize(message);
        MessageFramer.writeFrame(this.out, serializedMessage);
    }

    public synchronized void startListening(Runnable onDisconnect) {
        if (this.running.getAndSet(true)){
            return; // Already running
        }
        this.onDisconnectCallback = onDisconnect;
        this.listenerThread = new Thread(this::listenLoop, "peer-listener-"+this.getRemoteAddress());
        this.listenerThread.setDaemon(true); // Optional: make it a daemon thread
        this.listenerThread.start();
    }

    private void listenLoop() {
        try {
            while(this.running.get() && !this.socket.isClosed()) {
                byte[] frameData = MessageFramer.readFrame(this.in);
                if (frameData == null) {
                    break; // End of stream reached
                }
                this.lastSeen = System.currentTimeMillis();
                try {
                    Message message = MessageSerializer.deserialize(frameData);
                    // Dispatch the message to the appropriate handler
                    dispatcher.dispatch(this, message);
                } catch (Exception e) {
                    System.err.println("Dropping malformed message from " + getRemoteAddress() + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            // Handle exception, possibly log it
            if (this.running.get()){
                System.out.println("Connection dropped with " + getRemoteAddress() + ": " + e.getMessage());
            }
        } finally {
            this.close();
            if (this.onDisconnectCallback != null) {
                this.onDisconnectCallback.run();
            }
        }
    }

    public String getRemoteAddress() {
        return socket.getInetAddress() != null ? 
            socket.getInetAddress().getHostAddress() + ":" + socket.getPort() : "Unknown";
    }

    public String getRemoteHost() {
        return (socket != null && socket.getInetAddress() != null) ?
                socket.getInetAddress().getHostAddress() : "127.0.0.1";
    }

    public int getRemotePort() {
        return (socket != null) ? socket.getPort() : 0;
    }


    @Override
    public synchronized void close(){
        this.running.set(false);
        if (this.state == ConnectionState.DISCONNECTED && (socket == null || socket.isClosed())) {
            return;
        }
        this.state = ConnectionState.CLOSING;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            // Log or handle the exception
        } finally {
            this.state = ConnectionState.DISCONNECTED;
        }
    }

    public boolean isConnected() {
        return this.state != ConnectionState.DISCONNECTED && !this.socket.isClosed() && this.socket.isConnected();
    }

    public HandshakePayload getRemotePeerInfo() {
        return remotePeerInfo;
    }

    public void setRemotePeerInfo(HandshakePayload remotePeerInfo) {
        this.remotePeerInfo = remotePeerInfo;
    }

    public ConnectionState getState() {
        return state;
    }

    public void setState(ConnectionState state) {
        this.state = state;
    }

    public long getLastSeen(){
        return lastSeen;
    }

    public void touch(){
        this.lastSeen = System.currentTimeMillis();
    }

    public String getHost(){
        return socket.getInetAddress()!=null ? socket.getInetAddress().getHostAddress() : "127.0.0.1";
    }
}