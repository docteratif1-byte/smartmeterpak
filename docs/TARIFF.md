# Tariff data — how Smart Meter Pak estimates a bill

All rates live in one file: `core/src/main/resources/tariff/pk-tariff.json` (checked 20 Nov 2026). Each block names a `source` id; the `sources` list gives title, publisher, URL and date. Update the file and ship an app update when NEPRA changes rates.

## In force
| Component | Value | Source |
|---|---|---|
| Residential slabs, fixed charges per kW of sanctioned load | Lifeline ≤50: 3.95, 51–100: 7.74 (no fixed). Protected 1–100: 10.54 (+200/kW), 101–200: 13.01 (+300/kW). Un-protected 1–100: 22.44 (+275), 101–200: 28.91 (+300), 201–300: 33.10 (+350), 301–400: 36.46 (+400), 401–500: 38.95 (+500), 501–600: 40.22 (+675), 601–700: 41.85 (+675), >700: 47.20 (+675) | S.R.O. 279(I)/2026, 12 Feb 2026 (IESCO tariff guide) |
| Slab benefit | Protected: one previous slab. Un-protected and lifeline: whole bill at the slab reached | same |
| Protected | ≤200 units in each of the last 6 months | same |
| Residential TOU (≥5 kW) | Peak 46.85, off-peak 34.53; 675/kW on 50% of load | same |
| Commercial | <5 kW: 37.44 + Rs 1,000/month; ≥5 kW: 39.76 + 1,250/kW on 25% of load; TOU 43.82/35.15 | same |
| Minimum charge (lifeline) | Rs 75 single-phase, Rs 150 three-phase | same |
| F.C. surcharge | 3.23/unit; protected 1.43; lifeline 0 | NEPRA 2023 decision (The News) |
| Fuel adjustment (FPA) | +2.3673/unit (Sept 2026 fuel, November 2026 bills); not for lifeline; negative FPA not for protected | NEPRA, 6 Nov 2026 |
| Quarterly adjustment (QTA) | +0.5194/unit (Q2 CY2026, Sep–Nov 2026 bills); not for lifeline | S.R.O. 1501(I)/2026 |
| GST | 18%, rounded to whole rupees; FPA has its own GST line | Sales Tax Act 1990 |
| Electricity duty | 1.5% of energy + QTA (and of FPA). Off by default for Punjab/Islamabad companies (Punjab Electricity Duty Rules 2026 exempt homes), on for others; switch per meter | Punjab rules June 2026; Power Division July 2025 |
| Income tax (s.235) | Homes: 7.5% for non-filers when bill ≥ Rs 25,000. Shops: 10% up to Rs 20,000, then Rs 1,950 + 12% above; double for non-filers | ITO 2001 |
| Further tax / extra tax (unregistered shops) | 4%; extra 5%/7%/10%/12%/15%/17% by bill size | Sales Tax Act s.3(1A); FBR S.R.O. 1222(I)/2021 |
| PTV fee | Removed (Rs 0) | Power Division, July 2025 |

## Known gaps (flagged in the file)
- Protected F.C. surcharge: secondary sources disagree (Rs 1.43 vs Rs 0.43). 1.43 follows NEPRA's 2023 decision as reported. Difference on 200 units ≈ Rs 236.
- Pending: NEPRA is weighing FCA Rs 2.88 (October fuel, December bills) and QTA Rs 1.34 (Dec 2026–Feb 2027). Users can type new values in Settings.
- Announced, not notified: protected limit 200 → 250 units; subsidy moving to BISP from January 2027.
- Not modelled: retailer tax variants, meter rent defaults, arrears/late-payment surcharge, net metering (v1.1), day-proration of the energy charge across a rate change.

## Test against a real bill
LESCO, April 2026, un-protected, 2 kW, 228 units (Pakistan Observer, 18 May 2026): printed total Rs 11,029. The engine gives Rs 11,029 (`BillCalculatorTest.realLescoBillApril2026`).
