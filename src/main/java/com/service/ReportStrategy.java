package com.service;

import DAO.ReportDAO;
import DAO.ReportDAO.Choice;
import DAO.ReportDAO.Report;
import java.sql.SQLException;
import java.util.List;
/*It kee[s report decisions out of the javafx screen, changing how the waiting list report 
 * handles a missing conference selection can be done in waitingListStrategy without changing menu display*/
interface ReportStrategy {
    List<List<String>> run(ReportDAO dao, Choice choice) throws SQLException;
}

final class ConferenceOverviewStrategy implements ReportStrategy {
    @Override
    public List<List<String>> run(ReportDAO dao, Choice choice) throws SQLException {
        return dao.read(Report.OVERVIEW, null);
    }
}

final class WaitingListStrategy implements ReportStrategy {
    @Override
    public List<List<String>> run(ReportDAO dao, Choice choice) throws SQLException {
        if (choice == null) {
            throw new IllegalArgumentException("Select a conference for the waiting-list report.");
        }

        return dao.read(Report.WAIT_LIST, choice);
    }
}
