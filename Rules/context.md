# CONTEXT.md — NetLink

## 1. What We Are Building

**NetLink** is a unified public transportation platform in **Pure Java** (JDK 17+, standard library only). A passenger can search routes, book and cancel tickets, get dynamic fares, pay digitally, and manage travel passes across **Bus, Metro, and Tram**.

Original problem statement: *CityConnect – Intelligent Public Transportation System. Build a unified transportation platform that enables passengers to search routes, book tickets, calculate fares, and manage journeys across buses, metro trains, and other public transport services.*

**Design challenge (the heart of the grade):** support different transport modes through common interfaces while allowing individual fare and booking rules.

## 2. Major Modules

1. Passenger and vehicle management
2. Route and schedule management
3. Ticket booking and cancellation
4. Dynamic fare calculation
5. Digital payments and travel passes

## 3. Assumed Defaults (change only if Vinay says so)

| Item | Default |
|---|---|
| Interface | Console menu (CLI) |
| Persistence | File-based, plain text/CSV via `java.nio.file` (in `data/` folder) |
| Modes | Bus, Metro, Tram |
| Currency | INR, `BigDecimal`, scale 2, `HALF_UP` |
| Concurrency | Thread-safe seat booking and wallet; demonstrated in tests |
| Tests | Self-written `TestRunner` (no JUnit) |
| Team | Solo |

## 4. Glossary

- **Stop**: a named location where vehicles halt.
- **Segment**: a direct link between two adjacent stops on one mode, with distanceKm and travelMinutes.
- **Route**: an ordered list of stops served by one mode (e.g. Metro Red Line).
- **Schedule**: departure times for a route (a list of `LocalTime` plus frequency).
- **Journey**: a passenger's full trip, one or more legs (transfers allowed).
- **Leg**: one ride on one vehicle between two stops.
- **Ticket**: a booked leg or journey with seat, fare, status.
- **Pass**: prepaid travel entitlement covering ride fares within validity and mode scope.

## 5. Business Rules

### 5.1 Fare rules (illustrative INR values; implement exactly)

**Bus** (stage-based): first 5 km = 10.00; each additional km (rounded up) = 2.00.
**Metro** (distance slabs):

| Distance | Fare |
|---|---|
| 0 to 2 km | 10.00 |
| >2 to 5 km | 20.00 |
| >5 to 12 km | 30.00 |
| >12 to 21 km | 40.00 |
| >21 km | 50.00 |

**Tram** (flat): 15.00 per leg.

**Time-of-day adjustments** (applied after base fare, via a decorator strategy):
- Peak hours are 08:00 to 10:00 and 17:00 to 20:00 (start inclusive, end exclusive).
- Bus and Tram: peak fare multiplier **1.20**.
- Metro: **10% off-peak discount** (multiplier 0.90 outside peak hours).

**Passenger category concessions** (applied last, on the adjusted fare):

| Category | Discount |
|---|---|
| ADULT | 0% |
| STUDENT | 25% |
| SENIOR | 40% |
| CHILD (under 5) | 100% (free) |

Fare order of operations: **base fare, then time-of-day multiplier, then category discount, then round HALF_UP to 2 decimals**. Minimum payable fare is 0.00 (never negative).

### 5.2 Booking rules

- A ticket can be booked only for a scheduled departure that has not yet departed.
- **Bus**: seat-numbered, capacity per vehicle (default 40). Booking assigns the lowest free seat or a requested free seat.
- **Metro**: capacity-based, no seat numbers (default 300 per train). Booking decrements available capacity.
- **Tram**: seat-numbered, capacity 30.
- Advance booking window: Bus 7 days, Metro 1 day, Tram 2 days.
- A full vehicle raises `SeatUnavailableException`. No overbooking, ever.
- Ticket statuses: `CONFIRMED`, `CANCELLED`, `COMPLETED`.

### 5.3 Cancellation and refund rules (time before departure)

| Mode | 2h or more | 30 min to under 2h | Under 30 min |
|---|---|---|---|
| Bus | 90% | 50% | 0% |
| Metro | 80% (1h or more) | 40% (15 min to under 1h) | 0% (under 15 min) |
| Tram | 75% (1h or more) | 0% | 0% |

Refunds go to the original payment method (wallet refund is instant; others are recorded as `REFUND_PENDING` in the transaction log). A cancelled ticket frees its seat/capacity immediately. A ticket already `CANCELLED` or `COMPLETED` cannot be cancelled again.

### 5.4 Payment rules

Methods: **UPI**, **Card**, **Wallet**, **Travel Pass**.
- UPI: valid ID format `name@bank`.
- Card: 16 digits passing the Luhn check; store only last 4 digits, never the full number.
- Wallet: balance never goes negative; top-up must be positive.
- Every payment produces a `Transaction` record (id, amount, method, status, timestamp).
- A failed payment must leave the seat unbooked (booking and payment succeed or fail together).

### 5.5 Travel pass rules

| Pass | Validity | Scope | Price |
|---|---|---|---|
| DAY | 1 day | ALL modes | 100.00 |
| WEEKLY | 7 days | ALL modes | 500.00 |
| MONTHLY | 30 days | ALL modes | 1500.00 |
| MONTHLY_METRO | 30 days | Metro only | 1000.00 |

- Rides inside pass validity and scope cost **0.00** (still need a seat/capacity booking).
- Expired passes are rejected with `PassExpiredException`.
- A passenger can hold several passes; the best matching active one is applied automatically.

### 5.6 Route search rules

- Network is a graph: stops are nodes, segments are weighted edges.
- Search criteria: `FASTEST` (min travel time), `CHEAPEST` (min total fare), `FEWEST_TRANSFERS`.
- Transfer penalty: **5 minutes** added per mode/route change. Transfers happen only at stops shared by both routes.
- Search returns the best journey plus up to 2 alternatives. No path returns an empty result, not an exception.

## 6. Seed Data (minimum for demo and tests)

**Stops (12):** Central, Airport, TechPark, University, OldTown, Lakeside, Market, Harbor, Stadium, Hillcrest, Greenfield, Junction.

**Routes:**
- Metro Red Line: Airport, TechPark, Central, OldTown, Harbor (distances 6, 4, 3, 5 km)
- Metro Blue Line: University, Central, Market, Stadium (4, 3, 6 km)
- Bus 101: Central, Market, Lakeside, Greenfield (2, 3, 4 km)
- Bus 202: TechPark, University, Junction, Hillcrest (3, 5, 7 km)
- Tram T1: OldTown, Market, Junction (3, 4 km)

Shared transfer stops: Central (Red/Blue/Bus 101), Market (Blue/Bus 101/T1), OldTown (Red/T1), TechPark (Red/Bus 202), University (Blue/Bus 202), Junction (Bus 202/T1).

Each route has departures every 15 minutes (Bus/Tram) or 10 minutes (Metro) from 06:00 to 22:00. Generate in code, do not hand-list.

**Passengers (5):** two ADULT, one STUDENT, one SENIOR, one CHILD, each with a wallet of 500.00.

## 7. Non-Goals

No GUI, no web, no real payment gateway, no database, no external libraries, no live GPS, no multi-city support.
