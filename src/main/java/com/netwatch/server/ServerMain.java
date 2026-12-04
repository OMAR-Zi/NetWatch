package com.netwatch.server;

public class ServerMain {
    public static void main(String[] args) throws Exception {
        int udpPort = args.length > 0 ? Integer.parseInt(args[0]) : 9091;
        int tcpPort = args.length > 1 ? Integer.parseInt(args[1]) : 9090;
        long timeoutSeconds = args.length > 2 ? Long.parseLong(args[2]) : 10;

        MonitoringServer server = new MonitoringServer(udpPort, tcpPort, timeoutSeconds * 1000);
        server.start();

        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
        System.out.println("NetWatch server started: UDP " + udpPort + ", TCP " + tcpPort);
        System.out.println("Press Ctrl+C to stop.");

        Thread.currentThread().join();
    }
}
