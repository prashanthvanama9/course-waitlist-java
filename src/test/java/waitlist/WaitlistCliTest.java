package waitlist;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WaitlistCliTest {

    private String run(List<String> lines) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        WaitlistCli cli = new WaitlistCli(new PrintStream(buf, true), 2, Set.of("CS101"));
        for (String l : lines) {
            if (!cli.handle(l)) break;
        }
        return buf.toString();
    }

    @Test
    void demoFlow() {
        String out = run(List.of("learner a CS101", "learner b CS101", "learner c CS101",
                "enroll a", "enroll b", "enroll c", "drop a", "status", "bogus"));
        assertTrue(out.contains("enroll c: WAITLISTED position=1"));
        assertTrue(out.contains("drop a: DROPPED promoted=c"));
        assertTrue(out.contains("invalid command: bogus"));
    }

    @Test
    void duplicateLearnerIsReportedAndNotOverwritten() {
        String out = run(List.of("learner a CS101", "learner a", "enroll a"));
        assertTrue(out.contains("learner a already exists"));
        assertTrue(out.contains("enroll a: ENROLLED")); // original CS101 record kept
    }

    @Test
    void completedCoursesAreUniqueAndCaseSensitive() {
        String out = run(List.of("learner a CS101,CS101,cs101,,MA101", "learner b cs101", "enroll a", "enroll b"));
        assertTrue(out.contains("learner a completed=[CS101, cs101, MA101]"), out);
        assertTrue(out.contains("enroll a: ENROLLED"));
        assertTrue(out.contains("enroll b: PREREQUISITE_NOT_MET"));
    }

    @Test
    void capacityCommand() {
        String out = run(List.of("learner a CS101", "learner b CS101", "learner c CS101",
                "enroll a", "enroll b", "enroll c", "capacity 3", "capacity 1", "capacity x"));
        assertTrue(out.contains("capacity 3: CAPACITY_CHANGED promoted=[c]"), out);
        assertTrue(out.contains("capacity 1: INVALID_REQUEST"));
        assertTrue(out.contains("capacity x: INVALID_REQUEST"));
    }
}
