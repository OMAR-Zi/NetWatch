package com.netwatch.model;

import java.time.Instant;

public class AgentState {
    private volatile String id;
    private volatile String hostname;
    private volatile String ipAddress;
    private volatile double cpuUsage;
    private volatile double ramUsage;
    private volatile long availableMemoryMb;
    private volatile long timestamp;
    private volatile long lastHeartbeat;
    private volatile AgentStatus status;

    public AgentState() {
        this.status = AgentStatus.ONLINE;
    }

    public synchronized void applyHeartbeat(String id, String hostname, String ipAddress,
                                             double cpuUsage, double ramUsage,
                                             long availableMemoryMb, long timestamp) {
        this.id = id;
        this.hostname = hostname;
        this.ipAddress = ipAddress;
        this.cpuUsage = cpuUsage;
        this.ramUsage = ramUsage;
        this.availableMemoryMb = availableMemoryMb;
        this.timestamp = timestamp;
        this.lastHeartbeat = System.currentTimeMillis();
        this.status = cpuUsage >= 80.0 || ramUsage >= 85.0
                ? AgentStatus.WARNING : AgentStatus.ONLINE;
    }

    public synchronized void markOffline() {
        status = AgentStatus.OFFLINE;
    }

    public synchronized boolean isHeartbeatExpired(long timeoutMillis) {
        return status != AgentStatus.OFFLINE
                && System.currentTimeMillis() - lastHeartbeat > timeoutMillis;
    }

    public synchronized String toTcpDetailLine() {
        return String.join("|", "NETWATCH_DETAIL", safe(id), safe(hostname), safe(ipAddress),
                format(cpuUsage), format(ramUsage), Long.toString(availableMemoryMb),
                Long.toString(timestamp), Long.toString(lastHeartbeat), status.name());
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String format(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    public String getId() { return id; }
    public String getHostname() { return hostname; }
    public String getIpAddress() { return ipAddress; }
    public double getCpuUsage() { return cpuUsage; }
    public double getRamUsage() { return ramUsage; }
    public long getAvailableMemoryMb() { return availableMemoryMb; }
    public long getTimestamp() { return timestamp; }
    public long getLastHeartbeat() { return lastHeartbeat; }
    public AgentStatus getStatus() { return status; }

    @Override
    public synchronized String toString() {
        return safe(id) + " | " + safe(hostname) + " | " + status;
    }
}
