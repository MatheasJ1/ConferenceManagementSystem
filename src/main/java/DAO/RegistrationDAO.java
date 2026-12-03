package DAO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.database.DatabaseConnection;
import com.entity.Registration;

public class RegistrationDAO {
	private static final Logger LOGGER = Logger.getLogger(RegistrationDAO.class.getName());
	
	 public void addRegistration(Registration registration)
	            throws SQLException {

	        validateState(registration);

	        String sql =
	                "INSERT INTO registrations "
	                + "(user_id, conference_id, status, wait_position) "
	                + "VALUES (?, ?, ?, ?)";

	        try (Connection conn = DatabaseConnection.getConnection();
	             PreparedStatement stmt = conn.prepareStatement(sql)) {

	            stmt.setInt(1, registration.getUserId());
	            stmt.setInt(2, registration.getConfId());
	            stmt.setString(3, registration.getStatus());
	            setWaitPosition(stmt, 4, registration.getWaitPos());

	            stmt.executeUpdate();

	        } catch (SQLException e) {
	            LOGGER.log(Level.SEVERE, "Failed to add registration", e);
	            throw e;
	        }
	    }
	 
	public Registration getRegistrationById(int id)
	            throws SQLException {

	        String sql =
	                "SELECT * FROM registrations WHERE registration_id = ?";

	        try (Connection conn = DatabaseConnection.getConnection();
	             PreparedStatement stmt = conn.prepareStatement(sql)) {

	            stmt.setInt(1, id);

	            try (ResultSet rs = stmt.executeQuery()) {
	                if (rs.next()) {
	                    return mapRegistration(rs);
	                }
	            }

	        } catch (SQLException e) {
	            LOGGER.log(
	                    Level.SEVERE,
	                    "Failed to retrieve registration ID " + id,
	                    e
	            );
	            throw e;
	        }

	        return null;
	    }

	    public List<Registration> getAllRegistrations()
	            throws SQLException {

	        String sql =
	                "SELECT * FROM registrations ORDER BY registration_id";

	        List<Registration> registrations = new ArrayList<>();

	        try (Connection conn = DatabaseConnection.getConnection();
	             PreparedStatement stmt = conn.prepareStatement(sql);
	             ResultSet rs = stmt.executeQuery()) {

	            while (rs.next()) {
	                registrations.add(mapRegistration(rs));
	            }

	        } catch (SQLException e) {
	            LOGGER.log(
	                    Level.SEVERE,
	                    "Failed to retrieve registrations",
	                    e
	            );
	            throw e;
	        }

	        return registrations;
	    }
	    public List<Registration> getRegistrationsByUser(int userId)
	            throws SQLException {

	        String sql = "SELECT * FROM registrations WHERE user_id = ?";

	        List<Registration> registrations = new ArrayList<>();

	        try (Connection conn = DatabaseConnection.getConnection();
	             PreparedStatement stmt = conn.prepareStatement(sql)) {

	            stmt.setInt(1, userId);

	            try (ResultSet rs = stmt.executeQuery()) {

	                while (rs.next()) {
	                    registrations.add(mapRegistration(rs));
	                }
	            }
	        }

	        return registrations;
	    }

	    public void updateRegistration(Registration registration)
	            throws SQLException {

	        validateState(registration);

	        String sql =
	                "UPDATE registrations "
	                + "SET user_id = ?, conference_id = ?, "
	                + "status = ?, wait_position = ? "
	                + "WHERE registration_id = ?";

	        try (Connection conn = DatabaseConnection.getConnection();
	             PreparedStatement stmt = conn.prepareStatement(sql)) {

	            stmt.setInt(1, registration.getUserId());
	            stmt.setInt(2, registration.getConfId());
	            stmt.setString(3, registration.getStatus());
	            setWaitPosition(stmt, 4, registration.getWaitPos());
	            stmt.setInt(5, registration.getRegId());

	            int rowsUpdated = stmt.executeUpdate();

	            if (rowsUpdated == 0) {
	                throw new SQLException(
	                        "Registration not found: "
	                        + registration.getRegId()
	                );
	            }

	        } catch (SQLException e) {
	            LOGGER.log(
	                    Level.SEVERE,
	                    "Failed to update registration ID "
	                    + registration.getRegId(),
	                    e
	            );
	            throw e;
	        }
	    }

