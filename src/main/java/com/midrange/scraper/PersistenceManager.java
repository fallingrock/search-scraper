package com.midrange.scraper;

import module java.sql;
import com.midrange.scraper.model.LastMessageProcessed;
import com.midrange.scraper.model.Page;
import lombok.Cleanup;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

@Slf4j
public class PersistenceManager {
    public static final String DROP_SCHEMA = "DROP TABLE IF EXISTS SCRAPE_DATA";
    private static final String H2_DB_URL = "jdbc:h2:./listinfo;DB_CLOSE_ON_EXIT=FALSE";
    public static final String TRUNCATE_COMMAND = "TRUNCATE TABLE SCRAPE_DATA";

    private final Connection connection;

    private final Indexer indexer;

    public PersistenceManager(Indexer indexer) {
        this.indexer = indexer;
        try {
            connection = DriverManager.getConnection(H2_DB_URL);
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    private static final String CREATE_TABLE_SQL = """
                create table SCRAPE_DATA (
                LISTNAME     CHARACTER VARYING(32) not null,
                LAST_MONTH   INTEGER               not null,
                LAST_MESSAGE INTEGER               not null,
                LAST_UPDATE  TIMESTAMP default CURRENT_TIMESTAMP,
                constraint SCRAPE_DATA_PK primary key (LISTNAME)
            );
            """;

    public void create() {
        log.atInfo().log("Creating DB");
        try (var stmt = connection.createStatement()) {
            stmt.execute(DROP_SCHEMA);

            stmt.execute(CREATE_TABLE_SQL);
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
        log.atInfo().log("DB Created");
    }

    private static final String GET_LAST_MESSAGES = """
            SELECT listname,last_month,last_message
            FROM SCRAPE_DATA
            """;

    public List<LastMessageProcessed> getLastMessagesProcessed() {
        List<LastMessageProcessed> lastMessageProcessed = new ArrayList<>();

        try (var stmt = connection.createStatement()) {
            @Cleanup var rs = stmt.executeQuery(GET_LAST_MESSAGES);

            while (rs.next()) {
                lastMessageProcessed.add(new LastMessageProcessed(rs.getString(1), rs.getInt(2), rs.getInt(3)));
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }

        return lastMessageProcessed;
    }

    private static final String GET_LAST_MESSAGE = """
            SELECT last_month,last_message
            FROM SCRAPE_DATA
            where LISTNAME = ?
            """;

    public LastMessageProcessed getLastMessageProcessed(String list) {
        LastMessageProcessed lastMessageProcessed;

        try (var stmt = connection.prepareStatement(GET_LAST_MESSAGE)) {
            stmt.setString(1, list);
            @Cleanup var rs = stmt.executeQuery();
            if (rs.next()) {
                lastMessageProcessed = new LastMessageProcessed(list, rs.getInt(1), rs.getInt(2));
            } else {
                lastMessageProcessed = new LastMessageProcessed(list, 0, 0);
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }

        return lastMessageProcessed;
    }

    private static final String UPDATE_LAST_MESSAGE = """
            MERGE INTO SCRAPE_DATA AS target
            USING (VALUES (?, ?, ?)) AS source (listname, LAST_MONTH, LAST_MESSAGE)
            ON target.listname = source.listname
            WHEN NOT MATCHED THEN
                INSERT (listname, LAST_MONTH, LAST_MESSAGE)
                VALUES (source.listname, source.LAST_MONTH, source.LAST_MESSAGE)
            WHEN MATCHED AND (source.LAST_MONTH > target.LAST_MONTH OR
                             (source.LAST_MONTH = target.LAST_MONTH AND
                              source.LAST_MESSAGE > target.LAST_MESSAGE)) THEN
                UPDATE SET
                    target.LAST_MONTH = source.LAST_MONTH,
                    target.LAST_MESSAGE = source.LAST_MESSAGE;
            """;

    private PreparedStatement updateLastMessageProcessed;

    public void setLastMessageProcessed(Page page) {
        try {
            if (updateLastMessageProcessed == null) {
                updateLastMessageProcessed = connection.prepareStatement(UPDATE_LAST_MESSAGE);
            }

            updateLastMessageProcessed.setString(1, page.listname());
            updateLastMessageProcessed.setInt(2, page.month());
            updateLastMessageProcessed.setInt(3, page.messageNumber());
            if (updateLastMessageProcessed.executeUpdate() > 0) {
                log.atDebug().log("Updated last message processed for {} to {}/{}",
                        page.listname(), page.month(), page.messageNumber());
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    public void cleanDatabase() {
        log.atInfo().log("Cleaning database");
        try {
            try (var stmt = connection.createStatement()) {
                stmt.execute(TRUNCATE_COMMAND);
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    public void shutdown() {
        try {
            if (indexer.showInfo()) {
                log.atInfo().log("Shutting down DB");
            }
            if (updateLastMessageProcessed != null) {
                updateLastMessageProcessed.close();
            }

            connection.close();
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }
}
