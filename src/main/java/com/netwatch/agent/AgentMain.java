package com.netwatch.agent;

import java.net.InetAddress;

public class AgentMain {
    public static void main(String[] args) throws Exception {
        String id = args.length > 0 ? args[0] : "agent-" + System.currentTimeMillis();
        String hostname = java.net.InetAddress.getLocalHost().getHostName();
        InetAddress serverAddress = InetAddress.getByName(args.length > 1 ? args[1] : "127.0.0.1");
        int udpPort = args.length > 2 ? Integer.parseInt(args[2]) : 9091;
        int tcpPort = args.length > 3 ? Integer.parseInt(args[3]) : 0;
        long interval = args.length > 4 ? Long.parseLong(args[4]) : 2000;
        double cpuBase = args.length > 5 ? Double.parseDouble(args[5]) : 35.0;
        double ramBase = args.length > 6 ? Double.parseDouble(args[6]) : 50.0;

        MonitoringAgent agent = new MonitoringAgent(id, hostname, serverAddress, udpPort,
                tcpPort, interval, cpuBase, ramBase);
        agent.start();

        Runtime.getRuntime().addShutdownHook(new Thread(agent::close));
        System.out.println("Monitoring agent started: " + id);
        System.out.println("UDP server: " + serverAddress.getHostAddress() + ":" + udpPort);
        if (tcpPort > 0) System.out.println("Agent TCP command port: " + tcpPort);
        System.out.println("Press Ctrl+C to stop.");
        Thread.currentThread().join();
    }
}
