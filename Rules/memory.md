# MEMORY.md — NetLink Living Log

> Freebuff reads this at the start of every phase and updates it at the end. Keep it short and factual. Append, never rewrite history. Entries are for decisions, state, and lessons, not for restating code.

## 1. Status Board

| Phase | Name | Status | Completed |
|---|---|---|---|
| 1 | Foundation | DONE (green) | 2026-11-27 |
| 2 | Network and Route Search | DONE (green) | 2026-11-27 |
| 3 | Dynamic Fare Engine | DONE (green) | 2026-11-27 |
| 4 | Booking and Cancellation | DONE (green) | 2026-11-27 |
| 5 | Payments and Travel Passes | DONE (green) | 2026-11-27 |
| 6 | Persistence and Seed Data | NOT STARTED | |
| 7 | Console UI, Integration and Polish | NOT STARTED | |

Status values: `NOT STARTED`, `IN PROGRESS`, `DONE (green)`, `PARTIAL (see notes)`.

**Current phase:** 6
**Last compiling state:** Phase 5 — 97 .java files compile clean with plain `javac -d out`
**Test status:** 81/81 cases pass, three consecutive full runs (`java -cp out netlink.test.TestRunner`, exit 0); header audit + line-6 package check clean on all 97 files

## 2. Locked Decisions (do not revisit without Vinay's approval)

- Project name: NetLink (origin: CityConnect problem statement)
- Pure Java, JDK 17+, standard library only. No Maven, Gradle, JUnit, or third-party jars.
- Root package `netlink`; layout in `architecture.json`.
- Modes: Bus, Metro, Tram.
- Money: `BigDecimal`, INR, scale 2, `HALF_UP`.
- Fare pipeline: base fare, then time-of-day multiplier, then category discount, then round.
- Per-mode rules live in Strategy classes chosen by Factories. No mode `if` chains in services.
- Console UI, CSV file persistence in `data/`.
- Every code file starts with the 5-line header (Role, Inputs, Output, Threats, Stack).
- Time-box: one prompt equals one phase, 15 to 25 minutes target, 40 minutes hard ceiling.

## 3. Assumptions Made (log any new one here)

Format: `[Phase N] assumption: why`

- [Setup] Interface is console and persistence is CSV files, because Vinay did not specify; swap only if he says so.
- [Setup] Rubric is unknown; the design emphasises interfaces, abstract classes, polymorphism, collections, custom exceptions, file I/O, and concurrency.
- [Phase 1] assumption: added `netlink.model.Validation` (static guard helpers) so null/blank/zero-capacity checks live in one place instead of being duplicated across Passenger, Stop, Segment, Route, Schedule and Vehicle.
- [Phase 1] assumption: `Assert.assertThrows` takes a `ThrowingRunnable` (throws Exception) rather than `Runnable`, because vehicle/route constructors throw checked `ValidationException`.
- [Phase 1] assumption: `SeatAllocation` also carries `quantity` and an `isSeatNumbered()` flag so Metro counted bookings and Bus/Tram seat bookings share one type.
- [Phase 1] assumption: `PassType` carries validityDays, price and metroOnly straight from context.md 5.5 so Phase 5 does not re-encode the table.
- [Phase 2] assumption: `Journey.getTravelMinutes()` = summed leg minutes + 5 per route change (the 43-minute Airport-Stadium figure), while `getTotalMinutes()` adds real waiting; both are exposed so neither number is guessed.
- [Phase 2] assumption: search tie-break ranks (criteria cost, transfers, raw minutes). For FASTEST the cost already contains the 5-minute penalty, so an equal cost means an equal weighted time and fewer transfers decides; for CHEAPEST raw minutes break the tie.
- [Phase 2] assumption: stop ids are the upper-cased stop names (`CENTRAL`, `TECH_PARK` would be `TECHPARK`); `SeedData.stopId(name)` is the single source of that mapping.
- [Phase 2] assumption: a reverse-direction ride boards at first-departure + cumulative minutes from the route's first stop, since schedules are generated from the first stop only (no separate reverse timetable).
- [Phase 3] assumption: CHEAPEST ranking prices candidates as ADULT, because `RouteSearchService.search` receives no Passenger; the category discount is uniform per journey, so ADULT ordering matches any single-category passenger.
- [Phase 3] assumption: a pass-covered leg is reported as `0.00` at scale 2 inside `FareBreakdown`, so the total is a plain sum of leg fares.
- [Phase 3] assumption: the zero-distance / null-departure guards in `FareCalculator` are unreachable through `Leg` (Phase 1 constructor already rejects them); the test therefore proves the `Leg` rejection, and the calculator keeps the guard for future callers.

