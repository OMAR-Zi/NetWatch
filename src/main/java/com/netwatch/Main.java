package com.netwatch;

import com.netwatch.controller.DashboardController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class Main extends Application {
    private DashboardController controller;

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/dashboard.fxml"));
        Parent root = loader.load();
        controller = loader.getController();

        Scene scene = new Scene(root, 1280, 760);
        scene.getStylesheets().add(getClass().getResource("/css/netwatch.css").toExternalForm());

        stage.setTitle("NetWatch — Distributed Network Monitoring");
        stage.setScene(scene);
        stage.setMinWidth(1040);
        stage.setMinHeight(680);
        stage.setOnHidden(event -> {
            if (controller != null) controller.shutdown();
        });
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
