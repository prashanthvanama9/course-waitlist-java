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

<!-- Fill in before submitting: what you reviewed in the Java code, anything you changed, and why. -->