## 4. Deviations From architecture.json

Format: `[Phase N] changed X to Y because Z`

- [Phase 1] pulled `netlink.booking.SeatAllocation` forward from Phase 4 because `Bookable.reserve()` returns it, so Phase 1 could not compile without it. Phase 4 must not recreate this class.
- [Phase 1] added `netlink.model.Validation` (not listed in architecture.json) for shared constructor-input guards; see Assumptions.
- [Phase 2] `netlink.network.LegCostEstimator` + `DistanceCostEstimator` (cost = distanceKm) added as the CHEAPEST edge weight; Phase 3 must replace the estimator with real fares and must not change RouteSearchService.
- [Phase 2] `RouteSearchService` builds its own `JourneyPlanner(graph)` instead of taking one as a constructor argument, keeping the public constructor to (graph, estimator).
- [Phase 2] `NetworkGraph.Edge` is a nested public class (architecture.json lists only NetworkGraph) because search and planner both need route/stops/distance per directed segment.
- [Phase 3] `FareStrategy` method is `fare(Leg)` rather than architecture.json's `baseFare(Leg)`, because decorators return adjusted (not base) fares and the interface is shared by both.
- [Phase 3] added `FareBreakdown` (record), `PassCoverage`, `NoPassCoverage` and `CheapestRanker` to `netlink.fare`; none are listed in architecture.json but each is required by the Phase 3 contract.
- [Phase 3] `FareCalculator` also exposes `legFare(Leg, PassengerCategory)` and `fareTotal(Journey, PassengerCategory)` so ranking can price without fabricating a Passenger; `fare(Journey, Passenger)` per spec remains the primary API.
- [Phase 3] `FareStrategyFactory(boolean registerDefaults)` added: a defaulted factory cannot produce an unregistered mode, and this constructor is the seam that makes that failure path testable.
- [Phase 3] supersedes the Phase 2 note about replacing the estimator: per the Phase 3 prompt the injected `LegCostEstimator` stays the Dijkstra heuristic (distance) and exact fares are used only for final CHEAPEST ranking. Limitation logged in the completion log.
- [Phase 5] architecture.json's `PassPayment` was replaced by `PassService implements PassCoverage` in `netlink.payment`, because pass coverage is a pricing decision (FareCalculator hook), not a payment instrument.
- [Phase 5] `Passenger` was edited to hold a `netlink.payment.WalletAccount` (new constructor with an opening balance); Phase 4's constructors still default to a 0.00 wallet.
- [Phase 5] `PassType` was rewritten with `durationDays`, `price` and `scope` (empty set = all modes); `getValidityDays`/`isMetroOnly` were removed because nothing referenced them.
- [Phase 5] `PaymentPort.refund` now declares `ValidationException` so an unknown reference can be reported as the Phase 5 prompt requires.
- [Phase 5] `PaymentMethod` gained a default `maskedInstrument()` so FAILED transactions carry the same mask as successful ones.
- [Phase 5] `WalletPayment(Clock)` learns a passenger's wallet from `pay` and refunds through that captured wallet, because `PaymentMethod.refund` receives only the original Transaction (no passenger registry exists until Phase 6).
- [Phase 4] `netlink.repository` (Repository, InMemoryRepository, TicketRepository) pulled forward from Phase 6 because BookingService must persist tickets; Phase 6 adds file persistence on top, not a replacement.
- [Phase 4] `PaymentPort` + `StubPaymentPort` stand in for Phase 5's PaymentService; BookingService already depends on the port, so Phase 5 only substitutes the implementation.
- [Phase 4] `netlink.service.VehicleLookup` + `InMemoryVehicleRegistry` (one vehicle per route by mode) added early because booking needs a vehicle per leg; Phase 6's VehicleService wraps this instead of replacing it.
- [Phase 4] added `seatingModel()`/`SeatingModel` and the abstract `AbstractBookingPolicy` (not in architecture.json) so window arithmetic and mode windows are written once; the three policy classes only declare mode plus model.
- [Phase 4] `PolicyFactory(boolean registerDefaults)` mirrors `FareStrategyFactory` so an unregistered mode is testable.
- [Phase 3] `RouteSearchService` gained a CHEAPEST branch (CHEAPEST + FASTEST paths, deduped, ranked by `CheapestRanker`, best + 2 alternatives) plus the `journeySignature` helper and the renamed private `searchPaths`; Dijkstra, ranking comparators and Phase 2 outputs are unchanged.

