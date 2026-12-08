import io
import requests
import pandas as pd
from sqlalchemy import create_engine, MetaData, Table
from sqlalchemy.dialects.postgresql import insert
import time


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


def load(df,engine):
    metadata = MetaData()
    prices = Table("prices",metadata,autoload_with=engine)

    records = df.to_dict("records")
    stmt = insert(prices).values(records).on_conflict_do_nothing().returning(prices.c.region)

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


def main():
    # Create the database engine once
    engine = create_engine("postgresql+psycopg://postgres:devpass@localhost:5432/energy")

    # Define regions and get the last 12 months
    regions = ["VIC1", "SA1"]
    months = get_months()

    # Loop through each region and month
    for region in regions:
        for month in months:

            print(f"Processing {region} - {month}...")

            # Extract
            raw = extract(region, month)

            # Transform
            clean = transform(raw)

            # Load
            inserted = load(clean, engine)

            # Print progress
            print(f"{region} | {month} | {inserted} rows inserted")

            # Wait before the next download
            time.sleep(1)

    print("Pipeline completed successfully!")

    engine.dispose()


if __name__ == "__main__":
    main()