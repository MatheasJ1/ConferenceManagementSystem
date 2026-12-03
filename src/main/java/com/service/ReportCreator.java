package com.service;

import DAO.ReportDAO;
import DAO.ReportDAO.Choice;
import java.sql.SQLException;
import java.util.List;
/* gives strategy a defined place in the code. if we decide to add extra stuff or configure more, we can implement it without changing report behaviour*/
abstract class ReportCreator {
    final List<List<String>> runReport(ReportDAO dao, Choice choice)
            throws SQLException {
        ReportStrategy strategy = createStrategy();
        return strategy.run(dao, choice);
    }

    protected abstract ReportStrategy createStrategy();
}

final class ConferenceOverviewCreator extends ReportCreator {
    @Override
    protected ReportStrategy createStrategy() {
        return new ConferenceOverviewStrategy();
    }
}

final class WaitingListCreator extends ReportCreator {
    @Override
    protected ReportStrategy createStrategy() {
        return new WaitingListStrategy();
    }
}