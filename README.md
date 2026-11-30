<p align="center">
  <img src="assets/logo.png" alt="NetLink logo" width="222">
</p>

<p align="center">
  <img src="assets/netlink-title.svg" alt="NETLINK" width="520">
</p>

<p align="center">
  <b>One platform for buses, metro and trams.</b><br>
  Search routes, book tickets, pay digitally and manage passes. Pure Java, zero dependencies.
</p>

---

# NetLink

NetLink is the CityConnect public transport platform: a console application, written in pure Java 17
with only the standard library, that lets a passenger search routes across Bus, Metro and Tram,
price and book tickets, cancel with a refund, pay from a wallet, UPI or card, and buy travel passes.
Data is stored as CSV files in a data folder, so state survives a restart.

The diagram below shows the demo transit network across Bus, Metro and Tram routes.

<p align="center"><img src="assets/network.svg" alt="NetLink demo network" width="100%"></p>

## Requirements

- JDK 17 or newer (`javac` and `java` on the PATH)
- No Maven, Gradle, JUnit or third-party jars

## Build, run, test

```
javac -d out $(find src -name "*.java")
java -cp out netlink.Main data
java -cp out netlink.test.TestRunner
```

On Windows PowerShell, compile with:

```
javac -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
```

Scripts (they change to the project root themselves):

```
scripts/run.sh [data-folder]
scripts/test.sh
scripts\run.bat [data-folder]
scripts\test.bat
```

The data folder defaults to `data` and is created on first run. The program exits 0 on a normal exit
or when input closes, and 1 when the data folder cannot be read.

## Menu tour

1. **Passenger**: list passengers, register one, select one by id, add money to the wallet, choose a
   payment method (Wallet, UPI, Card). Selecting a passenger is enough to act as them; there is no password.
2. **Search and Schedules**: pick an origin and destination from a numbered stop list, a criteria
   (Fastest, Cheapest, Fewest transfers) and a start time. Up to three journey options are shown with
   routes, times, minutes, transfers and the fare for the selected passenger. The same menu shows the
   next departures for a route at a stop and the route list.
3. **Book a Ticket**: runs the same search, shows a per-leg fare breakdown and the payment method,
   asks for confirmation, then prints a receipt with the ticket id, seats, total paid, payment
   reference and the wallet balance.
4. **My Tickets and Cancel**: lists the passenger's tickets, shows one in detail, and cancels one
   after confirmation with the refund amount and the new wallet balance.
5. **Travel Passes**: pass catalogue, purchase with confirmation, and the passenger's passes with
   their validity window and active/expired status.

## Project layout

```
src/netlink/            Main (entry point)
src/netlink/model/      domain objects and enums
src/netlink/network/    graph, Dijkstra search, journey planner, seed network
src/netlink/fare/       fare strategies, decorators, factory, calculator, cheapest ranker
src/netlink/booking/    booking/cancellation policies, Ticket, PaymentPort, BookingService
src/netlink/payment/    wallet, UPI/card/wallet methods, PaymentService, passes
src/netlink/repository/ in-memory repositories
src/netlink/persistence/ CSV codec, atomic file store, loader, saver, seed data
src/netlink/service/    passenger/vehicle/schedule services and the ServiceRegistry facade
src/netlink/ui/         console IO, tables, menus
src/netlink/test/       TestRunner and the hand-written test classes
scripts/                run and test scripts
```

## Design patterns

The diagram below shows how the UI, services, repositories and persistence layers connect.

<p align="center"><img src="assets/architecture.svg" alt="NetLink architecture" width="100%"></p>

| Pattern | Where | Why |
|---|---|---|
| Strategy | `FareStrategy` (Bus/Metro/Tram), `BookingPolicy`, `CancellationPolicy`, `PaymentMethod` | Per-mode rules are separate classes chosen at runtime; no `if (mode == ...)` chains in services |
| Decorator | `FareDecorator`, `TimeOfDayFareDecorator`, `CategoryDiscountDecorator` | Time-of-day pricing and concessions wrap the base fare without touching the strategy |
| Factory | `FareStrategyFactory`, `PolicyFactory`, `PaymentFactory` | Registries keyed by enum; a new mode or instrument is a registration, not a service edit |
| Repository | `Repository<T>`, `InMemoryRepository`, the concrete repositories | Uniform save/find/delete over an in-memory map, ready for file persistence |
| Facade | `ServiceRegistry` | One object wires repositories and services and exposes the app-level actions |
| Interfaces | `Bookable`, `Identifiable`, `LegCostEstimator`, `PassCoverage`, `VehicleLookup`, `PaymentPort` | Small contracts keep the services testable and the dependencies one-way |
| Singleton-ish | `InMemoryVehicleRegistry` via `ServiceRegistry` | One vehicle per route is created and shared; the registry itself is injected, not global |

## Rules at a glance

The diagram below traces the booking, payment, cancellation and pass flow.

<p align="center"><img src="assets/booking-flow.svg" alt="NetLink booking flow" width="100%"></p>

**Fares**: Bus first 5 km 10.00 then 2.00 per additional km (rounded up); Metro slabs 10/20/30/40/50
for 0-2, 2-5, 5-12, 12-21 and above 21 km; Tram flat 15.00.
**Time of day**: peak 08:00-10:00 and 17:00-20:00 (start inclusive, end exclusive) charges Bus and Tram
1.20 and gives Metro 0.90 outside peak. **Concessions**: Student 25%, Senior 40%, Child free.
Fares are Base, then time multiplier, then concession, then one HALF_UP rounding to 2 decimals.

**Booking windows**: Bus 7 days, Metro 1 day, Tram 2 days.
**Refunds**: Bus 90% from 2 hours, 50% from 30 minutes; Metro 80% from 1 hour, 40% from 15 minutes;
Tram 75% from 1 hour; otherwise none.
**Passes**: Day 100.00, Weekly 500.00, Monthly 1500.00 (all modes), Monthly Metro 1000.00 (Metro only).
Rides inside an active pass are 0.00 but still need a seat.

## Data and persistence

`passengers.csv`, `tickets.csv`, `ticket_legs.csv`, `passes.csv` and `transactions.csv` live in the data
folder, each with a header row. Every successful change is flushed immediately; each file is written to
a unique temporary file and moved into place atomically, so a reader never sees a half-written file.
Startup loads the files and re-reserves seats for confirmed tickets, reporting unreadable rows as
`file:line reason` warnings instead of failing. Card numbers are never stored: only `****` plus the
last four digits appear, and a saved card method falls back to Wallet after a restart.

## Tests

`netlink.test.TestRunner` runs the hand-written suite: vehicles and seat concurrency, schedules,
route search, fares, booking and refund tiers, payments and wallets, passes, persistence round trips,
the console menus driven by scripted input, and an end-to-end demo across restarts. It prints PASS/FAIL
per case, a final tally, and exits 1 if anything failed.

## Assumptions and limitations

- Console only, no GUI or web front end.
- No authentication: selecting a passenger id is enough to act as that passenger.
- A seat is held for the whole vehicle run; overlapping stop ranges are not tracked separately.
- Nothing marks tickets COMPLETED automatically after departure.
- Writes are atomic per file, not across files, so a crash between two files can leave them out of step.
- Routes and vehicles are rebuilt from seed data on every start; changing the seed network between runs
  makes old tickets orphaned (they are reported, not loaded).
- A saved card method is stored as Wallet, so payment after a restart uses the wallet while old card
  charges stay refundable as `REFUND_PENDING`.
- Console output is ASCII only, so money prints as `Rs 10.00`.