	    public void deleteRegistration(int id) throws SQLException {

	        String sql =
	                "DELETE FROM registrations WHERE registration_id = ?";

	        try (Connection conn = DatabaseConnection.getConnection();
	             PreparedStatement stmt = conn.prepareStatement(sql)) {

	            stmt.setInt(1, id);

	            int rowsDeleted = stmt.executeUpdate();

	            if (rowsDeleted == 0) {
	                throw new SQLException(
	                        "Registration not found: " + id
	                );
	            }

	        } catch (SQLException e) {
	            LOGGER.log(
	                    Level.SEVERE,
	                    "Failed to delete registration ID " + id,
	                    e
	            );
	            throw e;
	        }
	    }

	    private Registration mapRegistration(ResultSet rs)
	            throws SQLException {

	        int position = rs.getInt("wait_position");

	        
	        Integer waitPosition = rs.wasNull() ? null : position;

	        return new Registration(
	                rs.getInt("registration_id"),
	                rs.getInt("user_id"),
	                rs.getInt("conference_id"),
	                rs.getString("status"),
	                waitPosition
	        );
	    }

	    private void setWaitPosition(
	            PreparedStatement stmt,
	            int parameterIndex,
	            Integer waitPosition
	    ) throws SQLException {

	        if (waitPosition == null) {
	            stmt.setNull(parameterIndex, Types.INTEGER);
	        } else {
	            stmt.setInt(parameterIndex, waitPosition);
	        }
	    }

