# Day 5 – API design

## Rules for every endpoint
- JSON field names are camelCase (Java convention): avgPrice, avgRenewablePct, renewablePct.
- All endpoints are GET (read-only).
- Times in responses: Melbourne local time with offset, e.g. 2026-11-30T14:05:00+11:00
- Prices: $/MWh as in AEMO (c/kWh = $/MWh ÷ 10)
- Errors return: {"status": 400, "error": "Bad Request", "message": "region must be VIC1 or SA1"}

## 1. List regions
GET /api/regions
Response: ["VIC1", "SA1"]
SQL: SELECT DISTINCT region FROM prices ORDER BY region;

## 2. Latest price
GET /api/prices/latest?region=VIC1

| Param  | Required | Example |
|--------|----------|---------|
| region | yes      | VIC1    |

Response:
```json
{"region": "VIC1", "time": "2026-11-30T23:55:00+11:00", "price": 85.20, "demand": 4512.3}
```

SQL:
```sql
SELECT region, settlement_date, rrp, total_demand
FROM prices
WHERE region = ?
ORDER BY settlement_date DESC
LIMIT 1;
```

Errors: missing/unknown region -> 400

## 3. Prices over a time range (for a chart)
GET /api/prices?region=VIC1&from=2026-11-01&to=2026-11-02

| Param  | Required | Example    |
|--------|----------|------------|
| region | yes      | VIC1       |
| from   | yes      | 2026-11-01 |
| to     | yes      | 2026-11-02 |

Response:
```json
{
  "region": "VIC1",
  "from": "2026-11-01T00:00:00+11:00",
  "to": "2026-11-02T00:00:00+11:00",
  "points": [
    {"time": "2026-11-01T00:05:00+11:00", "price": 92.10, "demand": 4410.2, "renewablePct": 41.5},
    ...
  ]
}
```

SQL:
```sql
SELECT p.settlement_date, p.rrp, p.total_demand, r.renewable_pct
FROM prices p
LEFT JOIN renewables r
  ON r.region = p.region AND r.interval_time = p.settlement_date
WHERE p.region = ?
  AND p.settlement_date > ?
  AND p.settlement_date <= ?
ORDER BY p.settlement_date;
```

Errors: from after to -> 400; range longer than 7 days -> 400

## 4. Best hours to charge
GET /api/best-hours?region=VIC1&days=30&weight=0.8

| Param  | Required | Default | Meaning                                  |
|--------|----------|---------|------------------------------------------|
| region | yes      | –       | VIC1 or SA1                              |
| days   | no       | 30      | how many recent days to average (1–90)   |
| weight | no       | 0.8     | 1.0 = only price, 0.0 = only greenness   |

Response (24 rows, best first):
```json
{
  "region": "VIC1",
  "days": 30,
  "weight": 0.8,
  "hours": [
    {"hour": 12, "avgPrice": -8.40, "avgRenewablePct": 82.1, "score": 0.97},
    {"hour": 13, "avgPrice": -5.10, "avgRenewablePct": 79.4, "score": 0.94},
    ...
    {"hour": 18, "avgPrice": 210.30, "avgRenewablePct": 21.0, "score": 0.03}
  ]
}
```

SQL (averages only, scoring done in Java):
```sql
WITH latest AS (
  SELECT MAX(settlement_date) AS t FROM prices WHERE region = ?
)
SELECT
  EXTRACT(HOUR FROM p.settlement_date AT TIME ZONE 'Australia/Melbourne')::int AS hour,
  AVG(p.rrp)           AS avg_price,
  AVG(r.renewable_pct) AS avg_renewable_pct
FROM prices p
JOIN renewables r
  ON r.region = p.region AND r.interval_time = p.settlement_date
CROSS JOIN latest
WHERE p.region = ?
  AND p.settlement_date > latest.t - make_interval(days => ?)
GROUP BY hour
ORDER BY hour;
```

Score (in Java), across the 24 hours:
```
price_norm = (avg_price - min_price) / (max_price - min_price)
green_norm = (avg_renewable_pct - min_green) / (max_green - min_green)
score = weight * (1 - price_norm) + (1 - weight) * green_norm
```

Errors: unknown region, days outside 1–90, weight outside 0–1 -> 400
