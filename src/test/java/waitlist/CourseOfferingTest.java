package waitlist;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CourseOfferingTest {
    private LearnerDirectory directory;

    @BeforeEach
    void setUp() {
        directory = new LearnerDirectory();
        for (String n : List.of("alice", "bob", "carol", "erin", "frank")) {
            directory.add(n, List.of("CS101"));
        }
        directory.add("dave", List.of()); // missing prerequisite
    }

    private CourseOffering offering(int capacity) {
        return new CourseOffering("CS201", capacity, Set.of("CS101"), directory);
    }

    private void enrollAll(CourseOffering o, String... ids) {
        for (String id : ids) o.enroll(id);
    }

    // AC1 - available capacity
    @Test
    void enrollWithCapacityAndPrereq() {
        CourseOffering o = offering(2);
        Result r = o.enroll("alice");
        assertEquals(Outcome.ENROLLED, r.outcome());
        assertTrue(r.ok());
        assertEquals(List.of("alice"), o.enrolled());
        assertEquals(1, o.seatsLeft());
    }

    // AC4 - prerequisite failure
    @Test
    void prereqFailureNotEnrolledOrWaitlisted() {
        CourseOffering o = offering(2);
        assertEquals(Outcome.PREREQUISITE_NOT_MET, o.enroll("dave").outcome());
        enrollAll(o, "alice", "bob");
        assertEquals(Outcome.PREREQUISITE_NOT_MET, o.enroll("dave").outcome()); // full: still not waitlisted
        assertEquals(List.of("alice", "bob"), o.enrolled());
        assertEquals(List.of(), o.waitlist());
    }

    @Test
    void courseCodesAreCaseSensitive() {
        directory.add("gina", List.of("cs101"));
        assertEquals(Outcome.PREREQUISITE_NOT_MET, offering(2).enroll("gina").outcome());
    }

    // AC2 - full capacity
    @Test
    void fullCourseWaitlistsEligibleLearner() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob");
        Result r = o.enroll("carol");
        assertEquals(Outcome.WAITLISTED, r.outcome());
        assertEquals(1, r.waitlistPosition());
        assertEquals(List.of("carol"), o.waitlist());
    }

    // AC2 - duplicates
    @Test
    void duplicateEnrollDoesNotDuplicateRecords() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol");
        assertEquals(Outcome.ALREADY_ENROLLED, o.enroll("alice").outcome());
        Result r = o.enroll("carol");
        assertEquals(Outcome.ALREADY_WAITLISTED, r.outcome());
        assertEquals(1, r.waitlistPosition());
        assertEquals(List.of("alice", "bob"), o.enrolled());
        assertEquals(List.of("carol"), o.waitlist());
    }

    // AC3 - FIFO promotion
    @Test
    void dropPromotesEarliestWaitlisted() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol", "erin");
        Result r = o.drop("bob");
        assertEquals(Outcome.DROPPED, r.outcome());
        assertEquals("carol", r.promoted());
        assertEquals(List.of("alice", "carol"), o.enrolled());
        assertEquals(List.of("erin"), o.waitlist());
        assertEquals("erin", o.drop("alice").promoted());
        assertEquals(List.of(), o.waitlist());
    }

    // AC3/AC4 - ineligible learner at the front is skipped and removed
    @Test
    void ineligibleFrontOfQueueIsSkippedAndRemoved() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol", "erin");
        directory.setCompleted("carol", List.of()); // e.g. CS101 grade revoked after waitlisting
        Result r = o.drop("alice");
        assertEquals("erin", r.promoted());
        assertEquals(List.of("carol"), r.skippedIneligible());
        assertEquals(List.of("bob", "erin"), o.enrolled());
        assertEquals(List.of(), o.waitlist());
        // policy applied consistently: carol must request again once eligible
        directory.setCompleted("carol", List.of("CS101"));
        assertEquals(Outcome.WAITLISTED, o.enroll("carol").outcome());
    }

    @Test
    void allWaitlistedIneligibleLeavesSeatOpen() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol");
        directory.setCompleted("carol", List.of());
        Result r = o.drop("alice");
        assertNull(r.promoted());
        assertEquals(List.of("carol"), r.skippedIneligible());
        assertEquals(1, o.seatsLeft());
        assertEquals(List.of(), o.waitlist());
    }

    // AC5 - invalid and repeated drops
    @Test
    void repeatedAndInvalidRequestsDoNotChangeState() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol");
        o.drop("alice");
        List<String> enrolledBefore = o.enrolled();
        List<String> waitlistBefore = o.waitlist();
        int seatsBefore = o.seatsLeft();
        assertEquals(Outcome.NOT_ENROLLED, o.drop("alice").outcome());
        assertEquals(Outcome.NOT_ENROLLED, o.drop("nobody").outcome());
        for (String bad : new String[] {"", "   ", null}) {
            assertEquals(Outcome.INVALID_REQUEST, o.drop(bad).outcome());
            assertEquals(Outcome.INVALID_REQUEST, o.enroll(bad).outcome());
        }
        assertEquals(enrolledBefore, o.enrolled());
        assertEquals(waitlistBefore, o.waitlist());
        assertEquals(seatsBefore, o.seatsLeft());
    }

    @Test
    void unknownLearnerEnroll() {
        CourseOffering o = offering(2);
        assertEquals(Outcome.UNKNOWN_LEARNER, o.enroll("ghost").outcome());
        assertEquals(List.of(), o.enrolled());
    }

    @Test
    void dropFromWaitlistKeepsOrder() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol", "erin", "frank");
        assertEquals(Outcome.LEFT_WAITLIST, o.drop("erin").outcome());
        assertEquals(List.of("carol", "frank"), o.waitlist());
        assertEquals(0, o.seatsLeft());
        assertEquals(Outcome.NOT_ENROLLED, o.drop("erin").outcome());
    }

    @Test
    void invalidCapacityRejectedAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> offering(-1));
    }

    // Capacity change
    @Test
    void increaseCapacityPromotesFifo() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol", "erin", "frank");
        Result r = o.setCapacity(4);
        assertEquals(Outcome.CAPACITY_CHANGED, r.outcome());
        assertEquals(List.of("carol", "erin"), r.promotedAll());
        assertEquals(List.of("alice", "bob", "carol", "erin"), o.enrolled());
        assertEquals(List.of("frank"), o.waitlist());
    }

    @Test
    void increaseCapacitySkipsIneligible() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol", "erin");
        directory.setCompleted("carol", List.of());
        Result r = o.setCapacity(3);
        assertEquals(List.of("erin"), r.promotedAll());
        assertEquals(List.of("carol"), r.skippedIneligible());
        assertEquals(List.of(), o.waitlist());
    }

    @Test
    void capacityCannotDropBelowEnrolledOrBeNegative() {
        CourseOffering o = offering(2);
        enrollAll(o, "alice", "bob", "carol");
        assertEquals(Outcome.INVALID_REQUEST, o.setCapacity(1).outcome());
        assertEquals(Outcome.INVALID_REQUEST, o.setCapacity(-1).outcome());
        assertEquals(2, o.capacity());
        assertEquals(List.of("alice", "bob"), o.enrolled());
        assertEquals(List.of("carol"), o.waitlist());
    }

    // AC6 - concurrency: many threads race for few seats
    @Test
    void concurrentEnrollmentsNeverExceedCapacity() throws Exception {
        LearnerDirectory d = new LearnerDirectory();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            ids.add("l" + i);
            d.add("l" + i, List.of("CS101"));
        }
        CourseOffering o = new CourseOffering("CS201", 5, Set.of("CS101"), d);
        runConcurrently(ids, 2, o::enroll); // each learner requests twice
        assertEquals(5, o.enrolled().size());
        assertEquals(195, o.waitlist().size());
        Set<String> all = new java.util.HashSet<>(o.enrolled());
        all.addAll(o.waitlist());
        assertEquals(200, all.size()); // no duplicates anywhere
    }

    @Test
    void concurrentDropsPromoteEachWaitlistedOnce() throws Exception {
        LearnerDirectory d = new LearnerDirectory();
        for (int i = 0; i < 20; i++) d.add("l" + i, List.of("CS101"));
        CourseOffering o = new CourseOffering("CS201", 10, Set.of("CS101"), d);
        for (int i = 0; i < 20; i++) o.enroll("l" + i);
        List<String> dropping = new ArrayList<>();
        for (int i = 0; i < 10; i++) dropping.add("l" + i);
        runConcurrently(dropping, 3, o::drop); // each drop sent 3 times
        List<String> expected = new ArrayList<>();
        for (int i = 10; i < 20; i++) expected.add("l" + i);
        assertEquals(Set.copyOf(expected), Set.copyOf(o.enrolled()));
        assertEquals(List.of(), o.waitlist());
    }

    private static void runConcurrently(List<String> ids, int repeats,
                                        java.util.function.Function<String, Result> op) throws Exception {
        int tasks = ids.size() * repeats;
        ExecutorService pool = Executors.newFixedThreadPool(32);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(tasks);
        for (String id : ids) {
            for (int r = 0; r < repeats; r++) {
                pool.submit(() -> {
                    try {
                        start.await();
                        op.apply(id);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
        }
        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        pool.shutdown();
    }
}
