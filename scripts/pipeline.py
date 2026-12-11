import io
import requests
import pandas as pd
from sqlalchemy import create_engine, MetaData, Table
from sqlalchemy.dialects.postgresql import insert
import time
import os
from pathlib import Path
from datetime import datetime, timedelta
from dotenv import load_dotenv
from openelectricity import OEClient
from openelectricity.types import MarketMetric


def extract(region, month):
    url = f"https://aemo.com.au/aemo/data/nem/priceanddemand/PRICE_AND_DEMAND_{month}_{region}.csv"
    response = requests.get(url, headers={"User-Agent": "Mozilla/5.0"}, timeout=30)
    response.raise_for_status()
    df = pd.read_csv(io.StringIO(response.text))
    return df


def transform(df):
    df = df.copy()

    df["SETTLEMENTDATE"] = pd.to_datetime(df["SETTLEMENTDATE"], format="%Y/%m/%d %H:%M:%S")
    df["SETTLEMENTDATE"] = df["SETTLEMENTDATE"].dt.tz_localize("Australia/Brisbane").dt.tz_convert("UTC")

    df = df.drop(columns=["PERIODTYPE"])
    df = df.rename(columns={
        "REGION": "region",
        "SETTLEMENTDATE": "settlement_date",
        "TOTALDEMAND": "total_demand",
        "RRP": "rrp",
    })

    return df


def load(df, engine, table_name):
    metadata = MetaData()
    table = Table(table_name, metadata, autoload_with=engine)

    # Missing values must go in as SQL NULL, not float NaN (NaN breaks AVG in Postgres)
    df = df.astype(object).where(df.notna(), None)
    records = df.to_dict("records")
    stmt = insert(table).values(records).on_conflict_do_nothing().returning(table.c.region)

    with engine.begin() as conn:
        result = conn.execute(stmt)
        inserted = len(result.fetchall())

    return inserted


def get_months():
    current_month = pd.Timestamp.now().to_period("M")

    last_month = current_month - 1

    months = pd.period_range(
        end=last_month,
        periods=12,
        freq="M"
    )

    return months.strftime("%Y%m").tolist()


def get_week_chunks(start, end, days=7):
    chunks = []
    current = start
    while current < end:
        chunk_end = min(current + timedelta(days=days), end)
        chunks.append((current, chunk_end))
        current = chunk_end
    return chunks


def extract_renewables(client, start, end):
    response = client.get_market(
        network_code="NEM",
        metrics=[MarketMetric.RENEWABLE_PROPORTION],
        interval="5m",
        date_start=start,
        date_end=end,
        primary_grouping="network_region",
    )

    # The API sends times in NEM time (+10:00), but to_pandas() drops the timezone.
    # Fail fast if the API ever reports a different offset.
    offset = response.data[0].network_timezone_offset
    if offset != "+10:00":
        raise ValueError(f"Expected NEM time (+10:00), API reported {offset}")

    return response.to_pandas(merge_metrics=True)


def transform_renewables(df):
    df = df[df["region"].isin(["VIC1", "SA1"])].copy()

    df["interval"] = pd.to_datetime(df["interval"])
    if df["interval"].dt.tz is None:
        # Naive = NEM time (checked in extract_renewables). Brisbane = UTC+10, no daylight saving.
        df["interval"] = df["interval"].dt.tz_localize("Australia/Brisbane")
    df["interval"] = df["interval"].dt.tz_convert("UTC")
    # Open Electricity stamps the START of each 5-min interval; AEMO (prices) stamps the END.
    # Standardise on AEMO's end-of-interval convention so joins on timestamp line up.
    df["interval"] = df["interval"] + pd.Timedelta(minutes=5)   # start -> end of interval

    df = df.rename(columns={
        "interval": "interval_time",
        "renewable_proportion": "renewable_pct",
    })
    return df[["region", "interval_time", "renewable_pct"]]


def run_renewables(engine, test=False):
    load_dotenv(Path(__file__).resolve().parent.parent / ".env", override=True)
    key = os.getenv("OPENELECTRICITY_API_KEY")

    chunks = get_week_chunks(datetime(2025, 12, 1), datetime(2026, 12, 1))
    if test:
        chunks = chunks[:2]

    with OEClient(api_key=key) as client:
        for start, end in chunks:
            try:
                raw = extract_renewables(client, start, end)
                clean = transform_renewables(raw)
                inserted = load(clean, engine, "renewables")
                print(f"renewables | {start.date()} -> {end.date()} | {inserted} rows inserted")
            except Exception as e:
                print(f"renewables | {start.date()} -> {end.date()} | FAILED: {e}")
            time.sleep(1)


def run_prices(engine):
    regions = ["VIC1", "SA1"]
    months = get_months()

    for region in regions:
        for month in months:
            print(f"Processing {region} - {month}...")
            raw = extract(region, month)
            clean = transform(raw)
            inserted = load(clean, engine, "prices")
            print(f"prices | {region} | {month} | {inserted} rows inserted")
            time.sleep(1)


def main():
    # Create the database engine once
    engine = create_engine("postgresql+psycopg://postgres:devpass@localhost:5432/energy")

    run_prices(engine)
    run_renewables(engine)

    print("Pipeline completed successfully!")

    engine.dispose()


if __name__ == "__main__":
    main()