## 5. Known Issues and Lessons

Format: `[Phase N] issue: root cause: fix: standing check added`

(none yet)

## 6. Phase Completion Log

Add one block per finished phase, 5 lines max:

### Phase 1: Foundation (2026-11-27)
Built: 10 exceptions, 5 model enums, Identifiable/Bookable, Passenger, Stop, Segment, Route, Schedule, Validation, SeatAllocation, Vehicle/Bus/MetroTrain/Tram, Assert, TestRunner, 3 test classes.
Tests: 19/19 pass — per-mode reserve/release, full bus (41st) and full metro (301st) throw, taken seat throws, double release harmless, per-departure tracking, seat-range and constructor validation, 65/97 departure counts, 50-thread Bus test gives exactly 40 seats sold.
Notes: Vehicle keys capacity state per `LocalDateTime` in a `ConcurrentHashMap`, guarded by the per-departure monitor; numbered modes keep a seat→allocation map, Metro keeps an identity set so a repeated release frees nothing.
Remaining: none.

### Phase 2: Network and Route Search (2026-11-27)
Built: Leg, Journey, SearchCriteria, LegCostEstimator, DistanceCostEstimator, NetworkGraph (bidirectional edges), RouteSearchService (Dijkstra over (stop, route)), JourneyPlanner, SeedData network part, RouteSearchTests.
Tests: 28/28 pass — Airport-Stadium 43 min/1 transfer (38 raw + one penalty), Greenfield-Harbor 57 min picked over the equal-cost 2-transfer path, FEWEST_TRANSFERS 0 transfers, CHEAPEST valid, alternatives distinct and <=2 extra, isolated stop empty, same/unknown stop exceptions, leg chaining + 8 min wait at Central, all Phase 1 tests.
Notes: Seed graph = 12 stops, 5 routes, Metro 2 / Tram 3 / Bus 4 min per km (ceil, min 1); tie-break ranks (cost, transfers, minutes) because FASTEST cost already includes the 5-minute penalty.
Remaining: none.

```
### Phase N: Name (date)
Built: files/classes created
Tests: what passed (counts)
Notes: anything the next phase must know
Remaining: anything deferred, or "none"
```

### Phase 3: Dynamic Fare Engine (2026-11-27)
Built: FareStrategy + Bus/Metro/Tram strategies, FareDecorator + TimeOfDay/CategoryDiscount decorators, FareStrategyFactory (EnumMap registry), PassCoverage + NoPassCoverage, FareBreakdown record, FareCalculator (round once, scale 2 HALF_UP), CheapestRanker, FareTests.
Tests: 41/41 pass — every metro slab edge (2/2.01/5/5.01/12/12.01/21/21.01 km), bus 5/5.01/9 km, tram flat, peak edges 07:59/08:00/09:59/10:00/16:59/17:00/19:59/20:00, all categories, 10.05->7.5375->7.54 rounding, two-leg journey 54/40.50/60/57/0, pass-covered metro legs free with the bus leg charged, invalid inputs, TRAM registry override 20.00, 50 threads identical, CHEAPEST <= FASTEST on three seed pairs, all Phase 1/2 cases.
Notes: money never rounds inside a decorator, so `FareCalculator.round` is the single rounding point; the factory synchronises registry access, so register/forMode is thread-safe and the chain is stateless.
Limitation: CHEAPEST candidate generation still uses the distance heuristic, so only the final ranking is exact money; a path that is expensive per km but cheap per slab can be missed (widen the candidate set in a later phase if needed).
Remaining: none.

