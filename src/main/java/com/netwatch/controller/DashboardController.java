package com.netwatch.controller;

import com.netwatch.model.AgentState;
import com.netwatch.model.AgentStatus;
import com.netwatch.service.DashboardService;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DashboardController {
    @FXML private Label totalAgents;
    @FXML private Label onlineAgents;
    @FXML private Label offlineAgents;
    @FXML private Label averageCpu;
    @FXML private Label averageRam;
    @FXML private Label serverStatus;
    @FXML private Label pageTitle;
    @FXML private Label pageSubtitle;
    @FXML private Label detailHostname;
    @FXML private Label detailId;
    @FXML private Label detailIp;
    @FXML private Label detailStatus;
    @FXML private Label detailHeartbeat;
    @FXML private ProgressBar detailCpu;
    @FXML private ProgressBar detailRam;
    @FXML private Label detailCpuValue;
    @FXML private Label detailRamValue;
    @FXML private TableView<AgentState> agentsTable;
    @FXML private TableColumn<AgentState, String> hostnameColumn;
    @FXML private TableColumn<AgentState, String> idColumn;
    @FXML private TableColumn<AgentState, String> ipColumn;
    @FXML private TableColumn<AgentState, Double> cpuColumn;
    @FXML private TableColumn<AgentState, Double> ramColumn;
    @FXML private TableColumn<AgentState, String> statusColumn;
    @FXML private TableColumn<AgentState, String> heartbeatColumn;
    @FXML private HBox summaryRow;
    @FXML private HBox agentsSection;
    @FXML private VBox alertsSection;
    @FXML private VBox alertsBox;
    @FXML private Button stopButton;
    @FXML private Button restartButton;
    @FXML private Button overviewNavButton;
    @FXML private Button agentsNavButton;
    @FXML private Button alertsNavButton;

    private DashboardService dashboardService;
    private final ObservableList<AgentState> agents = FXCollections.observableArrayList();
    private final Map<String, AgentStatus> previousStatuses = new HashMap<>();
    private Timeline refreshTimeline;

    @FXML
    public void initialize() {
        configureTable();
        resetDetails();
        activateSection(NavSection.OVERVIEW);
        agentsTable.setItems(agents);

        agentsTable.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, selected) -> {
            if (selected != null) showDetails(selected);
        });

        stopButton.setDisable(true);
        restartButton.setDisable(true);

        try {
            dashboardService = new DashboardService();
            dashboardService.startDemoAgents();
            serverStatus.setText("Server running");
            serverStatus.getStyleClass().add("server-online");
        } catch (Exception exception) {
            serverStatus.setText("Server unavailable");
            serverStatus.getStyleClass().add("server-offline");
            addAlert("Failed to start the monitoring server: " + exception.getMessage());
        }

        refreshTimeline = new Timeline(new KeyFrame(Duration.millis(500), event -> refresh()));
        refreshTimeline.setCycleCount(Animation.INDEFINITE);
        refreshTimeline.play();
    }

    @FXML
    private void showOverview() {
        activateSection(NavSection.OVERVIEW);
    }

    @FXML
    private void showMonitoredAgents() {
        activateSection(NavSection.AGENTS);
    }

    @FXML
    private void showAlerts() {
        activateSection(NavSection.ALERTS);
    }

    private void activateSection(NavSection section) {
        switch (section) {
            case OVERVIEW -> {
                pageTitle.setText("Overview");
                pageSubtitle.setText("Live distributed monitoring status");
                setSectionVisibility(summaryRow, true);
                setSectionVisibility(agentsSection, true);
                setSectionVisibility(alertsSection, true);
                setActiveNavButton(overviewNavButton);
            }
            case AGENTS -> {
                pageTitle.setText("Monitored agents");
                pageSubtitle.setText("Agent inventory and live resource usage");
                setSectionVisibility(summaryRow, true);
                setSectionVisibility(agentsSection, true);
                setSectionVisibility(alertsSection, false);
                setActiveNavButton(agentsNavButton);
            }
            case ALERTS -> {
                pageTitle.setText("Alerts");
                pageSubtitle.setText("Recent warnings, disconnects, and recoveries");
                setSectionVisibility(summaryRow, false);
                setSectionVisibility(agentsSection, false);
                setSectionVisibility(alertsSection, true);
                setActiveNavButton(alertsNavButton);
            }
        }
    }

    private void setSectionVisibility(javafx.scene.Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private void setActiveNavButton(Button activeButton) {
        overviewNavButton.getStyleClass().remove("nav-active");
        agentsNavButton.getStyleClass().remove("nav-active");
        alertsNavButton.getStyleClass().remove("nav-active");
        if (!activeButton.getStyleClass().contains("nav-active")) {
            activeButton.getStyleClass().add("nav-active");
        }
    }

    private void configureTable() {
        hostnameColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getHostname()));
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getId()));
        ipColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getIpAddress()));
        cpuColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().getCpuUsage()));
        ramColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().getRamUsage()));
        statusColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getStatus().name()));
        heartbeatColumn.setCellValueFactory(data -> new SimpleStringProperty(formatHeartbeat(data.getValue().getLastHeartbeat())));

        cpuColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : String.format(java.util.Locale.ROOT, "%.1f%%", value));
            }
        });
        ramColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : String.format(java.util.Locale.ROOT, "%.1f%%", value));
            }
        });
        statusColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                getStyleClass().removeAll("status-online", "status-warning", "status-offline");
                if (empty || value == null) {
                    setText(null);
                } else {
                    setText(value);
                    getStyleClass().add("status-" + value.toLowerCase());
                }
            }
        });
    }

    private void refresh() {
        if (dashboardService == null) return;

        List<AgentState> snapshot = dashboardService.getAgents();
        Platform.runLater(() -> {
            agents.setAll(snapshot);
            updateSummary(snapshot);
            detectAlertChanges(snapshot);

            AgentState selected = agentsTable.getSelectionModel().getSelectedItem();
            if (selected != null) {
                AgentState latest = snapshot.stream()
                        .filter(agent -> agent.getId().equals(selected.getId()))
                        .findFirst().orElse(null);
                if (latest != null) showDetails(latest);
            }
        });
    }

    private void updateSummary(List<AgentState> snapshot) {
        int online = 0;
        int offline = 0;
        double cpuTotal = 0.0;
        double ramTotal = 0.0;

        for (AgentState agent : snapshot) {
            if (agent.getStatus() == AgentStatus.OFFLINE) offline++;
            else online++;
            cpuTotal += agent.getCpuUsage();
            ramTotal += agent.getRamUsage();
        }

        int count = snapshot.isEmpty() ? 1 : snapshot.size();
        totalAgents.setText(Integer.toString(snapshot.size()));
        onlineAgents.setText(Integer.toString(online));
        offlineAgents.setText(Integer.toString(offline));
        averageCpu.setText(String.format(java.util.Locale.ROOT, "%.1f%%", cpuTotal / count));
        averageRam.setText(String.format(java.util.Locale.ROOT, "%.1f%%", ramTotal / count));
    }

    private void detectAlertChanges(List<AgentState> snapshot) {
        for (AgentState agent : snapshot) {
            AgentStatus previous = previousStatuses.get(agent.getId());
            AgentStatus current = agent.getStatus();

            if (previous != null && previous != current) {
                if (current == AgentStatus.OFFLINE) addAlert("Agent " + agent.getId() + " became unavailable.");
                else if (previous == AgentStatus.OFFLINE) addAlert("Agent " + agent.getId() + " reconnected.");
            }
            if (current == AgentStatus.WARNING && previous != AgentStatus.WARNING) {
                addAlert("Resource warning on " + agent.getId() + ": CPU "
                        + String.format(java.util.Locale.ROOT, "%.1f", agent.getCpuUsage())
                        + "%, RAM " + String.format(java.util.Locale.ROOT, "%.1f", agent.getRamUsage()) + "%.");
            }
            previousStatuses.put(agent.getId(), current);
        }
    }

    private void showDetails(AgentState agent) {
        detailHostname.setText(agent.getHostname());
        detailId.setText(agent.getId());
        detailIp.setText(agent.getIpAddress());
        detailStatus.setText(agent.getStatus().name());
        detailHeartbeat.setText(formatHeartbeat(agent.getLastHeartbeat()));
        detailCpu.setProgress(agent.getCpuUsage() / 100.0);
        detailRam.setProgress(agent.getRamUsage() / 100.0);
        detailCpuValue.setText(String.format(java.util.Locale.ROOT, "%.1f%%", agent.getCpuUsage()));
        detailRamValue.setText(String.format(java.util.Locale.ROOT, "%.1f%%", agent.getRamUsage()));
        stopButton.setDisable(false);
        restartButton.setDisable(false);
    }

    private void resetDetails() {
        detailHostname.setText("—");
        detailId.setText("No agent selected");
        detailIp.setText("—");
        detailStatus.setText("—");
        detailHeartbeat.setText("—");
        detailCpu.setProgress(0);
        detailRam.setProgress(0);
        detailCpuValue.setText("—");
        detailRamValue.setText("—");
    }

    private void addAlert(String message) {
        Label alert = new Label(message);
        alert.getStyleClass().add("alert-item");
        Platform.runLater(() -> {
            alertsBox.getChildren().add(0, alert);
            while (alertsBox.getChildren().size() > 8) {
                alertsBox.getChildren().remove(alertsBox.getChildren().size() - 1);
            }
        });
    }

    private String formatHeartbeat(long timestamp) {
        if (timestamp == 0) return "Never";
        long seconds = Math.max(0, (System.currentTimeMillis() - timestamp) / 1000);
        return seconds == 0 ? "Just now" : seconds + "s ago";
    }

    @FXML
    private void stopSelectedAgent() {
        AgentState selected = agentsTable.getSelectionModel().getSelectedItem();
        if (selected != null && dashboardService != null) {
            dashboardService.stopAgent(selected.getId());
            addAlert("Stop requested for " + selected.getId() + ".");
        }
    }

    @FXML
    private void restartSelectedAgent() {
        AgentState selected = agentsTable.getSelectionModel().getSelectedItem();
        if (selected != null && dashboardService != null) {
            try {
                dashboardService.restartAgent(selected.getId());
                addAlert("Restart requested for " + selected.getId() + ".");
            } catch (Exception exception) {
                addAlert("Could not restart " + selected.getId() + ".");
            }
        }
    }

    public void shutdown() {
        if (refreshTimeline != null) refreshTimeline.stop();
        if (dashboardService != null) dashboardService.close();
    }

    private enum NavSection {
        OVERVIEW,
        AGENTS,
        ALERTS
    }
}
