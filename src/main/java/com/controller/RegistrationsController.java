package com.controller;

import java.io.IOException;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.logging.Level;

import com.entity.Conference;
import com.entity.Registration;
import com.entity.User;
import com.view.ConferenceManagementApp;
import com.service.ConferenceRegistrationService;

import DAO.ConferenceDAO;
import DAO.RegistrationDAO;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

public class RegistrationsController {
	private static final Logger LOGGER = Logger.getLogger(RegistrationsController.class.getName());
	private User currentUser;
	private final Map<Integer, Registration> registrationsByConference = new HashMap<>();
	private final List<Conference> allRegisteredConferences = new ArrayList<>();
	@FXML
	private Button browseButton;
	@FXML
	private Button viewButton;
	@FXML
	private Button logoutButton;
	@FXML
	private Button myRegistrationsButton;
	@FXML
	private Button cancelButton;
	@FXML
	private Label totalLabel;
	@FXML
	private Label confirmedLabel;
	@FXML
	private Label waitLabel;
	@FXML
	private Label welcomeLabel;
	@FXML
	private TableView<Conference> registrationTable;
	@FXML
	private TableColumn<Conference,String> titleColumn;
	@FXML
	private TableColumn<Conference,String> startColumn;
	@FXML
	private TableColumn<Conference,String> locationColumn;
	@FXML
	private TableColumn<Conference,String> registeredColumn;
	@FXML
	private TableColumn<Conference,String> statusColumn;
	@FXML
	private ComboBox<String> statusFilter;
	@FXML
	public void goBack() throws IOException{
		ConferenceManagementApp.showParticipantDashboard(currentUser);
	}
	@FXML
	public void viewDetails() throws IOException {

	    Conference selected =
	        registrationTable.getSelectionModel().getSelectedItem();

	    if (selected == null) {
	        Alert alert = new Alert(Alert.AlertType.WARNING);
	        alert.setContentText("Please select a conference.");
	        alert.showAndWait();
	        return;
	    }

	    ConferenceManagementApp.showConferenceDetails(
	        currentUser, selected);
	}
	@FXML
	public void logout() throws IOException{
		ConferenceManagementApp.showLogin();
	}
	@FXML
	public void cancelRegistration() throws IOException {
	    Conference selected = registrationTable.getSelectionModel().getSelectedItem();
	    if (selected == null) {
	        new Alert(Alert.AlertType.WARNING, "Please select a registration.").showAndWait();
	        return;
	    }
	    Registration registration = registrationsByConference.get(selected.getConferenceId());
	    if (registration == null || "CANCELLED".equals(registration.getStatus())) {
	        new Alert(Alert.AlertType.WARNING, "This registration has already been cancelled.").showAndWait();
	        return;
	    }
	    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
	    confirm.setTitle("Cancel Registration");
	    confirm.setHeaderText("Cancel " + selected.getTitle() + "?");
	    confirm.setContentText("Are you sure you want to cancel your registration?");
	    if (confirm.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
	        try {
	            new ConferenceRegistrationService().cancel(currentUser.getUserId(), selected.getConferenceId());
	            loadRegistrations();
	            updateStatistics();
	            new Alert(Alert.AlertType.INFORMATION, "Registration cancelled successfully.").showAndWait();
	        } catch (SQLException | RuntimeException e) {
	            LOGGER.log(Level.SEVERE, "Unable to cancel registration.", e);
	            new Alert(Alert.AlertType.ERROR, "Unable to cancel registration: " + e.getMessage()).showAndWait();
	        }
	    }
	}

	private void updateStatistics() throws SQLException {

	    RegistrationDAO dao = new RegistrationDAO();

	    List<Registration> registrations =
	        dao.getRegistrationsByUser(currentUser.getUserId());

	    long confirmed = registrations.stream()
	        .filter(r -> r.getStatus().equals("CONFIRMED"))
	        .count();

	    long waitlisted = registrations.stream()
	        .filter(r -> r.getStatus().equals("WAITLISTED"))
	        .count();

	    totalLabel.setText(String.valueOf(confirmed + waitlisted));
	    confirmedLabel.setText(String.valueOf(confirmed));
	    waitLabel.setText(String.valueOf(waitlisted));
	}
	private void loadRegistrations() throws SQLException {
	    RegistrationDAO registrationDAO = new RegistrationDAO();
	    ConferenceDAO conferenceDAO = new ConferenceDAO();
	    List<Registration> registrations = registrationDAO.getRegistrationsByUser(currentUser.getUserId());
	    registrationsByConference.clear();
	    for (Registration registration : registrations) {
	        Registration existing = registrationsByConference.get(registration.getConfId());
	        if (existing == null || registration.getRegId() > existing.getRegId()) {
	            registrationsByConference.put(registration.getConfId(), registration);
	        }
	    }
	    allRegisteredConferences.clear();
	    for (Registration registration : registrationsByConference.values()) {
	        Conference conference = conferenceDAO.getConferenceById(registration.getConfId());
	        if (conference != null) allRegisteredConferences.add(conference);
	    }
	    applyStatusFilter();
	}

	private void applyStatusFilter() {

	    String filter = statusFilter.getValue();

	    List<Conference> filtered = allRegisteredConferences.stream()
	        .filter(conference -> {
	            Registration registration = registrationsByConference
	                .get(conference.getConferenceId());

	            return "All Registrations".equals(filter)
	                || (registration != null
	                && filter.equalsIgnoreCase(registration.getStatus()));
	        })
	        .collect(Collectors.toList());

	    registrationTable.setItems(
	        FXCollections.observableArrayList(filtered)
	    );
	}

	public void setUser(User user) throws SQLException {

	    currentUser = user;

	    welcomeLabel.setText("Welcome, " + user.getFullName());

	    loadRegistrations();
	    updateStatistics();
	}
	@FXML
	public void refresh() throws SQLException {
	    loadRegistrations();
	    updateStatistics();
	}
	@FXML
	public void initialize() {
		statusFilter.getItems().addAll(
			    "All Registrations",
			    "Confirmed",
			    "Waitlisted",
			    "Cancelled"
			);

			statusFilter.setValue("All Registrations");

	    DateTimeFormatter formatter =
	        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	    titleColumn.setCellValueFactory(v ->
	        new SimpleStringProperty(v.getValue().getTitle()));

	    startColumn.setCellValueFactory(v ->
	        new SimpleStringProperty(
	            v.getValue().getStartTime().format(formatter)));

	    locationColumn.setCellValueFactory(v ->
	        new SimpleStringProperty(v.getValue().getLocation()));

	    registrationTable.setColumnResizePolicy(
	        TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS
	        
	    );
	    registeredColumn.setCellValueFactory(cell -> {
	        Registration registration = registrationsByConference.get(cell.getValue().getConferenceId());
	        return new SimpleStringProperty(registration == null ? "-" : String.valueOf(registration.getRegId()));
	    });
	    statusColumn.setCellValueFactory(cell -> {
	        Registration registration = registrationsByConference.get(cell.getValue().getConferenceId());
	        if (registration == null) return new SimpleStringProperty("");
	        String status = registration.getStatus();
	        if ("WAITLISTED".equals(status)) status += " (#" + registration.getWaitPos() + ")";
	        return new SimpleStringProperty(status);
	    });
	    statusFilter.setOnAction(e -> applyStatusFilter());
	}
}
