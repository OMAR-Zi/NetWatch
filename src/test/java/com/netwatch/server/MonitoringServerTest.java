package com.netwatch.server;

import com.netwatch.model.AgentState;
import com.netwatch.model.AgentStatus;
import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitoringServerTest {
    @Test
    void receivesUdpHeartbeatAndRespondsToTcp() throws Exception {
        try (MonitoringServer server = new MonitoringServer(19091, 19090, 5000)) {
            server.start();

            String heartbeat = "NETWATCH_HEARTBEAT|agent-test|test-host|42.5|55.0|2048|" + System.currentTimeMillis();
            try (DatagramSocket udp = new DatagramSocket()) {
                byte[] bytes = heartbeat.getBytes(StandardCharsets.UTF_8);
                udp.send(new DatagramPacket(bytes, bytes.length, InetAddress.getLoopbackAddress(), 19091));
            }

            AgentState agent = null;
            for (int i = 0; i < 20 && agent == null; i++) {
                agent = server.getAgent("agent-test");
                if (agent == null) Thread.sleep(25);
            }

            assertNotNull(agent);
            assertEquals(42.5, agent.getCpuUsage());
            assertEquals(AgentStatus.ONLINE, agent.getStatus());

            try (Socket tcp = new Socket(InetAddress.getLoopbackAddress(), 19090);
                 PrintWriter output = new PrintWriter(tcp.getOutputStream(), true);
                 BufferedReader input = new BufferedReader(new InputStreamReader(tcp.getInputStream(), StandardCharsets.UTF_8))) {
                tcp.setSoTimeout(3000);
                output.println("GET agent-test");
                String response = input.readLine();
                assertTrue(response.startsWith("NETWATCH_DETAIL|agent-test"));
            }
        }
    }

    @Test
    void detectsOfflineAgentAndReconnects() throws Exception {
        try (MonitoringServer server = new MonitoringServer(19093, 19092, 350)) {
            server.start();

            try (DatagramSocket udp = new DatagramSocket()) {
                String heartbeat = "NETWATCH_HEARTBEAT|reconnect-agent|lab-host|30.0|40.0|8192|" + System.currentTimeMillis();
                byte[] bytes = heartbeat.getBytes(StandardCharsets.UTF_8);
                udp.send(new DatagramPacket(bytes, bytes.length, InetAddress.getLoopbackAddress(), 19093));
            }

            AgentState agent = waitForAgent(server, "reconnect-agent");
            assertNotNull(agent);
            assertEquals(AgentStatus.ONLINE, agent.getStatus());

            for (int i = 0; i < 100 && agent.getStatus() != AgentStatus.OFFLINE; i++) {
                Thread.sleep(25);
            }
            assertEquals(AgentStatus.OFFLINE, agent.getStatus());

            try (DatagramSocket udp = new DatagramSocket()) {
                String heartbeat = "NETWATCH_HEARTBEAT|reconnect-agent|lab-host|31.0|41.0|8100|" + System.currentTimeMillis();
                byte[] bytes = heartbeat.getBytes(StandardCharsets.UTF_8);
                udp.send(new DatagramPacket(bytes, bytes.length, InetAddress.getLoopbackAddress(), 19093));
            }

            for (int i = 0; i < 40 && agent.getStatus() == AgentStatus.OFFLINE; i++) {
                Thread.sleep(25);
            }
            assertEquals(AgentStatus.ONLINE, agent.getStatus());

            try (Socket tcp = new Socket(InetAddress.getLoopbackAddress(), 19092);
                 PrintWriter output = new PrintWriter(tcp.getOutputStream(), true);
                 BufferedReader input = new BufferedReader(new InputStreamReader(tcp.getInputStream(), StandardCharsets.UTF_8))) {
                tcp.setSoTimeout(3000);
                output.println("PING reconnect-agent");
                assertEquals("PONG reconnect-agent", input.readLine());
            }
        }
    }

    @Test
    void registersMultipleAgents() throws Exception {
        try (MonitoringServer server = new MonitoringServer(19095, 19094, 5000);
             DatagramSocket udp = new DatagramSocket()) {
            server.start();

            for (int i = 1; i <= 3; i++) {
                String heartbeat = "NETWATCH_HEARTBEAT|multi-agent-" + i + "|host-" + i
                        + "|" + (20 + i) + "|" + (30 + i) + "|4096|" + System.currentTimeMillis();
                byte[] bytes = heartbeat.getBytes(StandardCharsets.UTF_8);
                udp.send(new DatagramPacket(bytes, bytes.length, InetAddress.getLoopbackAddress(), 19095));
            }

            for (int i = 0; i < 40 && server.snapshot().size() < 3; i++) Thread.sleep(25);
            assertEquals(3, server.snapshot().size());

            try (Socket tcp = new Socket(InetAddress.getLoopbackAddress(), 19094);
                 PrintWriter output = new PrintWriter(tcp.getOutputStream(), true);
                 BufferedReader input = new BufferedReader(new InputStreamReader(tcp.getInputStream(), StandardCharsets.UTF_8))) {
                tcp.setSoTimeout(3000);
                output.println("LIST");
                assertEquals("NETWATCH_LIST 3", input.readLine());
            }
        }
    }

    private static AgentState waitForAgent(MonitoringServer server, String id) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            AgentState agent = server.getAgent(id);
            if (agent != null) return agent;
            Thread.sleep(25);
        }
        return null;
    }
}
