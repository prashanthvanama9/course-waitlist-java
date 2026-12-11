package waitlist;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Tiny CLI over one in-memory offering (capacity 2, prerequisite CS101).
 *
 * <pre>
 *   learner &lt;id&gt; [completed,course,codes]
 *   enroll &lt;id&gt; | drop &lt;id&gt; | capacity &lt;n&gt; | status | quit
 * </pre>
 */
public final class WaitlistCli {
    private final LearnerDirectory directory = new LearnerDirectory();
    private final CourseOffering offering;
    private final PrintStream out;

    public WaitlistCli(PrintStream out, int capacity, Set<String> prerequisites) {
        this.out = out;
        this.offering = new CourseOffering("CS201-2026-SPRING", capacity, prerequisites, directory);
        out.println("Offering " + offering.offeringId() + ": capacity=" + capacity + ", prerequisites=" + prerequisites);
    }

    public CourseOffering offering() { return offering; }

    /** @return false when the session should end. */
    public boolean handle(String raw) {
        String line = raw.strip();
        if (line.isEmpty() || line.startsWith("#")) return true;
        String[] p = line.split("\\s+");
        String cmd = p[0].toLowerCase();
        switch (cmd) {
            case "quit" -> { return false; }
            case "learner" -> learner(p);
            case "enroll", "drop" -> {
                if (p.length != 2) { invalid(line); break; }
                print(cmd + " " + p[1], cmd.equals("enroll") ? offering.enroll(p[1]) : offering.drop(p[1]));
            }
            case "capacity" -> {
                if (p.length != 2) { invalid(line); break; }
                try {
                    print("capacity " + p[1], offering.setCapacity(Integer.parseInt(p[1])));
                } catch (NumberFormatException e) {
                    out.println("capacity " + p[1] + ": INVALID_REQUEST (capacity must be a non-negative integer)");
                }
            }
            case "status" -> out.println("capacity=" + offering.capacity() + " enrolled=" + offering.enrolled()
                    + " waitlist=" + offering.waitlist() + " seats_left=" + offering.seatsLeft());
            default -> invalid(line);
        }
        return true;
    }

    private void learner(String[] p) {
        if (p.length < 2) { invalid(String.join(" ", p)); return; }
        List<String> courses = p.length > 2 ? Arrays.asList(p[2].split(",")) : List.of();
        if (!directory.add(p[1], courses)) {
            out.println("learner " + p[1] + " already exists");
            return;
        }
        out.println("learner " + p[1] + " completed=" + new ArrayList<>(directory.completedCourses(p[1]).orElseThrow()));
    }

    private void print(String prefix, Result r) {
        StringBuilder sb = new StringBuilder(prefix).append(": ").append(r.outcome());
        if (r.waitlistPosition() != null) sb.append(" position=").append(r.waitlistPosition());
        if (r.promoted() != null) sb.append(" promoted=").append(r.promoted());
        if (!r.promotedAll().isEmpty()) sb.append(" promoted=").append(r.promotedAll());
        if (!r.skippedIneligible().isEmpty()) sb.append(" skipped_ineligible=").append(r.skippedIneligible());
        if (!r.ok() && r.outcome() == Outcome.INVALID_REQUEST) sb.append(" (").append(r.message()).append(")");
        out.println(sb);
    }

    private void invalid(String line) {
        out.println("invalid command: " + line);
    }

    public static void main(String[] args) throws IOException {
        WaitlistCli cli = new WaitlistCli(System.out, 2, Set.of("CS101"));
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        String line;
        while ((line = in.readLine()) != null && cli.handle(line)) {
            // keep reading
        }
    }
}
