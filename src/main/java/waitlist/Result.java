package waitlist;

import java.util.List;

/**
 * Outcome of one operation.
 *
 * @param waitlistPosition 1-based position for WAITLISTED / ALREADY_WAITLISTED, else null
 * @param promoted         learner promoted by a DROPPED, else null
 * @param promotedAll      learners promoted by a CAPACITY_CHANGED
 * @param skippedIneligible waitlisted learners removed during promotion
 */
public record Result(Outcome outcome, String learnerId, String message, Integer waitlistPosition,
                     String promoted, List<String> promotedAll, List<String> skippedIneligible) {

    public Result {
        promotedAll = List.copyOf(promotedAll);
        skippedIneligible = List.copyOf(skippedIneligible);
    }

    static Result of(Outcome outcome, String learnerId, String message) {
        return new Result(outcome, learnerId, message, null, null, List.of(), List.of());
    }

    public boolean ok() {
        return switch (outcome) {
            case ENROLLED, WAITLISTED, DROPPED, LEFT_WAITLIST, CAPACITY_CHANGED -> true;
            default -> false;
        };
    }
}
