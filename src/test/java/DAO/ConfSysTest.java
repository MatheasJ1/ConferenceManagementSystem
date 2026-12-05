package DAO;

import com.database.DatabaseSetup;
import com.entity.Conference;
import com.entity.Registration;
import com.entity.Role;
import com.entity.User;
import com.service.ConferenceRegistrationService;
import com.service.ConferenceService;
import com.service.ReportService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.*;

class ConfSysTest {
    private static final String DATABASE_URL_PROPERTY = "conference.db.url";
    private static final LocalDateTime START = LocalDateTime.of(2030, 5, 1, 9, 0);
    private static final LocalDateTime END = START.plusHours(2);

    @TempDir
    Path tempDirectory;

    private String previousDatabaseUrl;
    private final UserDAO users = new UserDAO();
    private final ConferenceDAO conferences = new ConferenceDAO();
    private final RegistrationDAO registrations = new RegistrationDAO();
    private final ConferenceRegistrationService registrationService =
            new ConferenceRegistrationService();

    @BeforeEach
    void createTestDatabase() throws Exception {
        previousDatabaseUrl = System.getProperty(DATABASE_URL_PROPERTY);
        Path database = tempDirectory.resolve("conference-test.db");
        System.setProperty(DATABASE_URL_PROPERTY, "jdbc:sqlite:" + database);
        DatabaseSetup.main(new String[0]);
    }

    @AfterEach
    void restoreDatabaseSetting() {
        if (previousDatabaseUrl == null) {
            System.clearProperty(DATABASE_URL_PROPERTY);
        } else {
            System.setProperty(DATABASE_URL_PROPERTY, previousDatabaseUrl);
        }
    }

    @Test
    void storedHashAcceptsCorrectPasswordAndRejectsIncorrectPassword() throws SQLException {
        String password = "CorrectPassword123";
        int userId = createParticipant("auth-test@example.com", password);

        String storedHash = new CredentialsDAO().getPasswordHash(userId);

        assertNotNull(storedHash);
        assertTrue(BCrypt.checkpw(password, storedHash));
        assertFalse(BCrypt.checkpw("WrongPassword123", storedHash));
    }

    @Test
    void participantAccountIsCreatedAndDuplicateEmailIsRejected() throws SQLException {
        String email = "new-participant@example.com";
        int userId = createParticipant(email);
        User saved = users.getUserById(userId);

        assertNotNull(saved);
        assertEquals(email, saved.getEmail());
        assertEquals(Role.PARTICIPANT, saved.getRole());

        assertThrows(SQLException.class,
                () -> createParticipant("NEW-PARTICIPANT@example.com"));
        assertEquals(userId, users.getUserByEmail(email).getUserId());
    }

    @Test
    void conferenceCanBeCreatedModifiedAndDeleted() throws SQLException {
        User admin = users.getUserByEmail("admin@example.com");
        ConferenceService service = new ConferenceService();

        int id = service.createConference(admin,
                new Conference(0, "Original Title", "Description", 10, START, END, "Room A"));

        Conference saved = conferences.getConferenceById(id);
        assertNotNull(saved);
        assertEquals("Original Title", saved.getTitle());

        saved.setTitle("Updated Title");
        saved.setCapacity(20);
        saved.setTimes(START.plusDays(1), END.plusDays(1));
        service.updateConference(admin, saved);

        Conference updated = conferences.getConferenceById(id);
        assertEquals("Updated Title", updated.getTitle());
        assertEquals(20, updated.getCapacity());
        assertEquals(START.plusDays(1), updated.getStartTime());
        assertEquals(END.plusDays(1), updated.getEndTime());

        service.deleteConference(admin, id);
        assertNull(conferences.getConferenceById(id));
    }

