# Course Waitlist (Java) – enrollment, drop and FIFO waitlist promotion

One course offering, in-memory store, Java 17+, JUnit 5. No starter project was supplied, so this is
the minimal service + CLI fallback described in the brief.

## Setup and run

Requires JDK 17+ and Maven 3.8+.

```bash
mvn test                                                        # run all tests (21)
mvn -q package -DskipTests                                      # compile
java -cp target/classes waitlist.WaitlistCli < demo.txt         # scripted demo
java -cp target/classes waitlist.WaitlistCli                    # interactive
```

CLI commands: `learner <id> [CS101,MA101]`, `enroll <id>`, `drop <id>`, `capacity <n>`, `status`, `quit`.
The demo offering has capacity 2 and prerequisite `CS101`.

## Assumptions

- **Prerequisite rule:** a learner is eligible if their completed courses include every prerequisite. Course codes are case-sensitive and stored once (`CS101` ≠ `cs101`).
- **Ineligible at enroll:** rejected with `PREREQUISITE_NOT_MET`; never enrolled, never waitlisted.
- **Ineligible at the front of the waitlist** (e.g. a prerequisite grade was revoked after joining): **skipped and removed**; the next learner is tried. The learner must request again once eligible and joins at the back.
- Eligibility is re-checked at promotion time, not only at join time.
- `drop` on a waitlisted learner removes them from the waitlist (`LEFT_WAITLIST`) without changing seats.
- Increasing capacity promotes from the waitlist in FIFO order with the same skip policy; capacity cannot go below current enrolments.
- Duplicate requests are idempotent: `ALREADY_ENROLLED`, `ALREADY_WAITLISTED`, `NOT_ENROLLED`. Adding an existing learner is reported and does not overwrite the record.

## Files

| File | What |
| --- | --- |
| `src/main/java/waitlist/CourseOffering.java` | Service slice: enroll, drop, setCapacity, promotion, invariants |
| `src/main/java/waitlist/LearnerDirectory.java` | Learner and completed-course lookup |
| `src/main/java/waitlist/WaitlistCli.java` | Minimal CLI |
| `src/test/java/waitlist/` | JUnit 5 tests incl. concurrency tests |
| `DESIGN.md` | Design specification |
| `AI_USAGE.md` | AI prompt and use record, with verification evidence |

## Limitations and follow-up risks

- In-memory only; a restart loses state. A real store needs a DB transaction or row lock around "count seats + insert" and the drop-and-promote step.
- One `ReentrantLock` per offering serialises its calls; fine for one offering, not a cross-offering design.
- Skipped learners are only reported in the result; there is no notification or audit log.
- Removing a learner from the middle of the waitlist is O(n); fine for course-sized queues.
