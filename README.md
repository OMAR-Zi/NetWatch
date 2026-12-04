# NetWatch

NetWatch is a Java 17 and JavaFX distributed network monitoring application. UDP carries agent heartbeats and TCP carries reliable commands. The project is implemented incrementally, one development phase at a time.

## Current state

Phases 1–5 are complete. The application includes a JavaFX dashboard, independent UDP/TCP server, simulated monitoring agents, integration tests, offline detection, reconnection, and stop/restart support.

## Overview

NetWatch is a desktop distributed network monitoring application built with Java 17 and JavaFX. A central server receives frequent UDP heartbeats, tracks agent state, detects missing heartbeats, and serves reliable TCP commands. Simulated agents run locally and communicate through real datagram and stream sockets.

## Main features

- Centralized agent registration and state tracking
- UDP heartbeats with offline timeout detection
- TCP commands for listing, inspecting, and pinging agents
- Live resource monitoring and warning states
- JavaFX dashboard with summary metrics, table, details, and alerts
- Multiple simulated agents with configurable CPU and RAM profiles
- Graceful stop and restart controls

## Architecture

```mermaid
flowchart LR
    A[Monitoring Agent 1] -->|UDP heartbeat| S[Monitoring Server]
    B[Monitoring Agent 2] -->|UDP heartbeat| S
    C[Monitoring Agent 3] -->|UDP heartbeat| S
    D[JavaFX Dashboard] -->|TCP LIST / GET / PING| S
    S -->|Agent state| D
    D -->|Start / stop / restart| A
    D -->|Start / stop / restart| B
    D -->|Start / stop / restart| C
```

The server owns agent state. The dashboard never fabricates monitoring values: it obtains snapshots from the server and receives updates as agents send UDP heartbeats.

## Prerequisites

- JDK 17
- Apache Maven 3.8 or newer
- A desktop environment with JavaFX display support
- Linux, macOS, or Windows with available ports `9090`, `9091`, and `9191–9193`

Configure Java 17 before running Maven:

```bash
export JAVA_HOME="/path/to/jdk-17"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
mvn -version
```

## Installation

```bash
git clone <repository-url>
cd NetWatch
mvn clean package
```

## Run

```bash
export JAVA_HOME="$HOME/.jdks/jdk-17.0.21.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
mvn clean javafx:run
```

## Phase 2 server

Start the independent monitoring server:

```bash
mvn -q -DskipTests compile
java -cp target/classes com.netwatch.server.ServerMain 9091 9090 10
```

The server listens on UDP port `9091` for heartbeats and TCP port `9090` for commands.

UDP heartbeat format:

```text
NETWATCH_HEARTBEAT|agent-id|hostname|cpu-percent|ram-percent|available-memory-mb|timestamp-ms
```

Supported TCP commands:

- `LIST` — list the number of registered agents
- `GET <agent-id>` — retrieve detailed agent information
- `PING <agent-id>` — verify whether the server knows the agent

## Phase 3 agents

Start the server, then launch one or more monitoring agents:

```bash
java -cp target/classes com.netwatch.agent.AgentMain agent-one 127.0.0.1 9091 9191 2000 35 50
java -cp target/classes com.netwatch.agent.AgentMain agent-two 127.0.0.1 9091 9192 2000 70 65
```

Agent arguments are:

```text
<id> <server-address> <udp-port> <tcp-port> <heartbeat-ms> <cpu-base> <ram-base>
```

The agent exposes `PING`, `STATUS`, and `STOP` commands on its TCP port.

## Phase 4 dashboard

Launch the JavaFX dashboard:

```bash
mvn javafx:run
```

The dashboard starts the NetWatch server and three real UDP/TCP simulated agents, displays live summaries and details, and exposes stop/restart controls. The server and agents can still also be launched independently from the command line.

## Phase 5 integration checks

Run the complete integration suite:

```bash
mvn test
```

The tests cover real UDP heartbeats, TCP commands, multiple-agent registration, heartbeat timeout/offline detection, reconnection, agent stop/restart behavior, and clean shutdown.

## Project structure

```text
src/main/java/com/netwatch/
├── Main.java
├── agent/          # Simulated agent process and TCP commands
├── controller/     # JavaFX dashboard controller
├── model/          # Agent state and status model
├── network/        # Reserved for protocol helpers
├── server/         # UDP/TCP monitoring server
├── service/        # Dashboard integration service
└── util/

src/main/resources/
├── css/netwatch.css
└── fxml/dashboard.fxml

src/test/java/com/netwatch/
├── agent/          # Agent UDP/TCP tests
└── server/         # Server and integration tests
```

## Demonstration scenario

1. Launch `mvn javafx:run`.
2. Confirm all three agents appear in the dashboard.
3. Observe changing CPU and RAM values.
4. Select an agent to inspect details.
5. Stop an agent using the dashboard control.
6. Wait for the heartbeat timeout and observe the OFFLINE state.
7. Restart the agent and observe reconnection.
8. Use `GET`, `PING`, or `LIST` against TCP port `9090` to demonstrate reliable commands.

## Testing

```bash
mvn clean test
```

Tests cover server UDP registration, TCP commands, multiple agents, agent heartbeats and TCP status, offline detection, reconnection, restart, and shutdown behavior.

## Repository hygiene

Generated output, IDE settings, compiled classes, and Maven artifacts are excluded through `.gitignore`. Do not commit `target/`, `.vscode/`, or IDE-specific project files.
