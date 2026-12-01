# Day 1 — Price exploration (SA vs VIC, October 2026)

**Data:** AEMO `PRICE_AND_DEMAND_202610` for SA1 and VIC1. That's 5-minute intervals, 8,928 rows per state (31 days × 288).
**Times:** AEMO publishes in NEM time (AEST, UTC+10). I converted to Melbourne local time (AEDT from 4 Oct). Adelaide is 30 min behind Melbourne.
**Price:** RRP in $/MWh (wholesale spot price, not the retail price on a bill).

| | SA | VIC |
|---|---|---|
| Mean price | $49.70 | $52.94 |
| Median price | $58.00 | $55.52 |
| Std dev | 87.5 | 64.0 |
| Min | −$414.98 (11 Oct 13:10) | −$365.23 (11 Oct 13:10) |
| Max | **$3,210.98** (9 Oct 08:20) | $406.11 (5 Oct 07:25) |
| Weekday / weekend mean | $58.9 / $27.4 | $60.4 / $34.8 |
| Avg demand | 1,057 MW | 4,885 MW |

---

## 1. When is power cheapest in each state?

**Middle of the day, around 10 am to 5 pm, in both states.** That's the rooftop solar window.

- **SA:** the cheapest hours are 1–5 pm. The average price is *below zero* from about 11 am to 4 pm (the 4 pm hour averages −$28/MWh).
- **VIC:** the cheapest hours are 12–3 pm. The average stays just above zero (about $2–9), but the *median* is negative (about −$6), so a typical midday interval is negative.
- **Weekends are cheaper** in both states (SA's average roughly halves) because demand is lower.
- **Most expensive:** the evening peak, about 7–9 pm (around $95–100), when solar drops off and people get home.

## 2. How often does the price go negative, and at what times?

| | SA | VIC |
|---|---|---|
| Negative intervals | 2,933 / 8,928 = **32.9%** | 2,408 / 8,928 = **27.0%** |
| Days with at least one negative interval | 28 of 31 | 25 of 31 |

- **It's very common.** About one in three intervals in SA and one in four in VIC are negative.
- **When:** mostly from 8 am to 6 pm, peaking around 11 am to 4 pm. In SA, about 75–79% of all intervals between 12 and 4 pm were negative.
- **After about 6 pm it's rare.** VIC does get a small number overnight (1–7 am, about 45–60 per hour slot across the month), likely from wind. SA has fewer overnight.
- The deepest negative was on **Sunday 11 Oct at 13:10** in both states (SA −$415, VIC −$365). That combines a sunny weekend midday with low demand.

## 3. How are VIC and SA different?

- **Size:** VIC demand is about 4.6× SA's (about 4,900 MW vs 1,060 MW on average).
- **SA is more volatile:** its std dev is 87.5 vs 64.0. It has both the bigger spike ($3,211 vs $406) and the deeper midday dips.
- **SA's solar dip is stronger:** a higher share of intervals are negative, and its midday averages go fully negative. SA's *operational demand* even went negative (min −231 MW), meaning rooftop solar covered more than the whole grid load.
- **They move together but aren't identical:** the correlation is 0.69. Prices were within $1 of each other in only about 12% of intervals, which suggests the interconnector is often congested. SA was higher than VIC 56% of the time.
- **Averages are similar** (about $50 vs $53). The difference is in the *shape*: SA swings harder in both directions.

## Takeaways for the app
- "Run appliances 11 am to 4 pm" is a good default tip in both states, especially on weekends.
- "Avoid 6–9 pm" is the main warning.
- SA users need spike alerts more (rare but huge, e.g. $3k/MWh).
