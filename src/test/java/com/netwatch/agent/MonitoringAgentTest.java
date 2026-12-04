package com.netwatch.agent;

import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitoringAgentTest {
    @Test
    void sendsUdpHeartbeatAndAnswersTcpStatus() throws Exception {
        try (DatagramSocket receiver = new DatagramSocket(29091)) {
            receiver.setSoTimeout(3000);

            try (MonitoringAgent agent = new MonitoringAgent("agent-test", "test-host",
                    InetAddress.getLoopbackAddress(), 29091, 29092, 100, 40.0, 55.0)) {
                agent.start();

                byte[] buffer = new byte[2048];
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                receiver.receive(packet);
                String heartbeat = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                assertTrue(heartbeat.startsWith("NETWATCH_HEARTBEAT|agent-test|test-host|"));

                try (Socket tcp = new Socket(InetAddress.getLoopbackAddress(), 29092);
                     java.io.PrintWriter output = new java.io.PrintWriter(tcp.getOutputStream(), true);
                     java.io.BufferedReader input = new java.io.BufferedReader(
                             new java.io.InputStreamReader(tcp.getInputStream(), StandardCharsets.UTF_8))) {
                    tcp.setSoTimeout(3000);
                    output.println("STATUS");
                    String response = input.readLine();
                    assertTrue(response.startsWith("AGENT_STATUS|agent-test|test-host|"));
                }

                agent.stop();
                assertTrue(!agent.isRunning());

                agent.restart();
                assertTrue(agent.isRunning());
                agent.stop();
            }
        }
    }

    @Test
    void answersPingAndHandlesStopCommand() throws Exception {
        try (MonitoringAgent agent = new MonitoringAgent("agent-stop", "test-host",
                InetAddress.getLoopbackAddress(), 29095, 29096, 100, 45.0, 60.0)) {
            agent.start();

            try (Socket tcp = new Socket(InetAddress.getLoopbackAddress(), 29096);
                 java.io.PrintWriter output = new java.io.PrintWriter(tcp.getOutputStream(), true);
                 java.io.BufferedReader input = new java.io.BufferedReader(
                         new java.io.InputStreamReader(tcp.getInputStream(), StandardCharsets.UTF_8))) {
                tcp.setSoTimeout(3000);
                output.println("PING");
                assertEquals("PONG agent-stop", input.readLine());
            }

            try (Socket tcp = new Socket(InetAddress.getLoopbackAddress(), 29096);
                 java.io.PrintWriter output = new java.io.PrintWriter(tcp.getOutputStream(), true);
                 java.io.BufferedReader input = new java.io.BufferedReader(
                         new java.io.InputStreamReader(tcp.getInputStream(), StandardCharsets.UTF_8))) {
                tcp.setSoTimeout(3000);
                output.println("STOP");
                assertEquals("STOPPING agent-stop", input.readLine());
            }

            for (int i = 0; i < 40 && agent.isRunning(); i++) {
                Thread.sleep(25);
            }
            assertTrue(!agent.isRunning());
        }
    }
}
