import java.util.*;

public class Problem extends LabProblem {

    public String title() { return "Sort the Words"; }

    public boolean requireInterfaces() { return true; }

    public String instructions() {
        return """
            Read one line from the console, break it into words, and print the words
            sorted A-Z, one per line.

            - Words are separated by one or more spaces.
            - Sort with String's compareTo: uppercase comes before lowercase (Zebra before apple).
            - Keep duplicates. If the line has no words, print nothing.

            You must use interfaces: declare an interface (WordSorter), a class that
            implements it (AlphabeticalSorter), and use it from Main:
                WordSorter sorter = new AlphabeticalSorter();
            """;
    }

    public void tests() {
        sample("banana apple cherry", "apple\nbanana\ncherry");
        sample("Zebra apple Mango", "Mango\nZebra\napple");

        test("single", "single");
        test("", "");
        test("   lots   of   spaces   ", "lots\nof\nspaces");
        test("b a b a", "a\na\nb\nb");
        test("c++ #hash 3d !bang", "!bang\n#hash\n3d\nc++");

        // A big test: make random words, and sort them with Java to get the expected output.
        List<String> words = new ArrayList<>();
        for (int i = 0; i < 20000; i++) words.add(Integer.toString(random.nextInt(1_000_000), 36));
        String input = String.join(" ", words);
        Collections.sort(words);
        test(input, String.join("\n", words));
    }
}
