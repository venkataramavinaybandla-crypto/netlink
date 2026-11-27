# WORKFLOWS.md — How Freebuff Works on NetLink

> Speed with quality. One prompt equals one phase. No session may approach one hour.

## 1. Project Setup (once, before Phase 1)

Folder layout:

```
NetLink/
├── agents.md
├── context.md
├── architecture.json
├── memory.md
├── workflows.md
├── README.md            (Phase 7)
├── src/netlink/...
├── out/                 (compiled classes, git-ignored)
├── data/                (runtime CSV files, git-ignored)
└── scripts/             (run.sh, run.bat, test.sh, test.bat in Phase 7)
```

Commands (the only build tooling allowed):

```
Compile:  javac -d out $(find src -name "*.java")
Run:      java -cp out netlink.Main
Test:     java -cp out netlink.test.TestRunner
```

Windows PowerShell compile: `javac -d out (Get-ChildItem -Recurse src -Filter *.java).FullName`

Create a `.gitignore` containing `out/` and `data/`.

## 2. Phase Workflow (run this for every phase)

1. **Read** the five files in the order given in `agents.md` section 0.
2. **Announce** in 3 lines: the phase, the files you will create, the assumptions you are making.
3. **Build** the phase's classes from `architecture.json`. Each file written once, complete, with its 5-line header first.
4. **Compile** once the logical group is written. Fix all errors in a single batch.
5. **Test** by adding the phase's tests to `netlink.test` and running `TestRunner`.
6. **Verify** with the checklist in `agents.md` section 4, including the header audit (section 3 below).
7. **Update** `memory.md`: status board, completion log, decisions, assumptions, issues.
8. **Report** in 5 lines or fewer: what was built, test counts, deviations, what Phase N+1 needs.

If the build is running long, apply section 6 (time-box protocol).

## 3. Header Audit (run before every phase report)

Every `.java` file must pass:

- Line 1 starts with `// Role:`
- Line 2 starts with `// Inputs:`
- Line 3 starts with `// Output:`
- Line 4 starts with `// Threats:`
- Line 5 starts with `// Stack:`
- Line 6 is `package ...;`
- The Stack line matches the file's real imports
- Threats are specific to that file

Quick check command (any file listed is a violation):

```
for f in $(find src -name "*.java"); do
  head -5 "$f" | awk 'NR==1&&!/^\/\/ Role:/{bad=1} NR==2&&!/^\/\/ Inputs:/{bad=1} NR==3&&!/^\/\/ Output:/{bad=1} NR==4&&!/^\/\/ Threats:/{bad=1} NR==5&&!/^\/\/ Stack:/{bad=1} END{if(bad)print FILENAME}' FILENAME="$f"
done
```

## 4. Prompt Templates (Vinay pastes one per phase)

### 4.1 Standard phase prompt

```
Read agents.md, context.md, architecture.json, memory.md, workflows.md in that order.
Execute Phase N from architecture.json following workflows.md section 2.
Stay inside the phase scope. Every file gets the 5-line header. Update memory.md when done.
Target 20 minutes, hard stop at 40.
```

### 4.2 Resume after a partial phase

```
Read all five files. memory.md shows Phase N as PARTIAL.
Finish only the remaining items listed in memory.md under Phase N. Do not redo finished files.
Run the tests, update memory.md, report in 5 lines.
```

### 4.3 Bug fix prompt

```
Read agents.md and memory.md. Bug: <exact symptom, command, and output>.
Follow workflows.md section 5. Fix the root cause only, add a regression test, log it in memory.md.
```

## 5. Debug Workflow

1. **Reproduce** with the exact command and capture the full error.
2. **Locate** the failing class using the stack trace; read that file and its direct callers only.
3. **Diagnose the root cause** in one sentence before changing code. If you cannot state it, you do not understand it yet.
4. **Fix** the cause, not the symptom. No try/catch that hides the failure.
5. **Regression test**: add a test that fails before the fix and passes after.
6. **Re-run all tests**, not just the new one.
7. **Log** in `memory.md` section 5: issue, root cause, fix, and the standing check added.

Never retry the same fix with different wording. If two attempts fail, re-read the code path and the relevant business rule in `context.md` before the third.

## 6. Time-Box Protocol

- **At roughly 60 percent of the target time:** all main classes of the phase must be written. If not, cut non-essential extras (formatting niceties, extra overloads) and keep the contract classes.
- **At the target time:** run compile and tests immediately.
- **At roughly 80 percent of the hard ceiling:** stop adding. Fix only compile errors and failing tests.
- **At the hard ceiling:** stop. Leave the last compiling state in place, mark the phase `PARTIAL` in `memory.md` with an exact list of remaining items, and end.

A clean `PARTIAL` is acceptable. A session that runs past the ceiling is not.

## 7. Checkpoint and Git Flow

After every phase that ends green:

```
git add -A
git commit -m "phase N: <name> (tests green)"
```

Never commit code that does not compile. If a phase ends `PARTIAL`, commit with `wip phase N: <what works>` only if it compiles.

## 8. Test Conventions

- Tests live in `netlink.test`, one class per concern, each with a `public static void run()` method.
- `TestRunner` calls every test class, prints `PASS`/`FAIL` per case and a final tally, and exits with code 1 if anything failed.
- `Assert` provides `assertEquals`, `assertTrue`, `assertThrows(Class, Runnable)`, with clear failure messages (expected vs actual).
- Money assertions use `BigDecimal.compareTo`, never `equals` on scale-sensitive values.
- Concurrency tests use `ExecutorService` with a `CountDownLatch` start gate and at least 50 threads.

## 9. Definition of Done (whole project)

- All 7 phases `DONE (green)` in `memory.md`
- Compiles with zero warnings from the plain `javac` command
- Every test passes
- Every `.java` file passes the header audit
- Demo flow works end to end: register, top-up, search, book, cancel with refund, buy pass, quit, restart with data intact
- README.md explains setup, commands, design patterns used, and where each pattern lives
- No hardcoded secrets, no swallowed exceptions, no `TODO` left in code
