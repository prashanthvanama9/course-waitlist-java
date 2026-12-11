package waitlist;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stand-in for the learner/transcript system. Eligibility is read from here at
 * decision time, so a changed transcript is seen at promotion.
 * Course codes are case-sensitive and stored once ("CS101" != "cs101").
 */
public class LearnerDirectory {
    private final Map<String, Set<String>> completed = new ConcurrentHashMap<>();

    /** @return false if the learner already exists (record is not overwritten). */
    public boolean add(String learnerId, Collection<String> completedCourses) {
        return completed.putIfAbsent(learnerId, normalise(completedCourses)) == null;
    }

    public void setCompleted(String learnerId, Collection<String> completedCourses) {
        completed.computeIfPresent(learnerId, (k, v) -> normalise(completedCourses));
    }

    public boolean exists(String learnerId) {
        return completed.containsKey(learnerId);
    }

    public Optional<Set<String>> completedCourses(String learnerId) {
        return Optional.ofNullable(completed.get(learnerId));
    }

    private static Set<String> normalise(Collection<String> courses) {
        Set<String> unique = new LinkedHashSet<>();          // keeps order, drops duplicates
        for (String c : courses) {
            if (c != null && !c.isBlank()) {
                unique.add(c.trim());
            }
        }
        return java.util.Collections.unmodifiableSet(unique);
    }
}
