package lab;

import javax.tools.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Reads problems from problems/<name>/, compiles code and runs it against the tests.
 *
 *   problems/<name>/Problem.java    title, instructions and tests (extends LabProblem)
 *   problems/<name>/starter/        optional starting files
 *   problems/<name>/solution/       the student's code, saved from the browser, plus result.txt
 */
public class Judge {

    public record Test(boolean sample, String input, String output) {}
    public record Problem(String name, String title, String instructions, boolean interfaces,
                          Map<String, String> starter, List<Test> tests, String error) {}
    public record Case(String input, String expected, String actual, boolean pass) {}
    public record Result(String status, String message, int passed, int total, List<Case> cases) {}

    static final String MAIN = """
            import java.util.*;

            public class Main {
                public static void main(String[] args) {
                    Scanner in = new Scanner(System.in);
                    // Your code here: read the input and print the answer.
                }
            }
            """;
    private static final String BASE = resource("/LabProblem.java.txt");
    private static final int TEST_SECONDS = 5;

    private final Path root;
    private final Map<String, Problem> cache = new ConcurrentHashMap<>();   // key: name + file contents

    public Judge(Path root) { this.root = root; }

    // ------------------------------------------------------------------ problems

    /** Folders in problems/ that have a Problem.java. */
    public List<String> names() {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> s = Files.list(root)) {
            return s.filter(d -> Files.isRegularFile(d.resolve("Problem.java")))
                    .map(d -> d.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Problem problem(String name) {
        Path dir = dir(name);
        String source = read(dir.resolve("Problem.java"));
        Map<String, String> starter = javaFiles(dir.resolve("starter"));
        if (starter.isEmpty()) starter = Map.of("Main.java", MAIN);
        String key = name + source + starter;
        Problem p = cache.get(key);
        if (p == null) {
            p = build(name, source, starter);
            cache.put(key, p);
        }
        return p;
    }

    /** Compiles Problem.java and runs it to get the title, instructions and tests. */
    private Problem build(String name, String source, Map<String, String> starter) {
        Path tmp = tempDir();
        try {
            String err = compile(Map.of("Problem.java", source, "LabProblem.java", BASE), tmp);
            if (err != null) return broken(name, starter, "Problem.java doesn't compile:\n" + err);
            Out out = exec(tmp, "LabProblem", "", 30, Integer.MAX_VALUE);
            if (out.timedOut) return broken(name, starter, "Problem.java took more than 30 seconds to make its tests.");
            if (out.code != 0) return broken(name, starter, "Problem.java crashed:\n" + out.err);
            String title = name, instructions = "";
            boolean interfaces = false;
            List<Test> tests = new ArrayList<>();
            for (String line : out.out.split("\n")) {
                String[] f = line.split("\t", -1);
                switch (f[0]) {
                    case "title" -> title = unesc(f[1]);
                    case "instructions" -> instructions = unesc(f[1]);
                    case "interfaces" -> interfaces = Boolean.parseBoolean(f[1]);
                    case "sample", "hidden" -> tests.add(new Test(f[0].equals("sample"), unesc(f[1]), unesc(f[2])));
                    default -> { }
                }
            }
            return new Problem(name, title, instructions, interfaces, starter, tests, null);
        } finally {
            delete(tmp);
        }
    }

    private static Problem broken(String name, Map<String, String> starter, String error) {
        return new Problem(name, name, "", false, starter, List.of(), error);
    }

    // ------------------------------------------------------------------ the student's files

    public Map<String, String> solution(String name) { return javaFiles(dir(name).resolve("solution")); }

    /** Writes the editor's files to solution/, removing files whose tab was deleted. */
    public void save(String name, Map<String, String> files) {
        check(files);
        Path sol = dir(name).resolve("solution");
        try {
            Files.createDirectories(sol);
            for (String old : javaFiles(sol).keySet()) if (!files.containsKey(old)) Files.delete(sol.resolve(old));
            for (var f : files.entrySet()) Files.writeString(sol.resolve(f.getKey()), f.getValue(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void saveResult(String name, Result r) {
        try {
            Files.writeString(dir(name).resolve("solution/result.txt"), r.status() + " " + r.passed() + "/" + r.total() + "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public boolean solved(String name) {
        Path f = dir(name).resolve("solution/result.txt");
        return Files.isRegularFile(f) && read(f).startsWith("Accepted");
    }

    // ------------------------------------------------------------------ judging

    /** Runs the samples (allTests = false) or every test, stopping at the first failure. */
    public Result run(Problem p, Map<String, String> files, boolean allTests) {
        check(files);
        List<Test> tests = p.tests().stream().filter(t -> allTests || t.sample()).toList();
        Path tmp = tempDir();
        try {
            String err = compile(files, tmp);
            if (err != null) return new Result("Compile Error", err, 0, tests.size(), List.of());
            if (!Files.exists(tmp.resolve("Main.class")))
                return new Result("Compile Error", "There's no class named Main with a main method.", 0, tests.size(), List.of());
            if (p.interfaces() && !usesInterfaces(tmp))
                return new Result("Must Use Interfaces", "Declare an interface of your own and a class that implements it. "
                        + "A program without interfaces fails, even if its output is right.", 0, tests.size(), List.of());
            List<Case> cases = new ArrayList<>();
            int passed = 0;
            for (Test t : tests) {
                Out out = exec(tmp, "Main", t.input(), TEST_SECONDS, 1_000_000);
                if (out.timedOut || out.code != 0) {
                    cases.add(new Case(t.input(), t.output(), out.out, false));
                    String status = out.timedOut ? "Time Limit Exceeded" : "Runtime Error";
                    String msg = out.timedOut ? "Took more than " + TEST_SECONDS + " seconds (an endless loop?)" : out.err;
                    return new Result(status, msg, passed, tests.size(), cases);
                }
                boolean pass = normalize(out.out).equals(normalize(t.output()));
                cases.add(new Case(t.input(), t.output(), out.out, pass));
                if (pass) passed++;
                else if (allTests) return new Result("Wrong Answer", null, passed, tests.size(), cases);
            }
            return new Result(passed == tests.size() ? "Accepted" : "Wrong Answer", null, passed, tests.size(), cases);
        } finally {
            delete(tmp);
        }
    }

    /** Some class in the student's code implements an interface from the student's code. */
    private static boolean usesInterfaces(Path classes) {
        try (URLClassLoader loader = new URLClassLoader(new java.net.URL[]{classes.toUri().toURL()}, null);
             Stream<Path> s = Files.list(classes)) {
            List<Class<?>> all = new ArrayList<>();
            for (Path f : s.toList()) {
                String file = f.getFileName().toString();
                if (file.endsWith(".class")) all.add(Class.forName(file.replace(".class", ""), false, loader));
            }
            Set<Class<?>> mine = new HashSet<>(all);
            return all.stream().filter(c -> !c.isInterface())
                    .anyMatch(c -> Arrays.stream(c.getInterfaces()).anyMatch(mine::contains));
        } catch (Exception | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ compiling and running

    private static String compile(Map<String, String> files, Path out) {
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) return "No Java compiler found. Run the app with a JDK, not a JRE.";
        List<JavaFileObject> sources = new ArrayList<>();
        files.forEach((file, code) -> sources.add(new SimpleJavaFileObject(URI.create("string:///" + file), JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignore) { return code; }
        }));
        DiagnosticCollector<JavaFileObject> diags = new DiagnosticCollector<>();
        boolean ok = javac.getTask(null, null, diags, List.of("-d", out.toString(), "-proc:none", "-nowarn"), null, sources).call();
        if (ok) return null;
        StringBuilder sb = new StringBuilder();
        for (var d : diags.getDiagnostics()) {
            if (d.getKind() != Diagnostic.Kind.ERROR) continue;
            String file = d.getSource() == null ? "" : Path.of(d.getSource().toUri().getPath()).getFileName() + " ";
            sb.append(file).append("line ").append(d.getLineNumber()).append(": ").append(d.getMessage(null)).append('\n');
        }
        return sb.toString().strip();
    }

    private record Out(int code, String out, String err, boolean timedOut) {}

    /** Runs a class in its own Java process with the input typed into System.in. */
    private static Out exec(Path classes, String mainClass, String input, int seconds, int maxOutput) {
        try {
            Path in = classes.resolve("in.txt"), out = classes.resolve("out.txt"), err = classes.resolve("err.txt");
            Files.writeString(in, input.endsWith("\n") ? input : input + "\n");
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            ProcessBuilder pb = new ProcessBuilder(java, "-Xmx256m", "-XX:+UseSerialGC", "-cp", classes.toString(), mainClass)
                    .redirectInput(in.toFile()).redirectOutput(out.toFile()).redirectError(err.toFile());
            pb.environment().keySet().removeAll(List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS"));
            Process p = pb.start();
            boolean done = p.waitFor(seconds, TimeUnit.SECONDS);
            if (!done) p.destroyForcibly().waitFor();
            return new Out(done ? p.exitValue() : -1, head(out, maxOutput), head(err, 10_000), !done);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Ignores \r, spaces at the ends of lines and blank lines at the end. */
    static String normalize(String s) {
        return s.replace("\r", "").replaceAll("[ \t]+\n", "\n").replaceAll("[ \t]+$", "").replaceAll("\n+$", "");
    }

    private static void check(Map<String, String> files) {
        if (files == null || files.isEmpty()) throw new IllegalArgumentException("No files.");
        if (files.size() > 20) throw new IllegalArgumentException("At most 20 files.");
        for (String f : files.keySet())
            if (!f.matches("[A-Za-z_$][A-Za-z0-9_$]*\\.java"))
                throw new IllegalArgumentException("Bad file name: " + f + " (use a name like MyStack.java)");
    }

    private Path dir(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Bad problem name: " + name);
        Path d = root.resolve(name);
        if (!Files.isRegularFile(d.resolve("Problem.java"))) throw new NoSuchElementException("No problem named " + name);
        return d;
    }

    private static Map<String, String> javaFiles(Path dir) {
        Map<String, String> files = new TreeMap<>(Comparator.comparing((String f) -> !f.equals("Main.java")).thenComparing(f -> f));
        if (!Files.isDirectory(dir)) return files;
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(f -> f.toString().endsWith(".java")).forEach(f -> files.put(f.getFileName().toString(), read(f)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }

    private static String read(Path f) {
        try {
            return Files.readString(f, StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String head(Path f, int max) throws IOException {
        if (!Files.exists(f)) return "";
        byte[] b = Files.readAllBytes(f);
        String s = new String(b, 0, Math.min(b.length, max), StandardCharsets.UTF_8);
        return b.length > max ? s + "\n... (output cut off)" : s;
    }

    private static String unesc(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                sb.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
            } else sb.append(c);
        }
        return sb.toString();
    }

    private static Path tempDir() {
        try {
            return Files.createTempDirectory("2232lab-");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void delete(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
        } catch (IOException ignored) { }
    }

    private static String resource(String path) {
        try (var in = Judge.class.getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | NullPointerException e) {
            throw new IllegalStateException("Missing resource " + path, e);
        }
    }
}
