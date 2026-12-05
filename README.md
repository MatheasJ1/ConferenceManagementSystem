# Conference Management System

A JavaFX desktop application for managing conferences, participant
registrations, capacity, waiting lists, and administrative conference
records.

## Requirements

-   Java Development Kit (JDK) 17
-   Apache Maven
-   IntelliJ IDEA (recommended)
-   Internet access on the first Maven build so dependencies can be
    downloaded

The project uses JavaFX 21.0.6, SQLite JDBC, jBCrypt, and JUnit 5.

## Getting started

1.  Install JDK 17 and Maven.
2.  Clone or download this repository.
3.  Open the project folder containing `pom.xml` in IntelliJ IDEA.
4.  Set the Project SDK to Java 17.
5.  Open the Maven tool window and select **Reload All Maven Projects**.
6.  From a terminal opened in the project root, run:

    ``` bash
    mvn clean javafx:run
    ```

The JavaFX Maven plugin launches `com.view.ConferenceManagementApp`.

## Database

The application uses SQLite and connects to `conference.db` in the
application's working directory by default.

The repository includes seed data for an administrator, a participant,
and a sample conference.

### Seeded administrator account

-   **Email:** `admin@example.com`
-   **Password:** The repository stores this password as a BCrypt hash,
    not as readable text. Confirm the original seeded password with the
    project team before distributing this README. Do not assume or guess
    the password.

### Resetting the database

**Warning: resetting the database permanently deletes the current users,
credentials, conferences, and registrations in the database being
reset.**

To restore the database to its initial schema and sample data:

1.  Open `src/main/java/com/database/DatabaseSetup.java` in IntelliJ.
2.  Run the `main` method in `DatabaseSetup`.
3.  Wait for the console message `Database setup complete.`
4.  Run the application again.

The setup class drops the existing tables and recreates them using
`schema.sql` and `seed.sql`. Back up `conference.db` first if you need
to preserve existing data.

## Supported languages

The application supports:

-   English (Canada) --- `en_CA`
-   French (Canada) --- `fr_CA`

The language can be switched while the application is running using the
language-switching control in the application.

## Running tests

From the project root, run:

``` bash
mvn test
```

The registration integration tests use a separate SQLite database named
`conference-test.db`, rather than the normal application database.

Review the Maven test output to confirm whether all tests pass. Do not
treat a successful application launch as proof that the test suite
passed.

## Project structure

The application follows a layered JavaFX/MVC structure, with packages
and resources for:

-   `com.controller` --- JavaFX controller and user-interaction logic
-   `com.entity` --- application model/entity classes
-   `com.service` --- application and business logic
-   `DAO` --- database access objects
-   `com.database` --- database connection and setup
-   `com.view` --- JavaFX application and views
-   `src/main/resources` --- FXML, SQL schema/seed scripts, and
    translation resource bundles
-   `src/test/java` --- JUnit 5 tests

## Notes

-   Do not commit personal database files or generated build output
    unless they are specifically required for the course submission.
-   The first Maven build may take a little longer while Maven downloads
    dependencies.