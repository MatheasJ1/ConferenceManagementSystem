package DAO;

import com.database.DatabaseConnection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Reads current administrative report data. */
public class ReportDAO {
    public enum Report {
        OVERVIEW("Conference Overview", """
            SELECT c.title, c.description, c.start_datetime, c.end_datetime, c.location,
                   c.capacity, COUNT(r.registration_id),
                   c.capacity - COUNT(r.registration_id)
            FROM conferences c LEFT JOIN registrations r
              ON r.conference_id = c.conference_id AND r.status = 'CONFIRMED'
            GROUP BY c.conference_id ORDER BY c.start_datetime, c.conference_id
            """, "Conference", "Description", "Start", "End", "Venue",
            "Capacity", "Confirmed", "Available"),
        PARTICIPANTS("Conference Participant Report", """
            SELECT u.full_name, u.email
            FROM registrations r JOIN users u ON u.user_id = r.user_id
            WHERE r.conference_id = ? AND r.status = 'CONFIRMED'
            ORDER BY u.full_name, u.user_id
            """, "Participant", "Email"),
        WAIT_LIST("Waiting-List Report", """
            SELECT r.wait_position, u.full_name, u.email
            FROM registrations r JOIN users u ON u.user_id = r.user_id
            WHERE r.conference_id = ? AND r.status = 'WAITLISTED'
            ORDER BY r.wait_position, r.registration_id
            """, "Queue position", "Participant", "Email"),
        REGISTRATIONS("Participant Registration Report", """
            SELECT c.title, c.start_datetime, c.end_datetime, r.status, r.wait_position
            FROM registrations r JOIN conferences c ON c.conference_id = r.conference_id
            WHERE r.user_id = ? AND r.status IN ('CONFIRMED', 'WAITLISTED')
            ORDER BY c.start_datetime, c.conference_id
            """, "Conference", "Start", "End", "Status", "Queue position"),
        OCCUPANCY("Conference Occupancy Report", """
            SELECT c.title, c.capacity, COUNT(r.registration_id),
                   printf('%.1f%%', 100.0 * COUNT(r.registration_id) / c.capacity)
            FROM conferences c LEFT JOIN registrations r
              ON r.conference_id = c.conference_id AND r.status = 'CONFIRMED'
            GROUP BY c.conference_id ORDER BY c.start_datetime, c.conference_id
            """, "Conference", "Capacity", "Occupied seats", "Occupancy"),
        UNREGISTERED("Unregistered Conferences Report", """
            SELECT c.title, c.start_datetime, c.end_datetime, c.location, c.capacity
            FROM conferences c
            WHERE NOT EXISTS (
              SELECT 1 FROM registrations r WHERE r.conference_id = c.conference_id
                AND r.status IN ('CONFIRMED', 'WAITLISTED')
            )
            ORDER BY c.start_datetime, c.conference_id
            """, "Conference", "Start", "End", "Venue", "Capacity");

        private final String title;
        private final String sql;
        private final List<String> headings;

        Report(String title, String sql, String... headings) {
            this.title = title;
            this.sql = sql;
            this.headings = List.of(headings);
        }

        public List<String> headings() {
            return headings;
        }

        public boolean requiresSelection() {
            return this == PARTICIPANTS || this == WAIT_LIST || this == REGISTRATIONS;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    public record Choice(int id, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    public List<Choice> choices(Report report) throws SQLException {
        String sql = report == Report.REGISTRATIONS
            ? "SELECT user_id, full_name || ' (' || email || ')' FROM users "
                + "WHERE role = 'PARTICIPANT' ORDER BY full_name, user_id"
            : "SELECT conference_id, title || ' — ' || start_datetime FROM conferences "
                + "ORDER BY start_datetime, conference_id";
        List<Choice> choices = new ArrayList<>();
        try (var connection = DatabaseConnection.getConnection();
             var statement = connection.prepareStatement(sql);
             var rows = statement.executeQuery()) {
            while (rows.next()) {
                choices.add(new Choice(rows.getInt(1), rows.getString(2)));
            }
        }
        return choices;
    }

    public List<List<String>> read(Report report, Choice choice) throws SQLException {
        List<List<String>> result = new ArrayList<>();
        try (var connection = DatabaseConnection.getConnection();
             var statement = connection.prepareStatement(report.sql)) {
            if (report.requiresSelection()) {
                statement.setInt(1, choice.id());
            }
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    List<String> row = new ArrayList<>();
                    for (int column = 1; column <= report.headings.size(); column++) {
                        String value = rows.getString(column);
                        row.add(value == null ? "" : value);
                    }
                    result.add(row);
                }
            }
        }
        return result;
    }
}