    @Test
    void invalidCapacityIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Conference(0, "Test", "", 0, START, END, "Room A"));
        assertThrows(IllegalArgumentException.class,
                () -> new Conference(0, "Test", "", -1, START, END, "Room A"));
    }

    @Test
    void invalidDateTimeValuesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Conference(0, "Test", "", 1, null, END, "Room A"));
        assertThrows(IllegalArgumentException.class,
                () -> new Conference(0, "Test", "", 1, START, null, "Room A"));
        assertThrows(IllegalArgumentException.class,
                () -> new Conference(0, "Test", "", 1, START, START, "Room A"));
        assertThrows(IllegalArgumentException.class,
                () -> new Conference(0, "Test", "", 1, END, START, "Room A"));
    }

    @Test
    void registrationIsConfirmedWhenASeatIsAvailable() throws SQLException {
        int conferenceId = createConference("Available", 1, START, END);
        int participant = createParticipant("available@example.com");

        assertEquals("CONFIRMED", registrationService.register(participant, conferenceId));
        assertEquals("CONFIRMED", registrationStatus(participant, conferenceId));
    }

    @Test
    void registrationIsWaitlistedWhenTheConferenceIsFull() throws SQLException {
        int conferenceId = createConference("Full", 1, START, END);
        int seatHolder = createParticipant("seat-holder@example.com");
        int waiting = createParticipant("waiting@example.com");

        registrationService.register(seatHolder, conferenceId);

        assertEquals("WAITLISTED", registrationService.register(waiting, conferenceId));
        assertEquals("WAITLISTED", registrationStatus(waiting, conferenceId));
    }

    @Test
    void duplicateRegistrationIsRejected() throws SQLException {
        int conferenceId = createConference("Duplicate test", 2, START, END);
        int participant = createParticipant("duplicate@example.com");
        registrationService.register(participant, conferenceId);

        assertThrows(IllegalArgumentException.class,
                () -> registrationService.register(participant, conferenceId));
        assertEquals(1L, registrations.getRegistrationsByUser(participant).stream()
                .filter(registration -> registration.getConfId() == conferenceId)
                .count());
    }

    @Test
    void overlappingRegistrationIsRejected() throws SQLException {
        int first = createConference("First", 2, START, END);
        int second = createConference("Overlapping", 2, START.plusHours(1), END.plusHours(1));
        int participant = createParticipant("overlap@example.com");

        assertEquals("CONFIRMED", registrationService.register(participant, first));
        assertThrows(IllegalArgumentException.class,
                () -> registrationService.register(participant, second));
    }

    @Test
    void cancellingAConfirmedRegistrationUpdatesItsStoredStatus() throws SQLException {
        int conferenceId = createConference("Cancellation", 1, START, END);
        int participant = createParticipant("cancel@example.com");
        registrationService.register(participant, conferenceId);

        registrationService.cancel(participant, conferenceId);

        assertEquals("CANCELLED", registrationStatus(participant, conferenceId));
    }

    @Test
    void cancellationPromotesWaitingParticipantsInFifoOrder() throws SQLException {
        int conferenceId = createConference("FIFO", 1, START, END);
        int seatHolder = createParticipant("fifo-holder@example.com");
        int secondInLine = createParticipant("fifo-second@example.com");
        int firstInLine = createParticipant("fifo-first@example.com");

        assertEquals("CONFIRMED", registrationService.register(seatHolder, conferenceId));
        assertEquals("WAITLISTED", registrationService.register(firstInLine, conferenceId));
        assertEquals("WAITLISTED", registrationService.register(secondInLine, conferenceId));

        registrationService.cancel(seatHolder, conferenceId);

        assertEquals("CONFIRMED", registrationStatus(firstInLine, conferenceId));
        assertEquals("WAITLISTED", registrationStatus(secondInLine, conferenceId));

        registrationService.cancel(firstInLine, conferenceId);

        assertEquals("CONFIRMED", registrationStatus(secondInLine, conferenceId));
    }

    @Test
    void promotionSkipsTheFirstCandidateWhenTheyHaveAScheduleConflict() throws SQLException {
        int target = createConference("Target", 1, START, END);
        int overlapping = createConference(
                "Overlap", 2, START.plusHours(1), END.plusHours(1));
        int seatHolder = createParticipant("skip-holder@example.com");
        int firstInLine = createParticipant("skip-first@example.com");
        int secondInLine = createParticipant("skip-second@example.com");

        assertEquals("CONFIRMED", registrationService.register(seatHolder, target));
        assertEquals("WAITLISTED", registrationService.register(firstInLine, target));
        assertEquals("CONFIRMED", registrationService.register(firstInLine, overlapping));
        assertEquals("WAITLISTED", registrationService.register(secondInLine, target));

        registrationService.cancel(seatHolder, target);

        assertEquals("WAITLISTED", registrationStatus(firstInLine, target));
        assertEquals("CONFIRMED", registrationStatus(secondInLine, target));
    }

    @Test
    void roleRestrictionsKeepParticipantAndAdminActionsSeparate() throws SQLException {
        int participantId = createParticipant("roles@example.com");
        User participant = users.getUserById(participantId);
        User admin = users.getUserByEmail("admin@example.com");
        ConferenceService conferenceService = new ConferenceService();
        ReportService reportService = new ReportService();
        Conference conference =
                new Conference(0, "Access test", "", 1, START, END, "Room A");

        assertThrows(SecurityException.class,
                () -> conferenceService.createConference(participant, conference));
        assertThrows(SecurityException.class,
                () -> reportService.read(participant, ReportDAO.Report.OVERVIEW, null));

        int conferenceId = conferenceService.createConference(admin, conference);
        assertThrows(SecurityException.class,
                () -> registrationService.register(admin.getUserId(), conferenceId));
    }

    @Test
    void englishAndFrenchLoginLabelsAreAvailable() {
        ResourceBundle english =
                ResourceBundle.getBundle("translations.messages", Locale.CANADA);
        ResourceBundle french =
                ResourceBundle.getBundle("translations.messages", Locale.CANADA_FRENCH);

        assertEquals(Locale.CANADA, english.getLocale());
        assertEquals(Locale.CANADA_FRENCH, french.getLocale());
        assertEquals("Log In", english.getString("login.submit"));
        assertEquals("Se connecter", french.getString("login.submit"));
    }

    private int createParticipant(String email) throws SQLException {
        return createParticipant(email, "TestPassword123");
    }

    private int createParticipant(String email, String password) throws SQLException {
        User participant = new User(0, "Test Participant", email, 20, Role.PARTICIPANT);
        users.addUser(participant, BCrypt.hashpw(password, BCrypt.gensalt(4)));
        return users.getUserByEmail(email).getUserId();
    }

    private int createConference(String title, int capacity,
                                 LocalDateTime start, LocalDateTime end) throws SQLException {
        return conferences.addConference(
                new Conference(0, title, "", capacity, start, end, "Room A"));
    }

    private String registrationStatus(int participant, int conference) throws SQLException {
        return registrations.getRegistrationsByUser(participant).stream()
                .filter(registration -> registration.getConfId() == conference)
                .findFirst()
                .map(Registration::getStatus)
                .orElseThrow(() -> new AssertionError("Expected a stored registration"));
    }
}
