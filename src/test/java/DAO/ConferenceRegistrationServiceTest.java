package DAO;

import static org.junit.jupiter.api.Assertions.*;

import com.database.DatabaseConnection;
import com.database.DatabaseSetup;
import com.entity.Conference;
import com.service.ConferenceRegistrationService;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Integration tests for conference registration and FIFO promotion. */
class ConferenceRegistrationServiceTest {
    private static String previousUrl;

    @BeforeAll
    static void useTestDatabase() throws Exception {
        previousUrl = System.getProperty("conference.db.url");
        System.setProperty("conference.db.url", "jdbc:sqlite:conference-test.db");
    }

    @BeforeEach
    void resetDatabase() throws Exception {
        DatabaseSetup.main(new String[0]);
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "INSERT INTO users (user_id, full_name, email, age, role) VALUES (3, 'Bob Test', 'bob-test@example.com', 21, 'PARTICIPANT')")) {
            stmt.executeUpdate();
        }
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "INSERT INTO credentials (user_id, password_hash) VALUES (3, 'test-hash')")) {
            stmt.executeUpdate();
        }
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "INSERT INTO users (user_id, full_name, email, age, role) VALUES (4, 'Carol Test', 'carol-test@example.com', 22, 'PARTICIPANT')")) {
            stmt.executeUpdate();
        }
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "INSERT INTO credentials (user_id, password_hash) VALUES (4, 'test-hash')")) {
            stmt.executeUpdate();
        }
    }

    @AfterAll
    static void restoreDatabase() {
        if (previousUrl == null) System.clearProperty("conference.db.url");
        else System.setProperty("conference.db.url", previousUrl);
        new java.io.File("conference-test.db").delete();
        new java.io.File("conference-test.db-journal").delete();
    }

    @Test
    void fullConferenceUsesFifoAndPromotesNextParticipant() throws Exception {
        ConferenceDAO conferences = new ConferenceDAO();
        int conferenceId = conferences.addConference(new Conference(0, "FIFO test", "Test",
                1, LocalDateTime.of(2027, 5, 1, 9, 0),
                LocalDateTime.of(2027, 5, 1, 12, 0), "Room A"));
        ConferenceRegistrationService service = new ConferenceRegistrationService();

        assertEquals("CONFIRMED", service.register(2, conferenceId));
        assertEquals("WAITLISTED", service.register(3, conferenceId));

        service.cancel(2, conferenceId);

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "SELECT status, wait_position FROM registrations WHERE user_id = 3 AND conference_id = ?")) {
            stmt.setInt(1, conferenceId);
            try (ResultSet rs = stmt.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("CONFIRMED", rs.getString("status"));
                assertTrue(rs.getObject("wait_position") == null);
            }
        }
    }

    @Test
    void promotionSkipsWaitingParticipantWithNewScheduleConflict() throws Exception {
        ConferenceDAO conferences = new ConferenceDAO();
        int target = conferences.addConference(new Conference(0, "Target conference", "Test",
                1, LocalDateTime.of(2027, 7, 1, 9, 0),
                LocalDateTime.of(2027, 7, 1, 12, 0), "Room A"));
        int conflict = conferences.addConference(new Conference(0, "Conflicting conference", "Test",
                5, LocalDateTime.of(2027, 7, 1, 10, 0),
                LocalDateTime.of(2027, 7, 1, 13, 0), "Room B"));
        ConferenceRegistrationService service = new ConferenceRegistrationService();

        assertEquals("CONFIRMED", service.register(2, target));
        assertEquals("WAITLISTED", service.register(3, target));
        assertEquals("CONFIRMED", service.register(3, conflict));
        assertEquals("WAITLISTED", service.register(4, target));

        service.cancel(2, target);

        try (Connection conn = DatabaseConnection.getConnection();
        		PreparedStatement stmt = conn.prepareStatement(
        			    "SELECT user_id, status FROM registrations " +
        			    "WHERE conference_id = ? AND status != 'CANCELLED' " +
        			    "ORDER BY user_id")) {
            stmt.setInt(1, target);
            try (ResultSet rs = stmt.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(3, rs.getInt("user_id"));
                assertEquals("WAITLISTED", rs.getString("status"));
                assertTrue(rs.next());
                assertEquals(4, rs.getInt("user_id"));
                assertEquals("CONFIRMED", rs.getString("status"));
            }
        }
    }

    @Test
    void overlappingConfirmedConferenceIsRejected() throws Exception {
        ConferenceDAO conferences = new ConferenceDAO();
        int first = conferences.addConference(new Conference(0, "First schedule", "Test",
                5, LocalDateTime.of(2027, 6, 1, 9, 0),
                LocalDateTime.of(2027, 6, 1, 12, 0), "Room A"));
        int second = conferences.addConference(new Conference(0, "Second schedule", "Test",
                5, LocalDateTime.of(2027, 6, 1, 11, 0),
                LocalDateTime.of(2027, 6, 1, 14, 0), "Room B"));
        ConferenceRegistrationService service = new ConferenceRegistrationService();

        assertEquals("CONFIRMED", service.register(2, first));
        assertThrows(IllegalArgumentException.class, () -> service.register(2, second));
    }
}
