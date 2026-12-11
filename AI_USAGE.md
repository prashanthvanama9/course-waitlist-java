# AI prompt and use record

**Tool:** Claude (Anthropic), used as a pairing assistant. No credentials, secrets or personal data were
shared in prompts. The assessment brief was the only input.

## Context

I first completed this assessment in Python (same design). As the role is Java-focused, I asked the AI
to port it to Java 17 and JUnit 5, keeping the behaviour and the changes I had made during my review.

## Prompts and outcomes

| # | Prompt (summary) | AI response (summary) | Decision | Files / decisions informed |
| --- | --- | --- | --- | --- |
| 1 | Port the reviewed Python solution to Java 17 + JUnit 5, same behaviour and tests | Maven project; `CourseOffering` with `ReentrantLock`, `LinkedHashSet` + `ArrayDeque`; `Result` record and `Outcome` enum | Accepted | `src/main/java/waitlist/*` |
| 2 | Keep my review changes: duplicate learner not overwritten, unique case-sensitive course codes, capacity increase that auto-enrolls from the waitlist | `LearnerDirectory.add` uses `putIfAbsent`; codes normalised into an ordered set; `setCapacity` reuses the promotion loop | Accepted | `LearnerDirectory`, `CourseOffering.setCapacity`, `WaitlistCli` |
| 3 | Concurrency tests in idiomatic Java | `ExecutorService` (32 threads) + `CountDownLatch` start gate; 400 racing enrolls, 30 racing drops | Accepted | `CourseOfferingTest` |
| 4 | Prove the concurrency tests are meaningful | Mutation check: replace the lock with a direct call and re-run | Accepted | Verification evidence below |

## What was changed or rejected

- **Rejected:** throwing exceptions for duplicates and invalid input; results stay as values so state is never touched on bad input.
- **Rejected:** `synchronized` methods. An explicit `ReentrantLock` with try/finally makes the critical section visible and is easy to swap for a DB lock.
- **Edited:** invariants run once at the end of each operation, not after each learner is added. In the Python version, the check fired mid-promotion when two seats opened at once.
- **Edited:** `Result` copies its lists (`List.copyOf`) so callers cannot change internal state.

## Verification evidence

- All 21 JUnit tests pass (run with JUnit Platform 1.12.2 / Jupiter 5.12.2, the versions in `pom.xml`).
- **Mutation check on the lock:** with locking removed, `concurrentEnrollmentsNeverExceedCapacity` failed on 3 of 3 runs, and `concurrentDropsPromoteEachWaitlistedOnce` on 1 of 3. Both pass with the lock.
- **Manual run:** `java -cp target/classes waitlist.WaitlistCli < demo.txt` matches the Python demo output: FIFO promotion, duplicate handling, prerequisite failure, and capacity change.

## Candidate review notes

**How I used the AI:** I reviewed and tested the Python version first and asked for fixes there. I then had the AI port that reviewed design to Java and checked that the Java code keeps the same behaviour.

**What I verified myself**
- Ran `mvn test` locally – 21 tests pass.
- Ran the CLI with `demo.txt` and compared it with the Python output: same waitlist positions, FIFO promotion, duplicate handling, prerequisite failure and capacity change.
- Read `CourseOffering.java`: every public method goes through `locked()`, which releases the `ReentrantLock` in `finally`; promotion and capacity change run inside the same lock; invariants run once at the end of each operation.

**Changes carried over from my Python review**
1. **Duplicate learner** is reported and never overwrites the record (`LearnerDirectory.add` uses `putIfAbsent`).
2. **Course codes** stay case-sensitive (`cs101` does not meet `CS101`) and are stored once.
3. **Capacity increase** auto-enrolls waitlisted learners in FIFO order with the same skip policy, and cannot go below current enrolments.
4. **Invariant timing:** checked per operation, not per learner, after the check fired mid-promotion in the Python version.

**Java-specific points I checked**
- `LinkedHashSet` for enrolled keeps enrollment order and makes duplicate enrolments impossible by construction.
- `Result` is an immutable record that copies its lists, so callers cannot change internal state.
- The concurrency tests use a `CountDownLatch` start gate so all threads really race; removing the lock makes them fail.

**Decisions I agree with / would revisit**
- Agree: skip-and-remove ineligible learners, so one stale entry can't block the queue.
- Agree: an explicit `ReentrantLock` over `synchronized`, as it is clearer and maps directly to a DB row lock later.
- Would revisit in production: persistence with `SELECT … FOR UPDATE` or optimistic locking, unique constraints on `(offering_id, learner_id)`, notifying skipped learners, and an audit log.
