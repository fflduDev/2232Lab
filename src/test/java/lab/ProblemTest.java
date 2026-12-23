package lab;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/** ./gradlew test   one test per problem: does your saved solution pass every test? */
class ProblemTest {

    final Judge judge = new Judge(Path.of("problems"));

    @TestFactory
    List<DynamicTest> everyProblem() {
        return judge.names().stream().map(name -> dynamicTest(name, () -> {
            Judge.Problem p = judge.problem(name);
            assertNull(p.error(), p.error());
            Map<String, String> mine = judge.solution(name);
            assertTrue(!mine.isEmpty(), "Not solved yet. Solve it in the site and Submit.");
            Judge.Result r = judge.run(p, mine, true);
            assertEquals("Accepted", r.status(), r.status() + ": " + r.passed() + " of " + r.total() + " tests pass.");
        })).toList();
    }
}
