import java.util.ArrayList;

/**
 * AltecCheck - method-level checks that use ALTEC's own Appliance class.
 * Put this file in the same folder as altec.java (same package), then:
 *   javac altec.java AltecCheck.java
 *   java AltecCheck
 * Each line printed: TEST-ID | description | expected | actual | PASS/FAIL
 * It does not open the window and it does not change any ALTEC data files.
 */
public class AltecCheck {

    static int passed = 0, failed = 0;
    static final long HOUR = 3600000L;

    static void check(String id, String description, String expected, String actual) {
        boolean ok = expected.equals(actual);
        if (ok) passed++; else failed++;
        System.out.println(id + " | " + description + " | expected: " + expected
                + " | actual: " + actual + " | " + (ok ? "PASS" : "FAIL"));
    }

    /** Makes an appliance that has already run for the given milliseconds. */
    static altec.Appliance made(String name, double watts, int qty, long millis) {
        altec.Appliance a = new altec.Appliance("A000", name, watts, qty);
        a.totalTime = millis;
        return a;
    }

    static String kwh(altec.Appliance a) { return String.format("%.4f", a.getKWh(true)); }

    static String order(ArrayList<altec.Appliance> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(" > ");
            sb.append(list.get(i).name);
        }
        return sb.toString();
    }

    /** The same sort that the Sort by Consumption button runs in altec.java. */
    static void altecSort(ArrayList<altec.Appliance> list, boolean monitoring) {
        list.sort((a, b) -> Double.compare(b.getKWh(monitoring), a.getKWh(monitoring)));
    }

    static ArrayList<altec.Appliance> dataset(boolean ledFirst) {
        altec.Appliance d1 = made("Electric Fan", 34, 1, 8 * HOUR);
        altec.Appliance d2 = made("LED Bulb", 12, 5, 6 * HOUR);
        altec.Appliance d3 = made("Air Conditioner", 2000, 1, 4 * HOUR);
        altec.Appliance d4 = made("Test Unit", 100, 2, 5 * HOUR);
        altec.Appliance d5 = made("Rice Cooker", 700, 1, HOUR / 2);
        altec.Appliance d6 = made("Refrigerator", 150, 1, 24 * HOUR);
        altec.Appliance d7 = made("Laptop Charger", 60, 1, 6 * HOUR);
        ArrayList<altec.Appliance> list = new ArrayList<>();
        list.add(d1);
        if (ledFirst) { list.add(d2); } else { list.add(d7); }
        list.add(d3); list.add(d4); list.add(d5); list.add(d6);
        if (ledFirst) { list.add(d7); } else { list.add(d2); }
        return list;
    }

    public static void main(String[] args) {
        System.out.println("=== Consumption and cost (Appliance.getKWh) ===");
        check("CA-01", "100 W, quantity 2, 5 hours", "1.0000", kwh(made("T", 100, 2, 5 * HOUR)));
        check("CA-02", "same appliance, cost at P12.00 per kWh", "12.00",
                String.format("%.2f", made("T", 100, 2, 5 * HOUR).getKWh(true) * 12.0));
        check("CA-03", "D1 Electric Fan 34 W x1, 8 h", "0.2720", kwh(made("D1", 34, 1, 8 * HOUR)));
        check("CA-04", "D2 LED Bulb 12 W x5, 6 h", "0.3600", kwh(made("D2", 12, 5, 6 * HOUR)));
        check("CA-05", "D3 Air Conditioner 2000 W x1, 4 h", "8.0000", kwh(made("D3", 2000, 1, 4 * HOUR)));
        check("CA-06", "D4 Test Unit 100 W x2, 5 h", "1.0000", kwh(made("D4", 100, 2, 5 * HOUR)));
        check("CA-07", "D5 Rice Cooker 700 W x1, 0.5 h", "0.3500", kwh(made("D5", 700, 1, HOUR / 2)));
        check("CA-08", "D6 Refrigerator 150 W x1, 24 h", "3.6000", kwh(made("D6", 150, 1, 24 * HOUR)));
        check("CA-09", "D7 Laptop Charger 60 W x1, 6 h", "0.3600", kwh(made("D7", 60, 1, 6 * HOUR)));

        double total = 0;
        for (altec.Appliance a : dataset(true)) total += a.getKWh(true);
        check("CA-10", "dataset D1 to D7: total kWh and cost at P17.00", "13.9420 kWh, P237.01",
                String.format("%.4f kWh, P%.2f", total, total * 17.0));

        check("CA-11", "1000 W x1, 90 seconds", "0.0250", kwh(made("F", 1000, 1, 90_000L)));
        double tiny = made("F", 1, 1, 1000L).getKWh(true);
        check("CA-12", "1 W x1, 1 second is more than 0 and less than 0.000001 (not cut to 0)",
                "true", String.valueOf(tiny > 0 && tiny < 0.000001));
        check("CA-13", "2000 W x1, 45 minutes", "1.5000", kwh(made("F", 2000, 1, 45 * 60_000L)));
        check("CA-14", "100 W x2, 59 seconds", "0.0033", kwh(made("F", 100, 2, 59_000L)));
        check("CA-15", "500 W x1, 1 hour 1 second", "0.5001", kwh(made("F", 500, 1, HOUR + 1000L)));
        check("CA-16", "zero operating time", "0.0000", kwh(made("F", 750, 3, 0L)));
        check("CA-17", "100 W, 1 hour, quantity 1 / 2 / 3", "0.1000 / 0.2000 / 0.3000",
                kwh(made("Q", 100, 1, HOUR)) + " / " + kwh(made("Q", 100, 2, HOUR)) + " / " + kwh(made("Q", 100, 3, HOUR)));

        altec.Appliance onNoStart = made("N", 1000, 1, 0L);
        onNoStart.on = true; onNoStart.startTime = 0;
        check("CA-18", "appliance ON but startTime = 0 (turned ON while not monitoring) adds no time",
                "0.0000", kwh(onNoStart));

        altec.Appliance clockBack = made("C", 1000, 1, HOUR);
        clockBack.on = true; clockBack.startTime = System.currentTimeMillis() + 10 * 60_000L;
        check("CA-19", "start time 10 min in the future (clock set back): running part counts as 0",
                "1.0000", kwh(clockBack));

        altec.Appliance toggled = new altec.Appliance("A000", "X", 100, 1);
        toggled.turnOn(false);
        check("CA-20", "turnOn(false) keeps startTime at 0 and sets status ON",
                "on=true,startTime=0", "on=" + toggled.on + ",startTime=" + toggled.startTime);
        toggled.turnOff(false);
        check("CA-21", "turnOff(false) sets status OFF and adds no time",
                "on=false,totalTime=0", "on=" + toggled.on + ",totalTime=" + toggled.totalTime);

        System.out.println();
        System.out.println("=== Sorting (same code as the Sort by Consumption button) ===");
        ArrayList<altec.Appliance> list = dataset(true);
        altecSort(list, true);
        check("CA-22", "dataset sorted, highest kWh first",
                "Air Conditioner > Refrigerator > Test Unit > LED Bulb > Laptop Charger > Rice Cooker > Electric Fan",
                order(list));

        ArrayList<altec.Appliance> reversed = dataset(false);
        altecSort(reversed, true);
        check("CA-23", "equal values keep their current order (Laptop Charger was before LED Bulb)",
                "Air Conditioner > Refrigerator > Test Unit > Laptop Charger > LED Bulb > Rice Cooker > Electric Fan",
                order(reversed));

        ArrayList<altec.Appliance> before = dataset(true);
        String originalOrder = order(before);
        altecSort(before, true);
        check("CA-24", "the sort rearranges the stored list itself (original order is lost)",
                "true", String.valueOf(!order(before).equals(originalOrder)));

        ArrayList<altec.Appliance> empty = new ArrayList<>();
        altecSort(empty, true);
        ArrayList<altec.Appliance> one = new ArrayList<>();
        one.add(made("Solo", 100, 1, HOUR));
        altecSort(one, true);
        check("CA-25", "sorting an empty list and a one-item list gives no error",
                "size=0, Solo", "size=" + empty.size() + ", " + one.get(0).name);

        System.out.println();
        System.out.println("TOTAL: " + (passed + failed) + " checks, " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
