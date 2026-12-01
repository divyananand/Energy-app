import pandas as pd 
from sqlalchemy import create_engine

sa_data = pd.read_csv('../data/PRICE_AND_DEMAND_202610_SA1.csv')
vic_data = pd.read_csv('../data/PRICE_AND_DEMAND_202610_VIC1.csv')
sa_data.head()
vic_data.head()


data = pd.concat([sa_data, vic_data], ignore_index=True)    
print(data.head())
print(data.shape)

data["SETTLEMENTDATE"] = pd.to_datetime(data["SETTLEMENTDATE"])
data["SETTLEMENTDATE"] = data["SETTLEMENTDATE"].dt.tz_localize("Australia/Brisbane")
data["SETTLEMENTDATE"] = data["SETTLEMENTDATE"].dt.tz_convert("UTC")
print(data["SETTLEMENTDATE"].head())

data = data.rename(columns={
    "REGION": "region",
    "SETTLEMENTDATE": "settlement_date",
    "RRP": "rrp",
    "TOTALDEMAND": "total_demand"
})

data = data[["region", "settlement_date", "rrp", "total_demand"]]


engine = create_engine(
    "postgresql+psycopg://postgres:devpass@localhost:5432/energy"
)       

data.to_sql(
    name="prices",
    con=engine,
    if_exists="append",
    index=False
)

print(f"Successfully inserted {len(data)} rows into PostgreSQL.")