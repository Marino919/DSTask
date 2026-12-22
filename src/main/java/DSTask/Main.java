package DSTask;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        SocketChannel serverChannel;
        SelectionKey serverChannelKey;
        Selector selector;
        Scanner scanner;
        NetKit netKit;
        boolean loggedIn = false;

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
            netKit = new NetKit(serverChannel, selector);
            serverChannelKey = serverChannel.register(selector, SelectionKey.OP_READ);
            serverChannelKey.attach(netKit);

            System.out.print("DONE\n");
        } catch(IOException e) {
            throw new Error("Unable to connect to server");
        }

        scanner = new Scanner(System.in);

        System.out.println("Connection established!");

        //Log in
        while (!loggedIn) {
            String command;
            try {
                command = scanner.nextLine();
                loggedIn = netKit.logIn(command);
            } catch (NoSuchElementException e) {
                continue;
            } catch (InvalidRequestException e) {
                System.out.println("Invalid login attempt: " + e.getMessage() );
            }
        }

        //Only commands now
        while (true) {
            String request;
            try {
                request = scanner.nextLine();
                netKit.sendClientRequest(request);
            } catch (NoSuchElementException e) {
                continue;
            }


        }
    }
}