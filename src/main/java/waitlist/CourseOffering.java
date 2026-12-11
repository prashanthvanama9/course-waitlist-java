package waitlist;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Enrollment, drop and FIFO waitlist promotion for ONE course offering.
 * In-memory store. Every public operation runs under one lock, so each call is
 * atomic and state is never observed half-updated.
 */
public class CourseOffering {
    private final String offeringId;
    private final Set<String> prerequisites;
    private final LearnerDirectory directory;
    private final ReentrantLock lock = new ReentrantLock();

    private int capacity;
    private final LinkedHashSet<String> enrolled = new LinkedHashSet<>();   // enrollment order
    private final Deque<String> waitlist = new ArrayDeque<>();              // FIFO
    private final Set<String> waitlistSet = new HashSet<>();                // O(1) duplicate check

    public CourseOffering(String offeringId, int capacity, Set<String> prerequisites, LearnerDirectory directory) {
        if (capacity < 0) {
            throw new IllegalArgumentException("capacity must be a non-negative integer");
        }
        this.offeringId = offeringId;
        this.capacity = capacity;
        this.prerequisites = Set.copyOf(prerequisites);
        this.directory = directory;
    }

    // ---------- queries ----------
    public String offeringId() { return offeringId; }

    public int capacity() { return locked(() -> capacity); }

    public int seatsLeft() { return locked(() -> capacity - enrolled.size()); }

    public List<String> enrolled() { return locked(() -> List.copyOf(enrolled)); }

    public List<String> waitlist() { return locked(() -> List.copyOf(waitlist)); }

    // ---------- commands ----------
    public Result enroll(String learnerId) {
        if (!valid(learnerId)) {
            return Result.of(Outcome.INVALID_REQUEST, null, "learnerId must be a non-empty string");
        }
        return locked(() -> {
            Optional<Set<String>> completed = directory.completedCourses(learnerId);
            if (completed.isEmpty()) {
                return Result.of(Outcome.UNKNOWN_LEARNER, learnerId, "learner not found");
            }
            if (enrolled.contains(learnerId)) {
                return Result.of(Outcome.ALREADY_ENROLLED, learnerId, "already enrolled");
            }
            if (waitlistSet.contains(learnerId)) {
                return new Result(Outcome.ALREADY_WAITLISTED, learnerId, "already on waitlist",
                        position(learnerId), null, List.of(), List.of());
            }
            Set<String> missing = missing(completed.get());
            if (!missing.isEmpty()) {
                return Result.of(Outcome.PREREQUISITE_NOT_MET, learnerId,
                        "missing prerequisites: " + String.join(", ", missing));
            }
            if (enrolled.size() < capacity) {
                enrolled.add(learnerId);
                checkInvariants();
                return Result.of(Outcome.ENROLLED, learnerId, "enrolled");
            }
            waitlist.addLast(learnerId);
            waitlistSet.add(learnerId);
            checkInvariants();
            return new Result(Outcome.WAITLISTED, learnerId, "course full; added to waitlist",
                    waitlist.size(), null, List.of(), List.of());
        });
    }

    /** Drop an enrolled learner (and promote), or remove a learner from the waitlist. */
    public Result drop(String learnerId) {
        if (!valid(learnerId)) {
            return Result.of(Outcome.INVALID_REQUEST, null, "learnerId must be a non-empty string");
        }
        return locked(() -> {
            if (waitlistSet.remove(learnerId)) {
                waitlist.remove(learnerId);
                checkInvariants();
                return Result.of(Outcome.LEFT_WAITLIST, learnerId, "removed from waitlist");
            }
            if (!enrolled.remove(learnerId)) {
                return Result.of(Outcome.NOT_ENROLLED, learnerId, "learner is not enrolled");
            }
            List<String> skipped = new ArrayList<>();
            String promoted = promoteNext(skipped);
            checkInvariants();
            return new Result(Outcome.DROPPED, learnerId, "dropped", null, promoted, List.of(), skipped);
        });
    }

    /**
     * Change capacity. Increasing it fills the new seats from the waitlist (FIFO,
     * same skip-ineligible policy). It cannot go below current enrolments.
     */
    public Result setCapacity(int newCapacity) {
        if (newCapacity < 0) {
            return Result.of(Outcome.INVALID_REQUEST, null, "capacity must be a non-negative integer");
        }
        return locked(() -> {
            if (newCapacity < enrolled.size()) {
                return Result.of(Outcome.INVALID_REQUEST, null,
                        "capacity cannot be below current enrolments (" + enrolled.size() + ")");
            }
            capacity = newCapacity;
            List<String> promoted = new ArrayList<>();
            List<String> skipped = new ArrayList<>();
            while (!waitlist.isEmpty() && enrolled.size() < capacity) {
                String p = promoteNext(skipped);
                if (p != null) {
                    promoted.add(p);
                }
            }
            checkInvariants();
            return new Result(Outcome.CAPACITY_CHANGED, null, "capacity set to " + newCapacity,
                    null, null, promoted, skipped);
        });
    }

    // ---------- internals (lock held) ----------

    /**
     * Policy: take from the front; a learner who is no longer eligible is REMOVED
     * from the waitlist (skipped) and the next one is tried. Stops at the first
     * eligible learner or when the waitlist is empty.
     */
    private String promoteNext(List<String> skipped) {
        while (!waitlist.isEmpty() && enrolled.size() < capacity) {
            String candidate = waitlist.pollFirst();
            waitlistSet.remove(candidate);
            Optional<Set<String>> completed = directory.completedCourses(candidate);
            if (completed.isEmpty() || !missing(completed.get()).isEmpty()) {
                skipped.add(candidate);
                continue;
            }
            enrolled.add(candidate);
            return candidate;
        }
        return null;
    }

    private Set<String> missing(Set<String> completed) {
        Set<String> missing = new java.util.TreeSet<>(prerequisites);
        missing.removeAll(completed);
        return missing;
    }

    private int position(String learnerId) {
        int i = 1;
        for (String id : waitlist) {
            if (id.equals(learnerId)) {
                return i;
            }
            i++;
        }
        return -1;
    }

    private void checkInvariants() {
        if (enrolled.size() > capacity) throw new IllegalStateException("over capacity");
        if (waitlist.size() != waitlistSet.size()) throw new IllegalStateException("duplicate waitlist entry");
        for (String id : waitlistSet) {
            if (enrolled.contains(id)) throw new IllegalStateException("learner both enrolled and waitlisted");
        }
        if (!waitlist.isEmpty() && enrolled.size() != capacity) throw new IllegalStateException("waitlist with free seat");
    }

    private <T> T locked(java.util.function.Supplier<T> action) {
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    private static boolean valid(String learnerId) {
        return learnerId != null && !learnerId.isBlank();
    }
}
