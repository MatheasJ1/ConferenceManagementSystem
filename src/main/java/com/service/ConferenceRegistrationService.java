package com.service;

import com.database.DatabaseConnection;
import com.entity.Conference;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Applies registration, capacity, scheduling-conflict and FIFO waiting-list rules.
 */
public class ConferenceRegistrationService {
    private static final Logger LOGGER = Logger.getLogger(ConferenceRegistrationService.class.getName());

    /**
     * Registers a participant or places the participant at the end of the waiting list.
     */
    public String register(int userId, int conferenceId) throws SQLException {
        String result;
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                ensureParticipant(conn, userId);
                Conference conference = getConference(conn, conferenceId);
                if (conference == null) {
                    throw new IllegalArgumentException("The selected conference does not exist.");
                }
                if (hasActiveRegistration(conn, userId, conferenceId)) {
                    throw new IllegalArgumentException("You already have an active registration for this conference.");
                }
                if (hasScheduleConflict(conn, userId, conference)) {
                    throw new IllegalArgumentException("This conference conflicts with another confirmed registration.");
                }

                int confirmed = countConfirmed(conn, conferenceId);
                if (confirmed < conference.getCapacity()) {
                    insertRegistration(conn, userId, conferenceId, "CONFIRMED", null);
                    result = "CONFIRMED";
                } else {
                    int position = nextWaitPosition(conn, conferenceId);
                    insertRegistration(conn, userId, conferenceId, "WAITLISTED", position);
                    result = "WAITLISTED";
                }
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                rollback(conn, e);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Unable to register participant.", e);
            throw e;
        }
        return result;
    }

    /**
     * Cancels an active registration and promotes the first eligible waiting participant.
     */
    public void cancel(int userId, int conferenceId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                ensureParticipant(conn, userId);
                String status = null;
                try (PreparedStatement stmt = conn.prepareStatement(
                        "SELECT status FROM registrations WHERE user_id = ? AND conference_id = ? AND status IN ('CONFIRMED', 'WAITLISTED')")) {
                    stmt.setInt(1, userId);
                    stmt.setInt(2, conferenceId);
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (rs.next()) status = rs.getString("status");
                    }
                }
                if (status == null) {
                    throw new IllegalArgumentException("No active registration was found.");
                }

                try (PreparedStatement stmt = conn.prepareStatement(
                        "UPDATE registrations SET status = 'CANCELLED', wait_position = NULL WHERE user_id = ? AND conference_id = ?")) {
                    stmt.setInt(1, userId);
                    stmt.setInt(2, conferenceId);
                    stmt.executeUpdate();
                }

                if ("CONFIRMED".equals(status)) {
                    promoteNextEligible(conn, conferenceId);
                }
                renumberWaitingList(conn, conferenceId);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                rollback(conn, e);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Unable to cancel registration.", e);
            throw e;
        }
    }

    private void promoteNextEligible(Connection conn, int conferenceId) throws SQLException {
        Queue<Integer> candidates = new ArrayDeque<>();
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT user_id FROM registrations WHERE conference_id = ? AND status = 'WAITLISTED' ORDER BY wait_position")) {
            stmt.setInt(1, conferenceId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) candidates.add(rs.getInt("user_id"));
            }
        }

        Conference conference = getConference(conn, conferenceId);
        while (!candidates.isEmpty()) {
            int candidate = candidates.remove();
            if (!hasScheduleConflict(conn, candidate, conference)) {
                try (PreparedStatement stmt = conn.prepareStatement(
                        "UPDATE registrations SET status = 'CONFIRMED', wait_position = NULL WHERE user_id = ? AND conference_id = ? AND status = 'WAITLISTED'")) {
                    stmt.setInt(1, candidate);
                    stmt.setInt(2, conferenceId);
                    if (stmt.executeUpdate() == 1) return;
                }
            }
        }
    }

    private void renumberWaitingList(Connection conn, int conferenceId) throws SQLException {
        List<Integer> users = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT user_id FROM registrations WHERE conference_id = ? AND status = 'WAITLISTED' ORDER BY wait_position")) {
            stmt.setInt(1, conferenceId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) users.add(rs.getInt("user_id"));
            }
        }

        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE registrations SET wait_position = 1000000000 + registration_id WHERE conference_id = ? AND status = 'WAITLISTED'")) {
            stmt.setInt(1, conferenceId);
            stmt.executeUpdate();
        }

        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE registrations SET wait_position = ? WHERE user_id = ? AND conference_id = ? AND status = 'WAITLISTED'")) {
            for (int i = 0; i < users.size(); i++) {
                stmt.setInt(1, i + 1);
                stmt.setInt(2, users.get(i));
                stmt.setInt(3, conferenceId);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    private boolean hasScheduleConflict(Connection conn, int userId, Conference conference) throws SQLException {
        String sql = """
                SELECT COUNT(*)
                FROM registrations r
                JOIN conferences c ON c.conference_id = r.conference_id
                WHERE r.user_id = ?
                  AND r.status = 'CONFIRMED'
                  AND c.start_datetime < ?
                  AND c.end_datetime > ?
                """;
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, userId);
            stmt.setString(2, conference.getEndTime().toString());
            stmt.setString(3, conference.getStartTime().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    private void ensureParticipant(Connection conn, int userId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT role FROM users WHERE user_id = ?")) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next() || !"PARTICIPANT".equals(rs.getString("role"))) {
                    throw new SecurityException("Only participants can register for conferences.");
                }
            }
        }
    }

    private Conference getConference(Connection conn, int id) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT * FROM conferences WHERE conference_id = ?")) {
            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) return null;
                return new Conference(rs.getInt("conference_id"), rs.getString("title"),
                        rs.getString("description"), rs.getInt("capacity"),
                        java.time.LocalDateTime.parse(rs.getString("start_datetime")),
                        java.time.LocalDateTime.parse(rs.getString("end_datetime")), rs.getString("location"));
            }
        }
    }

    private boolean hasActiveRegistration(Connection conn, int userId, int conferenceId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT 1 FROM registrations WHERE user_id = ? AND conference_id = ? AND status IN ('CONFIRMED', 'WAITLISTED')")) {
            stmt.setInt(1, userId);
            stmt.setInt(2, conferenceId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    private int countConfirmed(Connection conn, int conferenceId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT COUNT(*) FROM registrations WHERE conference_id = ? AND status = 'CONFIRMED'")) {
            stmt.setInt(1, conferenceId);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int nextWaitPosition(Connection conn, int conferenceId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT COALESCE(MAX(wait_position), 0) + 1 FROM registrations WHERE conference_id = ? AND status = 'WAITLISTED'")) {
            stmt.setInt(1, conferenceId);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private void insertRegistration(Connection conn, int userId, int conferenceId,
            String status, Integer position) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO registrations (user_id, conference_id, status, wait_position) VALUES (?, ?, ?, ?)")) {
            stmt.setInt(1, userId);
            stmt.setInt(2, conferenceId);
            stmt.setString(3, status);
            if (position == null) stmt.setNull(4, java.sql.Types.INTEGER);
            else stmt.setInt(4, position);
            stmt.executeUpdate();
        }
    }

    private void rollback(Connection conn, Exception error) {
        try {
            conn.rollback();
        } catch (SQLException rollbackError) {
            error.addSuppressed(rollbackError);
        }
    }
}
