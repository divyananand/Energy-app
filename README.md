# Energy App

Electricity price and renewables data for VIC and SA (Australia's NEM), loaded into Postgres.

## Data sources

| Table | Source | Script |
|---|---|---|
| `prices` | AEMO price and demand CSVs | `scripts/pipeline.py` (`run_prices`) |
| `renewables` | Open Electricity API, renewable proportion | `scripts/pipeline.py` (`run_renewables`) |

Both tables use a primary key on `(region, <timestamp>)` and load with `ON CONFLICT DO NOTHING`, so re-running the pipeline is safe (idempotent).

## Timestamp convention

**All timestamps are UTC and mark the END of the 5-minute interval (AEMO convention).**

Open Electricity stamps the start of each interval, so the pipeline adds 5 minutes when loading renewables. This keeps the tables aligned, so you can join directly on `region` and timestamp. Show local time with `AT TIME ZONE 'Australia/Melbourne'`.

## Setup

Put your API key in `.env` (git ignores this file):

```
OPENELECTRICITY_API_KEY=your_key
```

Run the pipeline: `python scripts/pipeline.py`
