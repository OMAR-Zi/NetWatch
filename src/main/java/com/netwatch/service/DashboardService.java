package com.netwatch.service;

import com.netwatch.agent.MonitoringAgent;
import com.netwatch.model.AgentState;
import com.netwatch.model.AgentStatus;
import com.netwatch.server.MonitoringServer;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DashboardService implements AutoCloseable {
    public static final int UDP_PORT = 9091;
    public static final int TCP_PORT = 9090;

    private final MonitoringServer server;
    private final Map<String, MonitoringAgent> agents = new ConcurrentHashMap<>();

    public DashboardService() throws Exception {
        server = new MonitoringServer(UDP_PORT, TCP_PORT, 10_000);
        server.start();
    }

    public void startDemoAgents() throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        startAgent("agent-one", 9191, 35.0, 50.0);
        startAgent("agent-two", 9192, 72.0, 68.0);
        startAgent("agent-three", 9193, 88.0, 91.0);
    }

    public void startAgent(String id, int tcpPort, double cpuBase, double ramBase) throws Exception {
        MonitoringAgent agent = new MonitoringAgent(id, java.net.InetAddress.getLocalHost().getHostName(),
                InetAddress.getLoopbackAddress(), UDP_PORT, tcpPort, 2000, cpuBase, ramBase);
        agent.start();
        agents.put(id, agent);
    }

    public synchronized void stopAgent(String id) {
        MonitoringAgent agent = agents.get(id);
        if (agent != null) agent.stop();
    }

    public synchronized void restartAgent(String id) throws Exception {
        MonitoringAgent agent = agents.get(id);
        if (agent != null) agent.restart();
    }

    public boolean pingAgent(String id) {
        AgentState state = server.getAgent(id);
        return state != null && state.getStatus() != AgentStatus.OFFLINE;
    }

    public List<AgentState> getAgents() {
        return new ArrayList<>(server.snapshot());
    }

    public MonitoringServer getServer() {
        return server;
    }

    @Override
    public void close() {
        for (MonitoringAgent agent : agents.values()) agent.close();
        server.close();
    }
}
