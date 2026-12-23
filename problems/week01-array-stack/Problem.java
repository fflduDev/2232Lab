import java.util.*;

public class Problem extends LabProblem {

    public String title() { return "Array Stack"; }

    public boolean requireInterfaces() { return true; }

    public String instructions() {
        return """
            Build a stack on top of an array (no java.util collections), then use it to
            carry out commands, one per line:

                push X     push the number X        (prints nothing)
                pop        remove and print the top number
                peek       print the top number
                size       print how many numbers are on the stack
                isEmpty    print true or false

            Commands never pop or peek an empty stack. The array must grow when it's full.

            You must use interfaces: put the stack's methods in an interface (IntStack),
            implement it in a class (ArrayStack), and use it from Main:
                IntStack stack = new ArrayStack();
            """;
    }

    public void tests() {
        sample("push 1\npush 2\npeek\nsize\npop\npop\nisEmpty", "2\n2\n2\n1\ntrue");
        sample("isEmpty\nsize", "true\n0");

        test("push -5\npop\nisEmpty", "-5\ntrue");
        test("push 7\npush 7\npop\npeek\nsize", "7\n7\n1");
        test("push 0\nisEmpty", "false");
        randomTest(500);
        randomTest(100_000);   // the array has to grow many times
    }

    /** n random commands. Java's ArrayDeque works out the right output. */
    void randomTest(int n) {
        StringJoiner in = new StringJoiner("\n"), out = new StringJoiner("\n");
        ArrayDeque<Integer> stack = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            int r = random.nextInt(10);
            if (stack.isEmpty() || r < 6) {
                int x = random.nextInt(2001) - 1000;
                stack.push(x);
                in.add("push " + x);
            } else if (r < 8) { in.add("pop"); out.add("" + stack.pop()); }
            else if (r == 8) { in.add("peek"); out.add("" + stack.peek()); }
            else { in.add("size"); out.add("" + stack.size()); }
        }
        test(in.toString(), out.toString());
    }
}
