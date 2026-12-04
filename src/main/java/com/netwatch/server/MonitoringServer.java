package com.netwatch.server;

import com.netwatch.model.AgentState;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public class MonitoringServer implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(MonitoringServer.class.getName());

    private final int udpPort;
    private final int tcpPort;
    private final long heartbeatTimeoutMillis;
    private final Map<String, AgentState> agents = new ConcurrentHashMap<>();

    private volatile boolean running;
    private DatagramSocket udpSocket;
    private ServerSocket tcpSocket;
    private final ExecutorService tcpExecutor = Executors.newCachedThreadPool();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(3);

    public MonitoringServer(int udpPort, int tcpPort, long heartbeatTimeoutMillis) {
        this.udpPort = udpPort;
        this.tcpPort = tcpPort;
        this.heartbeatTimeoutMillis = heartbeatTimeoutMillis;
    }

    public synchronized void start() throws IOException {
        if (running) return;
        running = true;
        udpSocket = new DatagramSocket(udpPort);
        tcpSocket = new ServerSocket(tcpPort);
        tcpSocket.setSoTimeout(1000);

        scheduler.execute(this::udpLoop);
        scheduler.execute(this::tcpLoop);
        scheduler.scheduleWithFixedDelay(this::detectOfflineAgents, 1, 1, TimeUnit.SECONDS);
        LOGGER.info(() -> "Server listening on UDP/" + udpPort + " and TCP/" + tcpPort);
    }

    private void udpLoop() {
        byte[] buffer = new byte[2048];
        while (running) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                udpSocket.receive(packet);
                String message = new String(packet.getData(), 0, packet.getLength(), "UTF-8").trim();
                processHeartbeat(message, packet.getAddress().getHostAddress());
            } catch (IOException exception) {
                if (running) LOGGER.log(Level.WARNING, "UDP receive failed", exception);
            }
        }
    }

    void processHeartbeat(String message, String ipAddress) {
        // Format: NETWATCH_HEARTBEAT|id|hostname|cpu|ram|availableMemoryMb|timestamp
        String[] fields = message.split("\\|", -1);
        if (fields.length != 7 || !"NETWATCH_HEARTBEAT".equals(fields[0])) {
            LOGGER.warning("Rejected malformed UDP message: " + message);
            return;
        }

        try {
            String id = validateToken(fields[1], "agent ID");
            String hostname = validateToken(fields[2], "hostname");
            double cpu = validatePercentage(fields[3], "CPU");
            double ram = validatePercentage(fields[4], "RAM");
            long availableMemory = Long.parseLong(fields[5]);
            long timestamp = Long.parseLong(fields[6]);
            if (availableMemory < 0) throw new IllegalArgumentException("available memory cannot be negative");

            AgentState agent = agents.computeIfAbsent(id, ignored -> new AgentState());
            agent.applyHeartbeat(id, hostname, ipAddress, cpu, ram, availableMemory, timestamp);
            LOGGER.fine(() -> "Heartbeat received from " + id);
        } catch (IllegalArgumentException exception) {
            LOGGER.warning("Rejected invalid UDP heartbeat: " + exception.getMessage());
        }
    }

    private void tcpLoop() {
        while (running) {
            try {
                Socket client = tcpSocket.accept();
                tcpExecutor.execute(() -> handleTcpClient(client));
            } catch (SocketTimeoutException ignored) {
                // Allows shutdown to stop the accept loop cleanly.
            } catch (IOException exception) {
                if (running) LOGGER.log(Level.WARNING, "TCP accept failed", exception);
            }
        }
    }

    private void handleTcpClient(Socket client) {
        try (client;
             BufferedReader input = new BufferedReader(new InputStreamReader(client.getInputStream(), "UTF-8"));
             PrintWriter output = new PrintWriter(client.getOutputStream(), true)) {

            client.setSoTimeout(5000);

            String command = input.readLine();
            if (command == null) return;
            String[] parts = command.trim().split("\\s+", 2);

            switch (parts[0].toUpperCase()) {
                case "LIST" -> output.println("NETWATCH_LIST " + snapshot().size());
                case "GET" -> {
                    if (parts.length != 2) {
                        output.println("ERROR GET requires an agent ID");
                        break;
                    }
                    AgentState agent = agents.get(parts[1]);
                    output.println(agent == null ? "ERROR unknown agent" : agent.toTcpDetailLine());
                }
                case "PING" -> output.println(parts.length == 2 && agents.containsKey(parts[1])
                        ? "PONG " + parts[1] : "ERROR unknown agent");
                default -> output.println("ERROR unknown command");
            }
        } catch (IOException exception) {
            LOGGER.log(Level.FINE, "TCP client connection ended", exception);
        }
    }

    private void detectOfflineAgents() {
        for (AgentState agent : agents.values()) {
            if (agent.isHeartbeatExpired(heartbeatTimeoutMillis)) {
                agent.markOffline();
                LOGGER.info(() -> "Agent marked OFFLINE: " + agent.getId());
            }
        }
    }

    public List<AgentState> snapshot() {
        List<AgentState> snapshot = new ArrayList<>(agents.values());
        Collections.sort(snapshot, (left, right) -> left.getId().compareTo(right.getId()));
        return snapshot;
    }

    public AgentState getAgent(String id) {
        return agents.get(id);
    }

    public int getUdpPort() { return udpPort; }
    public int getTcpPort() { return tcpPort; }

    private static String validateToken(String value, String name) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException(name + " is empty");
        if (trimmed.length() > 128) throw new IllegalArgumentException(name + " is too long");
        return trimmed;
    }

    private static double validatePercentage(String value, String name) {
        double parsed = Double.parseDouble(value);
        if (parsed < 0.0 || parsed > 100.0) {
            throw new IllegalArgumentException(name + " percentage is out of range");
        }
        return parsed;
    }

    @Override
    public synchronized void close() {
        running = false;
        if (udpSocket != null && !udpSocket.isClosed()) udpSocket.close();
        if (tcpSocket != null && !tcpSocket.isClosed()) {
            try { tcpSocket.close(); } catch (IOException ignored) { }
        }
        tcpExecutor.shutdownNow();
        scheduler.shutdownNow();
        LOGGER.info("Server stopped");
    }
}
