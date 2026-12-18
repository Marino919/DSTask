package DSTask;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public class NetKit {
    private final ByteBufferPair bufferPair;
    private final SocketChannel serverChannel;
    private final Selector selector;

    public ByteBufferPair getBufferPair() {
        return bufferPair;
    }
    public SocketChannel getServerChannel() {
        return serverChannel;
    }
    public NetKit(SocketChannel serverChannel, Selector selector) {
        this.bufferPair = new ByteBufferPair();
        this.serverChannel = serverChannel;
        this.selector = selector;
    }

    public void sendCommand(String command) throws IOException {
        if (command == null) return;
        if (!command.contains("\n")) {
            command = command + "\n";
        }
        ByteBuffer outBuf = bufferPair.getOutgoingBuffer();
        outBuf.clear();
        outBuf.put(command.getBytes(StandardCharsets.UTF_8));
        outBuf.flip();
        int zeroCount = 0;

        while (outBuf.hasRemaining() && zeroCount < 3) {
            int bytesWritten = serverChannel.write(outBuf);
            if (bytesWritten == 0) {
                zeroCount++;
            }
        }
        outBuf.clear();
    }

    public String loadResponse() throws IOException{
        ByteBuffer inBuf = bufferPair.getIncomingBuffer();
        String loadedString = null;
        int zeroCount = 0;

        while (zeroCount < 3) {
            int bytesRead = serverChannel.read(inBuf);
            if (bytesRead == -1) {
                throw new IOException("Server Disconnected!");
            }
            if (bytesRead == 0) {
                zeroCount++;
            }
        }

        byte[] buf = inBuf.array();
        int endPos = -1;

        for (int i = 0; i < inBuf.position(); i++) {
            if (buf[i] == '\n') {
                endPos = i+1;
                break;
            }
        }

        if (endPos == -1 && inBuf.position() == inBuf.capacity()) {
            throw new Error("Server sending no \n");
        }

        loadedString =  new String(buf, 0, endPos);

        inBuf.flip();
        inBuf.position(endPos);
        inBuf.compact();

        return loadedString;

    }

    public String sendAndAwait(String string) {

        try {
            sendCommand(string);

            while (true) {
                selector.select();
                Set<SelectionKey> keys = selector.selectedKeys();
                SelectionKey key = keys.iterator().next();
                if (!keys.isEmpty() && key.isReadable()) {
                    String response;
                    response = loadResponse();
                    return response;
                }
            }
        } catch (IOException e) {
            return null;
        }

    }

    public boolean logIn(String command) throws IOException {
        if (!(command.contains("LOGIN") || command.contains("REGISTER"))) return false;

        sendCommand(command);
        selector.select();

        Set<SelectionKey> keys = selector.selectedKeys();
        SelectionKey key = keys.iterator().next();
        if (!keys.isEmpty() && key.isReadable()) {
            String response;
            response = loadResponse();

            if (response.contains("Login successfully")) {
                System.out.print("response -> " + response);
                return true;
            } else {
                System.out.print("response -> " + response);
                return false;
            }

        } else {
            return false;
        }

    }
}
