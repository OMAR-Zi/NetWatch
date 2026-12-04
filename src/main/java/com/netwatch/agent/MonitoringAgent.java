package com.netwatch.agent;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public class MonitoringAgent implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(MonitoringAgent.class.getName());

    private final String id;
    private final String hostname;
    private final InetAddress serverAddress;
    private final int udpServerPort;
    private final int tcpAgentPort;
    private final long heartbeatIntervalMillis;
    private final double cpuBase;
    private final double ramBase;

    private final Random random = new Random();
    private volatile boolean running;
    private volatile boolean stopped;
    private volatile double cpuUsage;
    private volatile double ramUsage;
    private volatile long availableMemoryMb;

    private DatagramSocket udpSocket;
    private ServerSocket tcpSocket;
    private ScheduledExecutorService scheduler;

    public MonitoringAgent(String id, String hostname, InetAddress serverAddress, int udpServerPort,
                           int tcpAgentPort, long heartbeatIntervalMillis,
                           double cpuBase, double ramBase) {
        this.id = id;
        this.hostname = hostname;
        this.serverAddress = serverAddress;
        this.udpServerPort = udpServerPort;
        this.tcpAgentPort = tcpAgentPort;
        this.heartbeatIntervalMillis = heartbeatIntervalMillis;
        this.cpuBase = cpuBase;
        this.ramBase = ramBase;
    }

    public synchronized void start() throws IOException {
        if (running) return;
        udpSocket = new DatagramSocket();
        tcpSocket = tcpAgentPort > 0 ? new ServerSocket(tcpAgentPort) : null;
        if (tcpSocket != null) {
            tcpSocket.setSoTimeout(1000);
            Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "netwatch-agent-tcp-" + id);
                thread.setDaemon(true);
                return thread;
            }).execute(this::tcpLoop);
        }

        running = true;
        stopped = false;
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "netwatch-agent-heartbeat-" + id);
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::sendHeartbeat, 0, heartbeatIntervalMillis, TimeUnit.MILLISECONDS);
        LOGGER.info(() -> "Agent started: " + id + " (TCP " + tcpAgentPort + ")");
    }

    public synchronized void stop() {
        stopped = true;
        running = false;
        if (scheduler != null) scheduler.shutdownNow();
        if (udpSocket != null && !udpSocket.isClosed()) udpSocket.close();
        if (tcpSocket != null && !tcpSocket.isClosed()) {
            try { tcpSocket.close(); } catch (IOException ignored) { }
        }
        LOGGER.info(() -> "Agent stopped: " + id);
    }

    public synchronized void restart() throws IOException {
        stop();
        start();
    }

    private void sendHeartbeat() {
        if (!running || stopped) return;
        cpuUsage = simulatedMetric(cpuBase, 12.0, 1.0, 99.0);
        ramUsage = simulatedMetric(ramBase, 7.0, 5.0, 99.0);
        availableMemoryMb = Math.max(256, Math.round(16384 * (1.0 - ramUsage / 100.0)));

        String message = String.join("|", "NETWATCH_HEARTBEAT", id, hostname,
                String.format(java.util.Locale.ROOT, "%.2f", cpuUsage),
                String.format(java.util.Locale.ROOT, "%.2f", ramUsage),
                Long.toString(availableMemoryMb),
                Long.toString(System.currentTimeMillis()));

        try {
            byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
            DatagramPacket packet = new DatagramPacket(bytes, bytes.length, serverAddress, udpServerPort);
            udpSocket.send(packet);
        } catch (IOException exception) {
            LOGGER.warning("UDP heartbeat failed: " + exception.getMessage());
        }
    }

    private double simulatedMetric(double base, double deviation, double minimum, double maximum) {
        double value = base + (random.nextGaussian() * deviation);
        return Math.max(minimum, Math.min(maximum, value));
    }

    private void tcpLoop() {
        while (running) {
            try {
                Socket client = tcpSocket.accept();
                handleTcpClient(client);
            } catch (SocketTimeoutException ignored) {
            } catch (IOException exception) {
                if (running) LOGGER.warning("Agent TCP listener failed: " + exception.getMessage());
            }
        }
    }

    private void handleTcpClient(Socket client) {
        try (client;
             BufferedReader input = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter output = new PrintWriter(client.getOutputStream(), true)) {
            client.setSoTimeout(3000);
            String command = input.readLine();
            if (command == null) return;

            switch (command.trim().toUpperCase()) {
                case "PING" -> output.println("PONG " + id);
                case "STATUS" -> output.println("AGENT_STATUS|" + id + "|" + hostname + "|" +
                        String.format(java.util.Locale.ROOT, "%.2f", cpuUsage) + "|" +
                        String.format(java.util.Locale.ROOT, "%.2f", ramUsage) + "|" +
                        availableMemoryMb + "|" + (stopped ? "STOPPED" : "RUNNING"));
                case "STOP" -> {
                    output.println("STOPPING " + id);
                    stop();
                }
                default -> output.println("ERROR unknown command");
            }
        } catch (IOException exception) {
            LOGGER.warning("Agent TCP client failed: " + exception.getMessage());
        }
    }

    public String getId() { return id; }
    public boolean isRunning() { return running && !stopped; }

    @Override
    public void close() {
        stop();
    }
}
