# Day 4: Renewables from the Open Electricity API

## Exploration (notebooks/day04_explore.ipynb)

- **Columns:** `interval`, `region`, `renewable_proportion`
- **288 rows per region per day** (5-minute intervals). Regions: NSW1, QLD1, SA1, TAS1, VIC1.
- **Values are %** (0 to 100+). Above 100% means the region makes more renewable power than it uses and exports the rest. On 1 Nov 2026 the range was 11.7 to 153.31.
- **SA peaked at 23:30**, probably wind (it's night, so it can't be solar).

## Timezone answer

`df["interval"].dt.tz` printed **None**: the DataFrame has no timezone.

The raw API response *does* carry one. Each timestamp is `+10:00` and the response says `network_timezone_offset = "+10:00"`, which is NEM time (AEST, with no daylight saving). The SDK's `to_pandas()` drops it. So in the pipeline:

- `extract_renewables` **fails fast** if the API ever reports an offset other than `+10:00`.
- `transform_renewables` localizes naive times to `Australia/Brisbane` (UTC+10, no DST), the same as the AEMO prices, and then converts to UTC.

Check: the first stored row is `2025-11-30 14:00 UTC` = `2025-12-01 00:00` NEM time. ✅

## Midday solar bump in VIC?

**Yes.** VIC's average renewable share climbs from about 38% overnight to about **61% at 12 to 1 pm**, then falls back after 4 pm. That's rooftop and utility solar. SA has the same shape on top of a high wind baseline (70% overnight → 86% at midday).

## Pipeline

- `load(df, engine, table_name)` is now one loader for both tables (`prices`, `renewables`), with `ON CONFLICT DO NOTHING`.
- Renewables are fetched in 7-day chunks (53 chunks = 53 credits) for 1 Dec 2025 to 1 Dec 2026.
- Results: **105,120 rows per region** (365 × 288), the same as prices. Re-running inserts 0 rows (idempotent ✅).
- **Gotcha:** 49 intervals came back empty from the API. pandas wrote them as float `NaN`, and Postgres stored `'NaN'` instead of `NULL`. In Postgres, `AVG` over a column with any `NaN` gives `NaN`, so whole hours of the analysis broke. Fix: `load()` now turns NaN into `None` (SQL `NULL`) before inserting, and the existing rows were updated to `NULL`.

## The big question: when is power both cheap and green?

Average by hour of day (Melbourne local time), Dec 2025 to Nov 2026:

| Hour | SA $/MWh | SA renew % | VIC $/MWh | VIC renew % |
|---|---|---|---|---|
| 0 | 84.97 | 70.4 | 64.64 | 38.7 |
| 3 | 76.97 | 70.1 | 57.09 | 37.6 |
| 6 | 94.48 | 73.5 | 64.93 | 39.6 |
| 7 | 122.61 | 71.7 | 61.80 | 42.5 |
| 9 | 39.98 | 76.6 | 29.88 | 52.1 |
| 11 | 16.12 | 85.0 | 19.55 | 59.3 |
| 12 | 13.27 | 86.2 | 17.49 | **60.8** |
| 13 | 12.21 | **86.3** | **16.06** | 60.6 |
| 14 | **11.92** | 86.1 | 17.03 | 59.4 |
| 16 | 36.54 | 80.8 | 45.91 | 52.9 |
| 18 | 83.05 | 67.1 | 75.88 | 48.1 |
| 19 | 126.69 | 65.2 | **91.23** | 46.2 |
| 20 | **192.14** | **64.8** | 82.32 | 44.5 |
| 21 | 154.50 | 65.3 | 77.12 | 43.0 |

**Cheapest AND greenest:**
- **VIC: 11 am to 3 pm.** About $16 to $20/MWh and about 60% renewable. 1 pm is the cheapest hour, 12 pm the greenest.
- **SA: 11 am to 3 pm.** About $12 to $16/MWh and about 86% renewable. 2 pm is the cheapest hour, 1 pm the greenest.

**Worst (expensive and dirty):**
- **SA: 7 to 10 pm.** It peaks at 8 pm with $192/MWh at the lowest renewable share of the day (64.8%). There's also a smaller morning spike at 7 am ($123).
- **VIC: 6 to 9 pm.** It peaks at 7 pm with $91/MWh at about 46% renewable. Overnight is the dirtiest time (about 38%) but only mid-priced (about $55 to $65).

**Is cheap = green?** **Mostly yes, but not always.**
- Across all intervals, price and renewable % are negatively correlated: VIC −0.41 and SA −0.15 (raw). Capping price spikes at $300 gives VIC −0.69 and SA −0.60. The weak raw SA number comes from a few huge spikes (up to the $20k cap) adding noise.
- When SA is ≥100% renewable, the average price is $17.71. When it's <30% renewable, the average price is $248.54.
- Exceptions: VIC overnight is the *dirtiest* time but not the most expensive, because demand is low. The evening peak is the most expensive because demand is high just as solar disappears. So price follows **demand minus renewables**, not renewables alone.

## Timestamp convention: start vs end of interval

**Rule for the whole database: all timestamps are UTC and mark the END of the 5-minute interval (AEMO convention).**

- **Confirmed, not assumed:** before the fix, renewables began at `2025-12-01 00:00` NEM time and prices at `00:05`. The notebook's 1 Nov request also began at 00:00. So Open Electricity stamps the *start* of each interval and AEMO stamps the *end*.
- **Why it matters:** joining on equal timestamps paired each price with the renewables from the *next* 5 minutes. In a forecasting model, that leaks the future into the past and makes the model look better than it really is.
- **Fix 1 (pipeline):** `transform_renewables` adds `+ 5 minutes` after converting to UTC, so future loads are end-stamped.
- **Fix 2 (existing rows):** shifted in place in one transaction, with no re-download: `DROP CONSTRAINT renewables_pkey` → `UPDATE ... + INTERVAL '5 minutes'` → `ADD PRIMARY KEY`. The key has to be dropped first, because the row-by-row check would treat 10:00 → 10:05 as a clash with the 10:05 row that hasn't moved yet.
- **Proof:** re-running the pipeline (first 2 chunks + last chunk) inserted **0 rows**, so the shifted rows match exactly what the pipeline now produces. Both tables now run `2025-12-01 00:05` → `2026-12-01 00:00` NEM time, and the join matches **all 210,240 rows** (before: 210,238). The hourly averages above are after the fix; they moved by only about 0.1 to 0.5 points.
- Queries stay simple: `ON p.region = r.region AND p.settlement_date = r.interval_time`, with no `+ INTERVAL` workarounds.
