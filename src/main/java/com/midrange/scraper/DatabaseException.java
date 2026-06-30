package com.midrange.scraper;

import java.sql.SQLException;

public class DatabaseException extends ScraperException {
    public DatabaseException(SQLException ex) {
        super(ex);
    }
}
