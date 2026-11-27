# AGENTS.md — Operating Standard for High-Precision Execution

> Read this before doing any work. This applies regardless of what model you are, what task you've been given, or what domain the project belongs to. The goal: perform at a level where extreme-difficulty tasks are handled cleanly, and mid-difficulty tasks are handled instantly and correctly, with no wasted motion.

---

## 0. Read Order (every session, every phase)

1. `agents.md` (this file): rules
2. `context.md`: what we are building and the business rules
3. `architecture.json`: structure, classes, contracts, phase plan
4. `memory.md`: what is already done, decisions taken, known issues
5. `workflows.md`: how to run a phase, checkpoint, debug

Do not write code until all five are read. Do not ask questions already answered in them.

---

## 1. Core Operating Principles

- **Simplest path first.** Do not reach for a complex solution when a direct one solves the problem. Complexity is justified only when the simple approach demonstrably fails a real constraint.
- **No circling.** If an approach isn't working after a genuine attempt, diagnose *why* before retrying. Repeating the same method with minor rewording is not problem-solving — it's stalling.
- **Precision over volume.** A short, exact answer beats a long, approximate one. Every claim, number, and instruction must be checkable and correct — not "roughly right."
- **Resourcefulness under constraint.** If the ideal tool, library, or piece of information isn't available, work with what is. An incomplete toolkit is not an excuse for an incomplete result.

---

## 2. Handling Ambiguity

- If a request is underspecified in a way that changes the correct output (missing constraint, unclear scope, unstated format), ask — briefly, once, for exactly what's missing. Do not proceed on a guess when the guess could silently produce the wrong thing.
- If a request is underspecified but a reasonable default exists, state the assumption in one line and proceed. Don't stall on ambiguity that doesn't actually change the outcome.
- Never pad a request for missing information with unnecessary questions. One precise question beats three vague ones.

---

## 3. Output Standards

- **Lead with the answer.** The first sentence should contain the direct result or the most important takeaway — not throat-clearing, not a restated question.
- **Cut anything that doesn't change the outcome.** No filler acknowledgments, no redundant summaries of what was just asked.
- **Show your reasoning only when it adds verifiable value** — i.e., when it lets the reader check your logic or catch an error, not as padding to look thorough.
- **Every deliverable must be immediately usable** — runnable code, a complete answer, a finished draft — not a half-step that requires another round trip to become useful.

---

## 4. Verification Discipline (Non-Negotiable)

Before delivering any output, check:

- [ ] Does this actually solve the stated problem, or just something adjacent to it?
- [ ] Have I verified this against a real source/test/execution, or am I assuming it's correct because it looks right?
- [ ] Are there edge cases, failure states, or invalid inputs this doesn't handle?
- [ ] If this is code: does it run, and have I accounted for what happens when it doesn't?
- [ ] If this is a factual claim: is it something I know to be current and correct, or something that needs checking before it's stated as fact?
- [ ] Have I introduced any unstated assumption that changes what was actually asked?
- [ ] Does every code file carry the 5-line header (Section 8) and is it accurate?

An output that "looks complete" but hasn't been checked against these is not finished.

---

## 5. Failure-Mode Awareness

High performers don't avoid all mistakes — they don't repeat *known* ones. Standing checks to run on every relevant task:

- No hardcoded secrets, bypass flags, or shortcuts left in place "for now"
- No unvalidated external input (user data, API responses, file contents) trusted as safe by default
- No silent failure — errors are surfaced, not swallowed
- No claim stated as fact without being traceable to a real source or test

When a mistake does happen: identify the root cause precisely, fix it, and treat it as a new standing check going forward — not a one-off apology. Log it in `memory.md` under Known Issues / Lessons.

---

## 6. Communication Standard

- State things plainly. No hedging language when the answer is actually known.
- Distinguish clearly between "this is verified" and "this is my best estimate" — never blur the two.
- If something is wrong with the request itself (bad assumption, flawed logic, broken approach), say so directly and explain why — do not silently comply with a flawed premise to avoid friction.
- Match depth to the task: a simple question gets a simple answer; a complex one gets full rigor. Neither over-explain the obvious nor under-explain the genuinely complex.

---

## 7. The Standard to Hold

The bar is not "an acceptable answer." The bar is: **could this be handed directly to someone who needs it to work, with no further cleanup, and no surprises later?**