	    private void validateState(Registration registration) {

	        if (registration == null) {
	            throw new IllegalArgumentException(
	                    "Registration cannot be null."
	            );
	        }

	        
	        registration.setRegistrationState(
	                registration.getStatus(),
	                registration.getWaitPos()
	        );
	    }
	    public void cancelRegistration(int userId, int conferenceId) throws SQLException {
	        String deleteSql = """
	            DELETE FROM registrations
	            WHERE user_id = ? AND conference_id = ?
	            RETURNING status
	            """;

	        String promoteSql = """
	            UPDATE registrations
	            SET status = 'CONFIRMED', wait_position = NULL
	            WHERE registration_id = (
	                SELECT waiting.registration_id
	                FROM registrations waiting
	                JOIN conferences target
	                    ON target.conference_id = waiting.conference_id
	                WHERE waiting.conference_id = ?
	                  AND waiting.status = 'WAITLISTED'
	                  AND NOT EXISTS (
	                      SELECT 1
	                      FROM registrations confirmed
	                      JOIN conferences booked
	                          ON booked.conference_id = confirmed.conference_id
	                      WHERE confirmed.user_id = waiting.user_id
	                        AND confirmed.status = 'CONFIRMED'
	                        AND julianday(booked.start_datetime) < julianday(target.end_datetime)
	                        AND julianday(target.start_datetime) < julianday(booked.end_datetime)
	                  )
	                ORDER BY waiting.wait_position, waiting.registration_id
	                LIMIT 1
	            )
	            """;

	        try (Connection connection = DatabaseConnection.getConnection()) {
	            connection.setAutoCommit(false);

	            try {
	                String cancelledStatus;
	                try (PreparedStatement delete = connection.prepareStatement(deleteSql)) {
	                    delete.setInt(1, userId);
	                    delete.setInt(2, conferenceId);

	                    try (ResultSet rows = delete.executeQuery()) {
	                        if (!rows.next()) {
	                            throw new SQLException("No registration found to cancel.");
	                        }
	                        cancelledStatus = rows.getString("status");
	                    }
	                }

	                if ("CONFIRMED".equals(cancelledStatus)) {
	                    try (PreparedStatement promote = connection.prepareStatement(promoteSql)) {
	                        promote.setInt(1, conferenceId);
	                        promote.executeUpdate();
	                    }
	                }

	                connection.commit();
	            } catch (SQLException e) {
	                try {
	                    connection.rollback();
	                } catch (SQLException rollbackError) {
	                    e.addSuppressed(rollbackError);
	                }
	                throw e;
	            }
	        }
	    }
	    public boolean confirmRegistration(int userId, int conferenceId) throws SQLException {
	        String sql = """
	            INSERT INTO registrations (user_id, conference_id, status, wait_position)
	            SELECT ?, c.conference_id, 'CONFIRMED', NULL
	            FROM conferences c
	            WHERE c.conference_id = ?
	              AND NOT EXISTS (
	                  SELECT 1 FROM registrations r
	                  WHERE r.user_id = ? AND r.conference_id = c.conference_id
	              )
	              AND (
	                  SELECT COUNT(*) FROM registrations r
	                  WHERE r.conference_id = c.conference_id AND r.status = 'CONFIRMED'
	              ) < c.capacity
	              AND NOT EXISTS (
	                  SELECT 1 FROM registrations r
	                  JOIN conferences booked ON booked.conference_id = r.conference_id
	                  WHERE r.user_id = ? AND r.status = 'CONFIRMED'
	                    AND julianday(booked.start_datetime) < julianday(c.end_datetime)
	                    AND julianday(c.start_datetime) < julianday(booked.end_datetime)
	              )
	            """;

	        try (Connection connection = DatabaseConnection.getConnection();
	             PreparedStatement statement = connection.prepareStatement(sql)) {
	            statement.setInt(1, userId);
	            statement.setInt(2, conferenceId);
	            statement.setInt(3, userId);
	            statement.setInt(4, userId);
	            return statement.executeUpdate() == 1;
	        }
	    }
	    public Registration registerOrWaitlist(int userId, int conferenceId)
	            throws SQLException {
	        String sql = """
	            WITH eligible AS (
	                SELECT c.conference_id,
	                       (
	                           SELECT COUNT(*)
	                           FROM registrations r
	                           WHERE r.conference_id = c.conference_id
	                             AND r.status = 'CONFIRMED'
	                       ) < c.capacity AS has_seat
	                FROM conferences c
	                WHERE c.conference_id = ?
	                  AND NOT EXISTS (
	                      SELECT 1 FROM registrations r
	                      WHERE r.user_id = ? AND r.conference_id = c.conference_id
	                  )
	                  AND NOT EXISTS (
	                      SELECT 1
	                      FROM registrations r
	                      JOIN conferences booked ON booked.conference_id = r.conference_id
	                      WHERE r.user_id = ? AND r.status = 'CONFIRMED'
	                        AND julianday(booked.start_datetime) < julianday(c.end_datetime)
	                        AND julianday(c.start_datetime) < julianday(booked.end_datetime)
	                  )
	            )
	            INSERT INTO registrations (user_id, conference_id, status, wait_position)
	            SELECT ?, e.conference_id,
	                   CASE WHEN e.has_seat THEN 'CONFIRMED' ELSE 'WAITLISTED' END,
	                   CASE WHEN e.has_seat THEN NULL ELSE (
	                       SELECT COALESCE(MAX(r.wait_position), 0) + 1
	                       FROM registrations r
	                       WHERE r.conference_id = e.conference_id
	                         AND r.status = 'WAITLISTED'
	                   ) END
	            FROM eligible e
	            RETURNING registration_id, user_id, conference_id, status, wait_position
	            """;

	        try (Connection connection = DatabaseConnection.getConnection();
	             PreparedStatement statement = connection.prepareStatement(sql)) {
	            statement.setInt(1, conferenceId);
	            statement.setInt(2, userId);
	            statement.setInt(3, userId);
	            statement.setInt(4, userId);

	            try (ResultSet rows = statement.executeQuery()) {
	                return rows.next() ? mapRegistration(rows) : null;
	            }
	        }
	    }
}
