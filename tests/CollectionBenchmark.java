import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * CollectionBenchmark - times the Java collections that ALTEC uses.
 * It does not need altec.java and does not touch any ALTEC data files.
 *   javac CollectionBenchmark.java
 *   java CollectionBenchmark
 * Every operation is run 5 times to warm up, then 30 times. The median time (in ms) is printed.
 * Copy the printed lines into Table B.4 of the manuscript (Appendix B).
 */
public class CollectionBenchmark {

    static final int[] SIZES = {100, 1_000, 10_000, 100_000};
    static final int WARMUP = 5;
    static final int RUNS = 30;
    static final int REPEATS = 1_000;      // "x1000" rows time 1,000 operations
    static volatile long sink;             // stops the JIT from removing the work

    /** Small stand-in for ALTEC's Appliance: a text ID like A001 and a number to sort by. */
    static class Item {
        final String id;
        final double kWh;
        Item(String id, double kWh) { this.id = id; this.kWh = kWh; }
    }

    static String idOf(int number) { return String.format("A%03d", number); }

    static <T> double medianMs(Supplier<T> setup, Consumer<T> timed) {
        for (int i = 0; i < WARMUP; i++) timed.accept(setup.get());
        double[] t = new double[RUNS];
        for (int i = 0; i < RUNS; i++) {
            T prepared = setup.get();
            long start = System.nanoTime();
            timed.accept(prepared);
            t[i] = (System.nanoTime() - start) / 1_000_000.0;
        }
        Arrays.sort(t);
        return (t[RUNS / 2 - 1] + t[RUNS / 2]) / 2.0;
    }

    static ArrayList<Item> filledList(int n, Random rnd) {
        ArrayList<Item> list = new ArrayList<>();
        for (int i = 1; i <= n; i++) list.add(new Item(idOf(i), rnd.nextDouble() * 1000));
        return list;
    }

    static Map<String, Item> filledMap(ArrayList<Item> list) {
        Map<String, Item> map = new HashMap<>();
        for (Item it : list) map.put(it.id, it);
        return map;
    }

    public static void main(String[] args) {
        System.out.println("Environment");
        System.out.println("  Java version : " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        System.out.println("  OS           : " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch"));
        System.out.println("  CPU cores    : " + Runtime.getRuntime().availableProcessors());
        System.out.println("  Max heap (MB): " + Runtime.getRuntime().maxMemory() / (1024 * 1024));
        System.out.println("  Warm-up runs : " + WARMUP + ", measured runs: " + RUNS + ", statistic: median (ms)");
        System.out.println();
        System.out.printf("%-38s", "Operation");
        for (int n : SIZES) System.out.printf("%12s", "n=" + n);
        System.out.println();

        String[] names = {
            "ArrayList add (n appends)",
            "ArrayList get (n reads)",
            "ArrayList remove(0) x1000",
            "ArrayList indexOf by object x1000",
            "HashMap put (n inserts)",
            "HashMap get by ID x1000",
            "HashMap remove by ID x1000",
            "ArrayList.sort with comparator (n)"
        };
        double[][] r = new double[names.length][SIZES.length];

        for (int s = 0; s < SIZES.length; s++) {
            final int n = SIZES[s];
            final Random rnd = new Random(12345);
            final int[] probe = new int[REPEATS];
            for (int i = 0; i < REPEATS; i++) probe[i] = 1 + rnd.nextInt(n);

            final ArrayList<Item> base = filledList(n, rnd);
            final Map<String, Item> baseMap = filledMap(base);

            r[0][s] = medianMs(() -> 0, x -> {
                ArrayList<Item> list = new ArrayList<>();
                for (int i = 1; i <= n; i++) list.add(base.get(i - 1));
                sink = list.size();
            });
            r[1][s] = medianMs(() -> 0, x -> {
                double sum = 0;
                for (int i = 0; i < n; i++) sum += base.get(i).kWh;
                sink = (long) sum;
            });
            r[2][s] = medianMs(() -> new ArrayList<>(base), list -> {
                int removals = Math.min(REPEATS, n);
                for (int i = 0; i < removals; i++) list.remove(0);
                sink = list.size();
            });
            r[3][s] = medianMs(() -> 0, x -> {
                long found = 0;
                for (int p : probe) found += base.indexOf(base.get(p - 1));
                sink = found;
            });
            r[4][s] = medianMs(() -> 0, x -> {
                Map<String, Item> map = new HashMap<>();
                for (Item it : base) map.put(it.id, it);
                sink = map.size();
            });
            r[5][s] = medianMs(() -> 0, x -> {
                long found = 0;
                for (int p : probe) if (baseMap.get(idOf(p)) != null) found++;
                sink = found;
            });
            r[6][s] = medianMs(() -> new HashMap<>(baseMap), map -> {
                for (int p : probe) map.remove(idOf(p));
                sink = map.size();
            });
            r[7][s] = medianMs(() -> new ArrayList<>(base), list -> {
                list.sort((a, b) -> Double.compare(b.kWh, a.kWh));
                sink = list.size();
            });
        }

        for (int o = 0; o < names.length; o++) {
            System.out.printf("%-38s", names[o]);
            for (int s = 0; s < SIZES.length; s++) System.out.printf("%12.3f", r[o][s]);
            System.out.println();
        }
        System.out.println();
        System.out.println("Note: 'x1000' rows time 1,000 operations on a collection built beforehand.");
        System.out.println("      The ID text is built inside the HashMap get/remove timing, as ALTEC builds it when it searches.");
    }
}