### Phase 4: Booking and Cancellation (2026-11-27)
Built: SeatingModel, BookingPolicy + AbstractBookingPolicy + Bus/Metro/Tram policies, CancellationPolicy + 3 tier policies, PolicyFactory, Ticket (TKT-000001 generator, synchronized cancel), PaymentPort + StubPaymentPort, VehicleLookup + InMemoryVehicleRegistry, Repository + InMemoryRepository + TicketRepository, BookingService, MutableClock, BookingTests, CancellationTests.
Tests: 60/60 pass — 7/1/2-day windows with +1 min rejection, departure at/before now, 10.00/27.00/15.00 totals, student 7.50, discontinuous/out-of-order/empty/null rejection, 40-seat full bus + 41st rejected + rebook after cancel, atomic multi-leg rollback, payment failure rollback, NO-CHARGE child ticket, bus 9.00/5.00/5.00/0.00, metro 21.60/10.80/10.80/0.00, tram 11.25/0.00, two-leg 43.20 and 32.40, mixed 30.60, double/wrong/unknown cancel guards, 50-thread booking exactly 40, 20-thread cancel exactly one refund, all Phase 1-3 cases.
Notes: seats are reserved per (vehicle, departure) for the whole run — no segment-level occupancy, so two passengers on one departure always take two seats even when their stop ranges do not overlap; booking does not re-verify a leg departure against the route timetable because legs come from JourneyPlanner. Cancellation rounds each leg refund before summing.
Remaining: none.

### Phase 5: Payments and Travel Passes (2026-11-27)
Built: PaymentType, TransactionKind, Transaction (TXN-000001), WalletAccount, PaymentMethod + UpiPayment/CardPayment/WalletPayment, PaymentFactory, PaymentService (PaymentPort), TransactionRepository, TravelPass (PASS-000001) + PassType rewrite, PassRepository, PassService (PassCoverage), Passenger wallet edit, PaymentTests, PassTests, PaymentBookingTests.
Tests: 81/81 pass three runs in a row — wallet invariants and sub-paisa rejection, 50-thread top-ups and capped debits, UPI/Card validation, Luhn plus reflection proof that no full PAN is stored, refund caps (10.00 max, 0.01 rejected), REFUND_PENDING for UPI/Card with untouched wallet, FAILED record with InsufficientBalance cause, pass products and validTo (Dec 2 / Dec 31), 5-of-20 pass purchases, coverage boundary 05:59 vs 06:00, best-pass choice, requireValid expiry, wallet booking/refund with CHARGE+REFUND records, free pass-covered booking, mixed MONTHLY_METRO ticket, declined payment releases seats, 10-of-20 concurrent bookings, all Phase 1-4 cases.
Notes: PaymentService keeps ONE saved method per passenger, so concurrent bookings by the same passenger share it; passes are time-based only (no ride counting); card numbers are never stored — only last 4 digits survive, and Phase 6 must persist only method type, masked instrument and UPI id; `WalletPayment` resolves refund wallets from the passengers it has charged in this process.
Remaining: none.

## 7. Next Action

Start Phase 6 (Persistence and Seed Data). Add FileStore/CsvCodec/DataLoader/DataSaver over the existing repositories, wrap `InMemoryVehicleRegistry` with VehicleService, and seed the 5 passengers with wallets. Persist transactions as method type + masked instrument (+ UPI id), never a PAN.
