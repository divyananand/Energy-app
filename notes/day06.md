# Day 6 – Building the endpoints

## Endpoints now working
- GET /api/regions
- GET /api/prices/latest?region=VIC1
- GET /api/prices?region=VIC1&from=2026-11-01&to=2026-11-02
- GET /api/best-hours?region=VIC1&days=30&weight=0.8

## Layers
```
Browser
   ↓
PriceController      ← reads the URL, checks inputs        (web layer)
   ↓
BestHoursScorer      ← the scoring maths                   (logic layer)
   ↓
PriceRepository      ← runs SQL                            (data layer)
   ↓
Postgres
```

| Layer | File | Job |
|-------|------|-----|
| Controller | PriceController | Maps URLs to methods, reads and validates `?params`, throws on bad input. Knows about HTTP, not SQL. |
| Error handler | ApiExceptionHandler | Turns every error into one JSON shape: `{"status", "error", "message"}`. Bad input → 400, no data → 404. |
| Scorer | BestHoursScorer | Pure function: normalises price and greenness to 0–1, blends them with `weight`, sorts best first. No Spring and no database, so it's unit tested in milliseconds. |
| Repository | PriceRepository | All SQL in one place. Uses `?` parameters (no SQL injection), converts UTC → Melbourne time for display. |
| Records | LatestPrice, PricePoint, PriceRange, HourStat, BestHours | The response shapes. Spring turns them into JSON. |

Same idea as the Python pipeline's extract / transform / load: one job per piece.

## Why the default weight is 0.8
- Most users open the app to save money, so price should count the most by default.
- Greenness still counts for 20%, so between two similarly cheap hours, the greener one wins.
- In practice cheap and green go together (midday solar pushes prices down), so 0.8 rarely gives a "dirty" answer.
- Users who care more about green power can lower the weight. `weight=0` = greenest only.

## Findings: best hours to charge (last 30 days of data, to 30 Nov 2026)

### VIC1 (weight 0.8)
| Rank | Hour | Avg price ($/MWh) | Avg renewable % | Score |
|------|------|-------------------|-----------------|-------|
| 1 | 15:00 | 26.49 | 64.5 | 0.98 |
| 2 | 13:00 | 33.03 | 66.4 | 0.95 |
| 3 | 14:00 | 31.67 | 65.4 | 0.95 |

Worst: 03:00 ($130.11, 37.7% renewable, score 0.00).
With weight=0 (greenest only), the top 3 move a little earlier: 12:00, 11:00, 13:00.

### SA1 (weight 0.8)
| Rank | Hour | Avg price ($/MWh) | Avg renewable % | Score |
|------|------|-------------------|-----------------|-------|
| 1 | 15:00 | −1.20 | 97.5 | 1.00 |
| 2 | 14:00 | −1.14 | 95.4 | 0.99 |
| 3 | 16:00 | 6.31 | 95.8 | 0.94 |

Worst: 01:00 ($132.86, 74.4% renewable, score 0.04).

### What this says
- Both regions say **2–4 pm** is the best time to charge: rooftop and utility solar peak there.
- SA's afternoon prices average **below zero**. You'd effectively be paid to charge.
- The worst hours are **overnight (1–3 am)**, not the 6 pm peak I expected. Once solar is gone, demand is met by wind and gas, and price spikes on low-wind nights pull the averages up.
- Price and greenness mostly agree, which is why weight 0.8 and weight 0 give similar top hours.

## Small design change
JSON fields are camelCase (Java convention): `avgPrice`, `avgRenewablePct`, `renewablePct`. Day 5 notes updated to match.

## Tests
`.\mvnw.cmd test` → Tests run: 4, Failures: 0, BUILD SUCCESS
- cheapAndGreenHourRanksFirst: the worked example (weight 0.8 → scores 1.00, 0.60, 0.00)
- weightZeroPicksGreenestEvenIfExpensive: proves weight changes the ranking
- sameValuesEverywhereDoesNotCrash: divide-by-zero edge case
- contextLoads (Spring default): app starts and connects to Postgres

## Interview line
"I built a layered Spring Boot API: controllers handle validation and errors, a repository runs parameterised SQL, and the scoring logic is a pure function with unit tests. The best-hours endpoint blends normalised price and renewable share with a user-adjustable weight."
