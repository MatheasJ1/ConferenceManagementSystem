package com.controller;

import java.io.IOException;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;

import com.entity.Conference;
import com.entity.User;
import com.view.ConferenceManagementApp;
import com.service.ConferenceRegistrationService;
import DAO.ConferenceDAO;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.scene.control.Alert;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

public class ConferenceDetailsController {
	private static final Logger LOGGER = Logger.getLogger(ConferenceDetailsController.class.getName());
	private User currentUser;
	private Conference currentConf;
	@FXML
	private Label welcomeLabel;
	@FXML
	private Label conferenceTitleLabel;
	@FXML
	private Label statusLabel;
	@FXML
	private Label startDateLabel;
	@FXML
	private Label endDateLabel;
	@FXML
	private Label locationLabel;
	@FXML
	private Label capacityLabel;
	@FXML
	private Button logoutButton;
	@FXML
	private Button backButton;
	@FXML
	private Button browseButton;
	@FXML
	private Button myRegistrationsButton;
	@FXML
	private Button registerButton;
	@FXML
	private Label descriptionLabel;
	@FXML
	public void goBack() throws IOException {
	    ConferenceManagementApp.showParticipantDashboard(currentUser);
	}
	@FXML
	public void logout() throws IOException{
		ConferenceManagementApp.showLogin();
	}
	@FXML
	public void goToDash() throws IOException{
		ConferenceManagementApp.showParticipantDashboard(currentUser);
	}
	public void setDetails(User user, Conference conference) {
		currentUser = user;
		currentConf = conference;
		DateTimeFormatter formatter =
	            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	        welcomeLabel.setText("Welcome, " + user.getFullName());

	        conferenceTitleLabel.setText(conference.getTitle());

	        startDateLabel.setText(
	            conference.getStartTime().format(formatter));

	        endDateLabel.setText(
	            conference.getEndTime().format(formatter));

	        locationLabel.setText(conference.getLocation());

	        try {
            int confirmed = new ConferenceDAO().countConfirmedRegistrations(conference.getConferenceId());
            capacityLabel.setText(Math.max(0, conference.getCapacity() - confirmed)
                    + " seats available / " + conference.getCapacity());
            statusLabel.setText(confirmed + " confirmed");
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Unable to load conference capacity.", e);
            capacityLabel.setText(conference.getCapacity() + " total seats");
            statusLabel.setText("Capacity unavailable");
        }

	        descriptionLabel.setText(conference.getDescription());
	}
	@FXML
	public void register() {
        try {
            String status = new ConferenceRegistrationService().register(
                    currentUser.getUserId(), currentConf.getConferenceId());
            String message = "Registration confirmed.";
            if ("WAITLISTED".equals(status)) {
                message = "You have been added to the waiting list.";
            }
            new Alert(Alert.AlertType.INFORMATION, message).showAndWait();
            setDetails(currentUser, currentConf);
        } catch (SQLException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Unable to register for conference.", e);
            new Alert(Alert.AlertType.WARNING, e.getMessage()).showAndWait();
        }
	}
	@FXML
	public void myRegistrations()
	        throws IOException, SQLException {

	    ConferenceManagementApp.showMyRegistrations(currentUser);
	}
}
