package com.divyan.api;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PriceRepository {

    private static final ZoneId MELBOURNE = ZoneId.of("Australia/Melbourne");

    private final JdbcTemplate jdbc;

    public PriceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> regions() {
        return jdbc.queryForList("SELECT DISTINCT region FROM prices ORDER BY region", String.class);
    }

    public Optional<LatestPrice> latest(String region) {
        String sql = """
            SELECT region, settlement_date, rrp, total_demand
            FROM prices
            WHERE region = ?
            ORDER BY settlement_date DESC
            LIMIT 1
            """;
        List<LatestPrice> rows = jdbc.query(sql, (rs, i) -> new LatestPrice(
                rs.getString("region"),
                toMelbourne(rs.getObject("settlement_date", OffsetDateTime.class)),
                rs.getBigDecimal("rrp"),
                rs.getObject("total_demand", Double.class)
        ), region);
        return rows.stream().findFirst();
    }

    public List<PricePoint> range(String region, OffsetDateTime from, OffsetDateTime to) {
        String sql = """
            SELECT p.settlement_date, p.rrp, p.total_demand, r.renewable_pct
            FROM prices p
            LEFT JOIN renewables r
              ON r.region = p.region AND r.interval_time = p.settlement_date
            WHERE p.region = ?
              AND p.settlement_date > ?
              AND p.settlement_date <= ?
            ORDER BY p.settlement_date
            """;
        return jdbc.query(sql, (rs, i) -> new PricePoint(
                toMelbourne(rs.getObject("settlement_date", OffsetDateTime.class)),
                rs.getBigDecimal("rrp"),
                rs.getObject("total_demand", Double.class),
                rs.getObject("renewable_pct", Double.class)
        ), region, from, to);
    }

    public List<HourStat> hourlyAverages(String region, int days) {
        String sql = """
            WITH latest AS (
              SELECT MAX(settlement_date) AS t FROM prices WHERE region = ?
            )
            SELECT
              EXTRACT(HOUR FROM p.settlement_date AT TIME ZONE 'Australia/Melbourne')::int AS hour,
              ROUND(AVG(p.rrp), 2) AS avg_price,
              ROUND(AVG(r.renewable_pct)::numeric, 1) AS avg_renewable_pct
            FROM prices p
            JOIN renewables r
              ON r.region = p.region AND r.interval_time = p.settlement_date
            CROSS JOIN latest
            WHERE p.region = ?
              AND p.settlement_date > latest.t - make_interval(days => ?)
            GROUP BY hour
            ORDER BY hour
            """;
        return jdbc.query(sql, (rs, i) -> new HourStat(
                rs.getInt("hour"),
                rs.getDouble("avg_price"),
                rs.getDouble("avg_renewable_pct"),
                0.0
        ), region, region, days);
    }

    private static OffsetDateTime toMelbourne(OffsetDateTime utc) {
        return utc.atZoneSameInstant(MELBOURNE).toOffsetDateTime();
    }
}
