package com.midrange.scraper.data;

import com.midrange.scraper.model.LastMessageProcessed;
import com.midrange.scraper.model.Page;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.util.List;

@SuppressWarnings("SqlResolve")
@Slf4j
@Repository
public class HighWaterMarkRepositoryImpl implements HighWaterMarkRepository {

    private final JdbcTemplate jdbcTemplate;

    @Autowired
    public HighWaterMarkRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final String GET_LAST_MESSAGES = """
            SELECT listname,last_month,last_message
            FROM SCRAPE_DATA
            """;

    private static final RowMapper<LastMessageProcessed> lmpMapper = (ResultSet rs, int _) ->
            new LastMessageProcessed(rs.getString(1), rs.getInt(2), rs.getInt(3));

    @Override
    public List<LastMessageProcessed> getLastMessagesProcessed() {
        return jdbcTemplate.query(GET_LAST_MESSAGES, lmpMapper);
    }

    private static final String GET_LAST_MESSAGE = """
            SELECT listname,last_month,last_message
            FROM SCRAPE_DATA
            where LISTNAME = ?
            """;

    @Override
    public LastMessageProcessed getLastMessageProcessed(String list) {
        List<LastMessageProcessed> onlyOneExpected = jdbcTemplate.query(GET_LAST_MESSAGE, lmpMapper, list);

        return onlyOneExpected.stream()
                              .findFirst()
                              .orElse(new LastMessageProcessed(list, 0, 0));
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


    @Override
    public void setLastMessageProcessed(@NonNull Page page) {
        jdbcTemplate.update(UPDATE_LAST_MESSAGE, page.listname(), page.month(), page.messageNumber());
    }

    private static final String DROP_SCHEMA = "DROP TABLE IF EXISTS SCRAPE_DATA";

    private static final String CREATE_TABLE_SQL = """
                create table SCRAPE_DATA (
                LISTNAME     CHARACTER VARYING(32) not null,
                LAST_MONTH   INTEGER               not null,
                LAST_MESSAGE INTEGER               not null,
                LAST_UPDATE  TIMESTAMP default CURRENT_TIMESTAMP,
                constraint SCRAPE_DATA_PK primary key (LISTNAME)
            );
            """;

    @Override
    public void create() {
        jdbcTemplate.execute(DROP_SCHEMA);
        jdbcTemplate.execute(CREATE_TABLE_SQL);
    }

    private static final String TRUNCATE_COMMAND = "TRUNCATE TABLE SCRAPE_DATA";

    @Override
    public void cleanDatabase() {
        log.atInfo()
           .log("Cleaning database");
        jdbcTemplate.execute(TRUNCATE_COMMAND);
    }

}
