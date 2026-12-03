package com.view;

import DAO.ReportDAO.Choice;
import DAO.ReportDAO.Report;
import com.entity.User;
import com.service.ReportService;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** Displays one report at a time from the administrator's report menu. */
public class AdminReportsView {
    private static final Logger LOGGER = Logger.getLogger(AdminReportsView.class.getName());
    private final ReportService service = new ReportService();

    public void show(Window owner, User administrator) {
        Dialog<Void> menu = new Dialog<>();
        menu.initOwner(owner);
        menu.setTitle("Administrative Reports");
        menu.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        ComboBox<Report> reports = new ComboBox<>(FXCollections.observableArrayList(Report.values()));
        reports.setPromptText("Select a report");
        ComboBox<Choice> subjects = new ComboBox<>();
        Label message = new Label();
        Button open = new Button("View Report");
        open.disableProperty().bind(reports.valueProperty().isNull().or(
            subjects.visibleProperty().and(subjects.valueProperty().isNull())));
        subjects.managedProperty().bind(subjects.visibleProperty());
        subjects.setVisible(false);

        reports.valueProperty().addListener((observable, previous, report) -> {
            message.setText("");
            subjects.getItems().clear();
            subjects.setVisible(report != null && report.requiresSelection());
            if (subjects.isVisible()) {
                subjects.setPromptText(report == Report.REGISTRATIONS
                    ? "Select a participant" : "Select a conference");
                try {
                    subjects.getItems().setAll(service.choices(administrator, report));
                    if (subjects.getItems().isEmpty()) {
                        message.setText("No items are available for this report.");
                    }
                } catch (SQLException | SecurityException e) {
                    LOGGER.log(Level.WARNING, "Could not load report choices", e);
                    message.setText("Could not load report choices.");
                }
            }
        });

        open.setOnAction(event -> {
            Report report = reports.getValue();
            try {
                showResults(menu.getDialogPane().getScene().getWindow(), report,
                    service.read(administrator, report, subjects.getValue()));
            } catch (SQLException | SecurityException e) {
                LOGGER.log(Level.WARNING, "Could not load report", e);
                message.setText("Could not load the report.");
            }
        });

        menu.getDialogPane().setContent(new VBox(10, reports, subjects, open, message));
        menu.showAndWait();
    }

    private void showResults(Window owner, Report report, List<List<String>> rows) {
        TableView<List<String>> table = new TableView<>(FXCollections.observableArrayList(rows));
        table.setPlaceholder(new Label("No results"));
        for (int index = 0; index < report.headings().size(); index++) {
            int columnIndex = index;
            TableColumn<List<String>, String> column = new TableColumn<>(report.headings().get(index));
            column.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().get(columnIndex)));
            table.getColumns().add(column);
        }
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        Dialog<Void> result = new Dialog<>();
        result.initOwner(owner);
        result.setTitle(report.toString());
        result.getDialogPane().setPrefSize(900, 460);
        result.getDialogPane().setContent(table);
        result.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        ((Button) result.getDialogPane().lookupButton(ButtonType.CLOSE)).setText("Back to Reports");
        result.showAndWait();
    }
}
