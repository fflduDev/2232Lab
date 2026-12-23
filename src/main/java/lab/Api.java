package lab;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.util.*;

/** The URLs the browser calls. No logins: it runs on the student's own computer. */
@RestController
@RequestMapping("/api/problems")
public class Api {

    public record Summary(String name, String title, boolean solved) {}
    public record Detail(String name, String title, String instructions, boolean interfaces,
                         List<Judge.Test> samples, Map<String, String> files, Map<String, String> starter, String error) {}
    public record Files(Map<String, String> files) {}

    private final Judge judge = new Judge(Path.of("problems"));

    @GetMapping
    public List<Summary> list() {
        return judge.names().stream()
                .filter(n -> n.matches("[A-Za-z0-9_-]+"))      // ./gradlew test reports other names
                .map(n -> new Summary(n, judge.problem(n).title(), judge.solved(n)))
                .toList();
    }

    @GetMapping("/{name}")
    public Detail get(@PathVariable("name") String name) {
        Judge.Problem p = judge.problem(name);
        Map<String, String> saved = judge.solution(name);
        return new Detail(name, p.title(), p.instructions(), p.interfaces(),
                p.tests().stream().filter(Judge.Test::sample).toList(),
                saved.isEmpty() ? p.starter() : saved, p.starter(), p.error());
    }

    /** The browser saves as you type. */
    @PutMapping("/{name}/files")
    public ResponseEntity<Void> save(@PathVariable("name") String name, @RequestBody Files body) {
        judge.save(name, body.files());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{name}/run")
    public Judge.Result run(@PathVariable("name") String name, @RequestBody Files body) {
        judge.save(name, body.files());
        return judge.run(working(name), body.files(), false);
    }

    @PostMapping("/{name}/submit")
    public Judge.Result submit(@PathVariable("name") String name, @RequestBody Files body) {
        judge.save(name, body.files());
        Judge.Result r = judge.run(working(name), body.files(), true);
        judge.saveResult(name, r);
        return r;
    }

    private Judge.Problem working(String name) {
        Judge.Problem p = judge.problem(name);
        if (p.error() != null) throw new IllegalArgumentException(p.error());
        return p;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> bad(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", String.valueOf(e.getMessage())));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> missing(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", String.valueOf(e.getMessage())));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> other(Exception e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("message", e.getClass().getSimpleName() + ": " + e.getMessage()));
    }
}
