package com.service;



import com.entity.Role;
import com.entity.User;

import DAO.ReportDAO;
import DAO.ReportDAO.Choice;
import DAO.ReportDAO.Report;

import java.sql.SQLException;
import java.util.List;

/** Authorizes and loads administrative reports. */
public class ReportService {
    private final ReportDAO dao = new ReportDAO();

    public List<Choice> choices(User actor, Report report) throws SQLException {
        requireAdministrator(actor);
        return dao.choices(report);
    }

    public List<List<String>> read(User actor, Report report, Choice choice)
            throws SQLException {
        requireAdministrator(actor);

        switch (report) {
            case OVERVIEW:
                return new ConferenceOverviewCreator().runReport(dao, choice);
            case WAIT_LIST:
                return new WaitingListCreator().runReport(dao, choice);
            default:
                if (report.requiresSelection() && choice == null) {
                    throw new IllegalArgumentException("Select an item for this report.");
                }
                return dao.read(report, choice);
        }
    }

    private void requireAdministrator(User actor) {
        if (actor == null || actor.getRole() != Role.ADMIN) {
            throw new SecurityException("Administrator access is required.");
        }
    }
}