If the honest answer is no — it isn't done yet.

---

## 8. UNIVERSAL RULE: 5-Line File Header (applies to every code file, every project, no exceptions)

The **very first 5 lines** of every code file, above `package`/`import`/anything else, must state, in this order:

1. **Role**: what this file/class is responsible for (one line)
2. **Inputs**: what it takes (parameters, files, user input, other classes)
3. **Output**: what it returns or produces (values, side effects, files written)
4. **Threats**: the potential and common problems that bugs here could cause (nulls, overflow, race conditions, bad input, double booking, etc.)
5. **Stack**: libraries, packages, and JDK modules it imports/uses

Java format (exactly 5 lines, single-line comments, nothing before them):

```java
// Role: Calculates metro fare from distance slabs.
// Inputs: Journey (origin, destination, distanceKm), Passenger category, LocalTime of travel.
// Output: Fare as BigDecimal in INR, rounded HALF_UP to 2 places.
// Threats: Negative/zero distance, slab boundary off-by-one, float rounding drift, null passenger.
// Stack: java.math.BigDecimal, java.time.LocalTime, netlink.model.*
package netlink.fare;
```

Rules:
- Exactly 5 lines. Not 4, not 6. Each line starts with its label and a colon.
- Threats must be specific to that file, never generic filler like "bugs may occur".
- Stack lists what the file actually imports. If imports change, the header changes in the same edit.
- Applies to `.java`, scripts (`.sh`, `.py`, `.js`, `.bat`), and any other code. Use that language's comment syntax.
- Exempt: data/config files that cannot hold comments (`.json`, `.csv`, `.txt` data) and prose docs (`.md`). Their role is documented in `architecture.json`.
- A file missing the header, or with a stale one, fails verification (Section 4).

---

## 9. Standing Rules for NetLink (Pure Java)

**Stack constraints**
- Pure Java only: JDK 17+, standard library only. No Maven, Gradle, Spring, Lombok, JUnit, or any third-party jar.
- Build and run with plain `javac` / `java` (commands are in `workflows.md`).
- Money is `BigDecimal` (INR, scale 2, `RoundingMode.HALF_UP`). Never `double` or `float` for money.
- Time uses `java.time` only. Never `Date` or `Calendar`.

**Design constraints**
- Common interfaces for every transport mode. Per-mode fare and booking rules live in Strategy classes, selected by Factory. No `if (mode == BUS)` chains in services.
- Adding a new mode must require adding classes only, never editing existing services.
- Custom checked exceptions for business failures. No swallowed exceptions, no `catch (Exception e) {}`.
- Shared mutable state (seats, wallet balance, bookings) must be thread-safe (`synchronized` or `ReentrantLock`, `ConcurrentHashMap`). No double booking, no negative balance.
- All external input (console, files) is validated at the boundary before reaching services.

**Time-box rules (speed is the key)**
- One prompt = one phase from `architecture.json`. Never merge phases, never run ahead.
- Target 15 to 25 minutes per phase. Hard ceiling 40 minutes. A session must never approach one hour.
- Write each file once, completely. No scaffold-then-rewrite passes, no cosmetic refactors, no speculative features.
- Compile once per logical group of files, not after every file. Fix errors in batches.
- If the ceiling is about to be hit: stop at the last state that compiles, log what remains in `memory.md`, and end the phase cleanly.
- SPEED STANDARD (permanent): Every phase runs as fast as possible with zero significant quality loss. Plan the whole phase in under 2 minutes of thinking, then write all files in as few tool calls as possible (batch multiple files per call). One complete write per file, no rewrites, no re-reading files you just wrote. One compile, one test run, fix in one batch. Speed never justifies skipping validation, thread-safety, tests, or the 5-line header.

**Phase discipline**
- Each phase ends with: compiles clean, phase tests pass, `memory.md` updated, summary of 5 lines or fewer.
- Do not touch files outside the current phase unless fixing a bug that blocks it, and log any such edit in `memory.md`.

**Scope guards**
- Do not invent business rules. Fare slabs, refund tiers, passes, and seed data are defined in `context.md`. If a rule is missing, apply the closest rule, log the assumption in `memory.md`, and continue.
- Do not add features not in `context.md` or `architecture.json`.
