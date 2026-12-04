package com.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Locale;
import java.util.stream.Collectors;

import com.entity.Conference;
import com.entity.User;
import com.service.ConferenceService;
import com.service.ConferenceRegistrationService;
import com.view.ConferenceManagementApp;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.beans.property.SimpleIntegerProperty;

import java.io.IOException;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;

public class ParticipantDashboardController {
	private User currentUser;
	private final Map<Integer, Integer> confirmedCounts = new HashMap<>();
	private static final Logger LOGGER = Logger.getLogger(ParticipantDashboardController.class.getName());
	@FXML
	private Label welcomeLabel;
	@FXML
	private TextField searchField;
	@FXML
	private TableView<Conference> conferenceTable;
	@FXML
	private TableColumn<Conference,String> titleColumn;
	@FXML
	private TableColumn<Conference,String> startColumn;
	@FXML
	private TableColumn<Conference,String> endColumn;
	@FXML
	private TableColumn<Conference,String> locationColumn;
	@FXML
	private TableColumn<Conference,Number> capacityColumn;
	@FXML
	private TableColumn<Conference,String> statusColumn;
	@FXML
	private Button registerButton;
	@FXML
	private Button searchButton;
	@FXML
	private Button myRegistrationsButton;
	@FXML
	private Button viewButton;
	@FXML
	private Button browseButton;
	@FXML
	private Button logoutButton;
	public void setUser(User user) {
		currentUser = user;
		welcomeLabel.setText("Welcome, " + user.getFullName());
	}
	@FXML
	public void initialize() throws SQLException {
		DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyy-MM-dd HH:mm");
		titleColumn.setCellValueFactory(v-> new SimpleStringProperty(v.getValue().getTitle()));
		startColumn.setCellValueFactory(v->new SimpleStringProperty(v.getValue().getStartTime().format(formatter)));
		endColumn.setCellValueFactory(v ->
        new SimpleStringProperty(
            v.getValue().getEndTime().format(formatter)));

    locationColumn.setCellValueFactory(v ->
        new SimpleStringProperty(v.getValue().getLocation()));

    capacityColumn.setCellValueFactory(v ->
        new SimpleIntegerProperty(v.getValue().getCapacity()));

    conferenceTable.setColumnResizePolicy(
        TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
    ConferenceService conferenceService = new ConferenceService();
    List<Conference> conferences = conferenceService.getAllConferences();

    confirmedCounts.clear();
    for (Conference conference : conferences) {
        int id = conference.getConferenceId();
        confirmedCounts.put(id, conferenceService.getConfirmedCount(id));
    }

    statusColumn.setCellValueFactory(cell -> {
        Conference conference = cell.getValue();
        int confirmed = confirmedCounts.get(conference.getConferenceId());
        String status = confirmed >= conference.getCapacity() ? "Full" : "Available";
        return new SimpleStringProperty(status);
    });

    conferenceTable.setItems(FXCollections.observableArrayList(conferences));
		
	}
	@FXML
	public void logout() throws IOException{
		ConferenceManagementApp.showLogin();
	}
	@FXML
	public void viewDetails() throws IOException {

	    Conference selected =
	        conferenceTable.getSelectionModel().getSelectedItem();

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
	public void myRegistrations()
	        throws IOException, SQLException {

	    ConferenceManagementApp.showMyRegistrations(currentUser);
	}
	@FXML
	private void search() throws SQLException {
	    String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
	    List<Conference> conferences = new ConferenceService().getAllConferences();
	    if (!query.isEmpty()) {
	        conferences = conferences.stream()
	            .filter(c -> c.getTitle().toLowerCase(Locale.ROOT).contains(query)
	                || c.getLocation().toLowerCase(Locale.ROOT).contains(query)
	                || c.getDescription().toLowerCase(Locale.ROOT).contains(query))
	            .collect(Collectors.toList());
	    }
	    conferenceTable.setItems(FXCollections.observableArrayList(conferences));
	}

	@FXML
	private void registerForConference() {
	    Conference selected = conferenceTable.getSelectionModel().getSelectedItem();

	    if (selected == null) {
	        new Alert(Alert.AlertType.WARNING, "Please select a conference first.")
	            .showAndWait();
	        return;
	    }

	    try {
            String status = new ConferenceRegistrationService().register(
                currentUser.getUserId(), selected.getConferenceId());
            String message = "Registered for " + selected.getTitle() + ".";
            if ("WAITLISTED".equals(status)) {
                message = "Added to the waiting list for " + selected.getTitle() + ".";
            }
            confirmedCounts.put(selected.getConferenceId(),
                new ConferenceService().getConfirmedCount(selected.getConferenceId()));
            conferenceTable.refresh();
            new Alert(Alert.AlertType.INFORMATION, message).showAndWait();
        } catch (SQLException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Could not save registration", e);
            new Alert(Alert.AlertType.WARNING, e.getMessage()).showAndWait();
        }
	}
	
	
}
