package com.midrange.scraper.data;

import com.midrange.scraper.model.LastMessageProcessed;
import com.midrange.scraper.model.Page;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

import java.util.List;

@SuppressWarnings("SqlResolve")
@Slf4j
@Repository
public class HighWaterMarkRepositoryImpl implements HighWaterMarkRepository {

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final JdbcOperations jdbcOperations;

    @Autowired
    public HighWaterMarkRepositoryImpl(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        jdbcOperations = namedParameterJdbcTemplate.getJdbcOperations();
    }

    private static final String GET_LAST_MESSAGES = """
            SELECT listname,last_month,last_message
            FROM SCRAPE_DATA
            """;

    private static final RowMapper<LastMessageProcessed> lmpMapper = (rs, _) ->
            new LastMessageProcessed(rs.getString(1), rs.getInt(2), rs.getInt(3));

    @Override
    public List<LastMessageProcessed> getLastMessagesProcessed() {
        return namedParameterJdbcTemplate.query(GET_LAST_MESSAGES, lmpMapper);
    }

    private static final String GET_LAST_MESSAGE = """
            SELECT listname,last_month,last_message
            FROM SCRAPE_DATA
            where LISTNAME = :listname
            """;

    @Override
    public LastMessageProcessed getLastMessageProcessed(String list) {
        SqlParameterSource parms = new MapSqlParameterSource("listname", list);
        return namedParameterJdbcTemplate.query(GET_LAST_MESSAGE, parms, lmpMapper)
                                         .stream()
                                         .findFirst()
                                         .orElse(new LastMessageProcessed(list));
    }

    private static final String UPDATE_LAST_MESSAGE = """
            MERGE INTO SCRAPE_DATA AS target
            USING (VALUES (:listname, :month, :message)) AS source (listname, LAST_MONTH, LAST_MESSAGE)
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
        SqlParameterSource params = new MapSqlParameterSource()
                .addValue("listname", page.listname())
                .addValue("month", page.month())
                .addValue("message", page.messageNumber());

        namedParameterJdbcTemplate.update(UPDATE_LAST_MESSAGE, params);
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
        jdbcOperations.execute(DROP_SCHEMA);
        jdbcOperations.execute(CREATE_TABLE_SQL);
    }

    private static final String TRUNCATE_COMMAND = "TRUNCATE TABLE SCRAPE_DATA";

    @Override
    public void cleanDatabase() {
        log.info("Cleaning database");
        jdbcOperations.execute(TRUNCATE_COMMAND);
    }

}
