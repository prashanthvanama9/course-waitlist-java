# Design specification

## Service boundary

`CourseOffering` owns the enrollment and waitlist state of ONE offering. It reads eligibility from
`LearnerDirectory` (a stand-in for the transcript system) and does not own learners or courses.

| Operation | Input | Results |
| --- | --- | --- |
| `enroll(learnerId)` | learner id | `ENROLLED`, `WAITLISTED` (+position), `ALREADY_ENROLLED`, `ALREADY_WAITLISTED` (+position), `PREREQUISITE_NOT_MET`, `UNKNOWN_LEARNER`, `INVALID_REQUEST` |
| `drop(learnerId)` | learner id | `DROPPED` (+promoted, +skippedIneligible), `LEFT_WAITLIST`, `NOT_ENROLLED`, `INVALID_REQUEST` |
| `setCapacity(n)` | int ≥ current enrolments | `CAPACITY_CHANGED` (+promotedAll, +skippedIneligible), `INVALID_REQUEST` |

Results are immutable `record` values, not exceptions, so a future REST layer maps them to responses
(`ENROLLED` → 201, `ALREADY_*` → 200/409, `PREREQUISITE_NOT_MET` → 422, `INVALID_REQUEST` → 400).

## Data model

- `enrolled`: `LinkedHashSet` (enrollment order, O(1) membership, no duplicates by construction).
- `waitlist`: `ArrayDeque` (FIFO) + `HashSet` (O(1) duplicate check).
- `capacity`, `prerequisites` (immutable set of course codes).

## Invariants (checked once at the end of every operation)

1. `enrolled.size() <= capacity`
2. No learner appears twice in the waitlist.
3. No learner is both enrolled and waitlisted.
4. A waitlist exists only while the course is full.

## Waitlist promotion rule

On a drop or a capacity increase, take learners from the front of the waitlist. The first learner who
still meets the prerequisites is enrolled. Learners who no longer do are removed and returned in
`skippedIneligible`. This repeats until the seats are filled or the waitlist is empty.

Trade-off: skipping and removing keeps the queue moving. Keeping an ineligible learner in place
preserves their position, but one stale entry would block every learner behind it and needs a
re-evaluation trigger.

## Concurrency and persistence

One `ReentrantLock` per offering wraps each public operation (including promotion) in `lock()`/`unlock()`
in a `finally` block. Tests race 400 enroll calls for 5 seats and 30 drops on 10 seats through an
`ExecutorService` released by a `CountDownLatch`. With a database, the same critical section becomes one
transaction with `SELECT … FOR UPDATE` on the offering row (or optimistic locking with a version column),
plus unique constraints on `(offering_id, learner_id)` for enrolments and waitlist entries.
