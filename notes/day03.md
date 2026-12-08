# Day 3: ETL pipeline and 12-month backfill

**Pipeline:** `scripts/pipeline.py` downloads AEMO price and demand CSVs for VIC1 and SA1 for the last 12 full months (Dec 2025 to Nov 2026). It converts NEM time to UTC and inserts with `ON CONFLICT DO NOTHING`.

**Results:**
- First run: all 24 files loaded with no errors. Months already loaded on Day 2 (VIC Sep and Oct, SA Oct) inserted 0 rows.
- `SELECT COUNT(*) FROM prices;` returned **210,240**, which is exactly 365 × 288 × 2.
- Second run: every file printed `0 rows inserted`, and the count stayed at 210,240.

**Gotcha:** The suggested `DATE_TRUNC('month', settlement_date)` query buckets in UTC. AEMO months start at 00:05 NEM time (UTC+10), which is 14:05 UTC the day before, so the first 10 hours of each month land in the previous month. That's why a "2025-11" row shows up. Grouping by `settlement_date AT TIME ZONE 'Australia/Brisbane'` fixes it. There is still a single "2026-12" interval: the 00:00 1 Dec timestamp, which closes the last 5-minute period of November.

## Monthly average price ($/MWh, NEM time)

| Month | SA | VIC |
|---|---|---|
| 2025-12 | 27.92 | 27.50 |
| 2026-01 | **152.25** | 38.55 |
| 2026-02 | 56.00 | 45.06 |
| 2026-03 | 52.81 | 44.74 |
| 2026-04 | 56.18 | 35.68 |
| 2026-05 | 77.48 | 64.76 |
| 2026-06 | 125.74 | 66.82 |
| 2026-07 | 95.88 | **70.35** |
| 2026-08 | 71.63 | 60.41 |
| 2026-09 | 37.70 | 36.82 |
| 2026-10 | 49.70 | 52.94 |
| 2026-11 | 75.34 | 74.64 |

## Which month was most expensive in each state, and why?

**SA: January 2026 ($152/MWh).** This is a summer heatwave effect, not a high everyday price. SA had 47 five-minute intervals at or above $5,000, mostly in the evening (around 6:30 to 9:30 pm on 6, 18 and 26 Jan). On 26 Jan the price sat near the $20,300 market cap for about 3 hours. Leave out those spikes and January averages only about $57, which is normal. Hot days push air-conditioning demand to its peak right as solar fades in the evening. SA is small, relies on gas and the interconnectors, and has little spare capacity, so a few tight evenings blow out the monthly average.

**VIC: July 2026 ($70/MWh), close to Nov ($75*), Jun ($67) and May ($65).** In winter, solar output is low and the days are short, so the cheap negative-price midday hours mostly go away (only about 11 to 16% of intervals are negative, versus about 30 to 40% in spring and summer). Heating demand is also high in the mornings and evenings, and wind can drop off for days. VIC's prices are higher across the whole month, not driven by a few spikes. SA shows the same winter pattern underneath (June $126, July $96).

*November's $74.64 is just above July's. In VIC, one spike to $11,196 lifts it. On a typical-interval basis, winter is the expensive season.*

**The pattern:** spring and early summer (Sep to Dec) are cheapest, because of lots of rooftop solar, mild temperatures and low demand. Winter is expensive in both states. SA also gets summer heatwave spikes because its grid is small.

## What does "idempotent" mean?

Running it once or running it many times leaves the same result. My pipeline is idempotent because the table has a primary key on `(region, settlement_date)` and the insert uses `ON CONFLICT DO NOTHING`. A second run tries to insert the same rows, and Postgres skips every one that already exists. Nothing gets duplicated and nothing breaks. That makes it safe to re-run after a crash or on a schedule without first cleaning up what's already there.
