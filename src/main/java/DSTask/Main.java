package DSTask;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.Set;

public class Main {
    public static void main(String[] args) {
        SocketChannel serverChannel;
        SelectionKey serverChannelKey;
        Selector selector;
        Scanner scanner;

        try {
            System.out.print("Getting selector...");
            selector = Selector.open();
            System.out.print("DONE\n");
        } catch (IOException e) {
            throw new Error("Unable to get selector");
        }

        try {
            System.out.print("Getting server channel... ");

            serverChannel = SocketChannel.open();
            serverChannel.setOption(StandardSocketOptions.SO_REUSEADDR, true);
            serverChannel.connect(new InetSocketAddress("localhost", 4000));
            serverChannel.configureBlocking(false);
            NetKit netKit = new NetKit(serverChannel);
            serverChannelKey = serverChannel.register(selector, SelectionKey.OP_READ);
            serverChannelKey.attach(netKit);

            System.out.print("DONE\n");
        } catch(IOException e) {
            throw new Error("Unable to connect to server");
        }

        scanner = new Scanner(System.in);

        System.out.println("Connection established!");

        NetKit netKit = (NetKit) serverChannelKey.attachment();

        while (true) {
            String command;
            try {
                command = scanner.nextLine();
            } catch (NoSuchElementException e) {
                continue;
            }

            netKit = (NetKit) serverChannelKey.attachment();

            try {
                netKit.sendCommand(command);
            } catch (IOException e) {
                throw new Error(e.getMessage());
            }

            if (!command.contains("LOGIN")) { //LOGIN produces no response yet
                try {
                    selector.select();
                } catch (IOException e) {
                    throw new Error("Selector failed");
                }

                Set<SelectionKey> keys = selector.selectedKeys();
                netKit = (NetKit) serverChannelKey.attachment();
                if (!keys.isEmpty() && serverChannelKey.isReadable()) {
                    String response;
                    try {
                        response = netKit.loadResponse();
                    } catch (IOException e) {
                        throw new Error(e.getMessage());
                    }
                    System.out.print("response -> " + response);

                }
            }
        }
    }
}