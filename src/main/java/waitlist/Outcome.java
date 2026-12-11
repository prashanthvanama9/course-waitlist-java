package waitlist;

/** Every result a caller can get back. Results are values, not exceptions. */
public enum Outcome {
    ENROLLED, WAITLISTED, ALREADY_ENROLLED, ALREADY_WAITLISTED,
    PREREQUISITE_NOT_MET, UNKNOWN_LEARNER, INVALID_REQUEST,
    DROPPED, LEFT_WAITLIST, NOT_ENROLLED, CAPACITY_CHANGED
}
