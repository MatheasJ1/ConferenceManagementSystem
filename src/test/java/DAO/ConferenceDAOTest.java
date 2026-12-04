package DAO;

import com.entity.Conference;
import org.junit.jupiter.api.Test;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ConferenceDAOTest {
    @Test
    void conferenceCanBeCreatedReadUpdatedAndDeleted() throws SQLException {
        ConferenceDAO dao = new ConferenceDAO();
        String uniqueTitle = "DAO test " + UUID.randomUUID();
        int id = -1;

        try {
            Conference original = new Conference(0, uniqueTitle, "Test description", 25,
                    LocalDateTime.of(2027, 5, 1, 9, 0),
                    LocalDateTime.of(2027, 5, 1, 17, 0), "Room A");
            id = dao.addConference(original);
            assertTrue(id > 0);
            Conference loaded = dao.getConferenceById(id);
            assertNotNull(loaded);
            assertEquals(uniqueTitle, loaded.getTitle());

            loaded.setTitle(uniqueTitle + " updated");
            loaded.setDescription("Updated description");
            loaded.setCapacity(40);
            loaded.setTimes(LocalDateTime.of(2027, 5, 2, 9, 0),
                    LocalDateTime.of(2027, 5, 2, 17, 0));
            loaded.setLocation("Room B");
            assertTrue(dao.updateConference(loaded));

            Conference updated = dao.getConferenceById(id);
            assertNotNull(updated);
            assertEquals(uniqueTitle + " updated", updated.getTitle());
            assertEquals("Updated description", updated.getDescription());
            assertEquals(40, updated.getCapacity());
            assertEquals(LocalDateTime.of(2027, 5, 2, 9, 0), updated.getStartTime());
            assertEquals(LocalDateTime.of(2027, 5, 2, 17, 0), updated.getEndTime());
            assertEquals("Room B", updated.getLocation());
            final int createdId = id;
            assertTrue(dao.getAllConferences().stream().anyMatch(c -> c.getConferenceId() == createdId));
            assertTrue(dao.deleteConference(id));
            assertNull(dao.getConferenceById(id));
        }
        finally {
            if (id > 0) {
                dao.deleteConference(id);
            }
        }
    }

    @Test
    void invalidScheduleIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Conference(0, "Invalid", "",
                10, LocalDateTime.of(2027, 1, 1, 12, 0),
                LocalDateTime.of(2027, 1, 1, 11, 0), "Room"));
    }

    @Test
    void nonexistentConferenceReturnsNullAndCannotBeUpdatedOrDeleted() throws SQLException {
        ConferenceDAO dao = new ConferenceDAO();
        assertNull(dao.getConferenceById(0));

        Conference conference = new Conference(0, "Nonexistent Conference",
                "This conference does not exist", 10,
                LocalDateTime.of(2027, 6, 1, 9, 0),
                LocalDateTime.of(2027, 6, 1, 17, 0), "Room C");

        assertFalse(dao.updateConference(conference));
        assertFalse(dao.deleteConference(0));
    }
}
