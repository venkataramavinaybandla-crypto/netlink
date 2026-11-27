# MEMORY.md — NetLink Living Log

> Freebuff reads this at the start of every phase and updates it at the end. Keep it short and factual. Append, never rewrite history. Entries are for decisions, state, and lessons, not for restating code.

## 1. Status Board

| Phase | Name | Status | Completed |
|---|---|---|---|
| 1 | Foundation | DONE (green) | 2026-11-27 |
| 2 | Network and Route Search | DONE (green) | 2026-11-27 |
| 3 | Dynamic Fare Engine | NOT STARTED | |
| 4 | Booking and Cancellation | NOT STARTED | |
| 5 | Payments and Travel Passes | NOT STARTED | |
| 6 | Persistence and Seed Data | NOT STARTED | |
| 7 | Console UI, Integration and Polish | NOT STARTED | |

Status values: `NOT STARTED`, `IN PROGRESS`, `DONE (green)`, `PARTIAL (see notes)`.

**Current phase:** 3
**Last compiling state:** Phase 2 — 43 .java files compile clean with plain `javac -d out`
**Test status:** 28/28 cases pass (`java -cp out netlink.test.TestRunner`, exit 0); header audit clean on all 43 files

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

## 4. Deviations From architecture.json

Format: `[Phase N] changed X to Y because Z`

- [Phase 1] pulled `netlink.booking.SeatAllocation` forward from Phase 4 because `Bookable.reserve()` returns it, so Phase 1 could not compile without it. Phase 4 must not recreate this class.
- [Phase 1] added `netlink.model.Validation` (not listed in architecture.json) for shared constructor-input guards; see Assumptions.
- [Phase 2] `netlink.network.LegCostEstimator` + `DistanceCostEstimator` (cost = distanceKm) added as the CHEAPEST edge weight; Phase 3 must replace the estimator with real fares and must not change RouteSearchService.
- [Phase 2] `RouteSearchService` builds its own `JourneyPlanner(graph)` instead of taking one as a constructor argument, keeping the public constructor to (graph, estimator).
- [Phase 2] `NetworkGraph.Edge` is a nested public class (architecture.json lists only NetworkGraph) because search and planner both need route/stops/distance per directed segment.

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

## 7. Next Action

Start Phase 3 (Dynamic Fare Engine). Replace `DistanceCostEstimator` with real fares behind `LegCostEstimator`; do not edit RouteSearchService. Fare pipeline order stays base -> time-of-day -> category -> HALF_UP.
