import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowEvent;
import java.io.File;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

/**
 * Runs the REAL altec.java (unchanged) and answers its dialogs from a script,
 * to check test cases TV-12 to TV-17. Run with:  java -Djava.awt.headless=true -Duser.home=/tmp/altec_test_home AltecTv
 */
public class AltecTv {

    // ---------------------------------------------------------------- dialog driver ----------
    static final ConcurrentLinkedQueue<String[]> script = new ConcurrentLinkedQueue<>(); // {button, field1, field2...}
    static final List<String> dialogLog = new CopyOnWriteArrayList<>();
    static final Set<Object> handled = Collections.newSetFromMap(new IdentityHashMap<>());

    static void collect(Container c, List<Component> out) {
        for (Component k : c.getComponents()) {
            out.add(k);
            if (k instanceof Container cc) collect(cc, out);
        }
    }

    static void startDriver() { /* dialogs are answered by the stand-in JOptionPane */ }

    // ---------------------------------------------------------------- helpers ----------------
    static void setf(Object o, String f, Object v) throws Exception {
        Field x = altec.class.getDeclaredField(f);
        x.setAccessible(true);
        x.set(o, v);
    }

    static void call(altec app, String method) throws Exception {
        Method m = altec.class.getDeclaredMethod(method);
        m.setAccessible(true);
        m.invoke(app);
    }

    /** Builds an altec object WITHOUT opening a window: runs the same steps as the constructor, minus the JFrame part. */
    static altec newApp() throws Exception {
        Field uf = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) uf.get(null);
        altec app = (altec) unsafe.allocateInstance(altec.class);
        String folder = System.getProperty("user.home") + File.separator + "ALTEC";
        setf(app, "appliances", new ArrayList<altec.Appliance>());
        setf(app, "applianceMap", new HashMap<String, altec.Appliance>());
        setf(app, "records", new ArrayList<altec.MonthlyRecord>());
        setf(app, "nextApplianceNumber", 1);
        setf(app, "folder", folder);
        setf(app, "appliancesFile", Paths.get(folder, "altec_appliances.csv"));
        setf(app, "recordsFile", Paths.get(folder, "altec_records.csv"));
        setf(app, "settingsFile", Paths.get(folder, "altec_settings.txt"));
        setf(app, "rate", 12.0);
        setf(app, "budget", 2000.0);
        setf(app, "monitoringStart", java.time.LocalDate.now());
        setf(app, "monitoring", false);
        new File(folder).mkdirs();
        call(app, "loadSettings");
        call(app, "loadRecords");
        call(app, "loadAppliances");
        call(app, "createDashboardPanel");
        call(app, "createAppliancesPanel");
        call(app, "createRecordsPanel");
        call(app, "createBudgetPanel");
        call(app, "updateAll");
        return app;
    }

    /** Same three calls that the window-closing listener in altec.java makes. */
    static void closeApp(altec app) throws Exception {
        call(app, "saveAppliances");
        call(app, "saveRecords");
        call(app, "saveSettings");
    }

    static void action(altec app, String method) throws Exception { call(app, method); }

    @SuppressWarnings("unchecked")
    static <T> T get(Object o, String f) throws Exception {
        Field x = altec.class.getDeclaredField(f);
        x.setAccessible(true);
        return (T) x.get(o);
    }

    static void wipe() throws Exception {
        Path dir = Paths.get(System.getProperty("user.home"), "ALTEC");
        if (Files.exists(dir)) {
            try (var s = Files.walk(dir)) {
                s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    static void addAppliance(altec app, String name, String watts, String qty) throws Exception {
        script.add(new String[]{"OK", name, watts, qty});
        action(app, "addAppliance");
    }

    static void select(altec app, int row) throws Exception {
        JTable t = get(app, "applianceTable");
        t.setRowSelectionInterval(row, row);
    }

    static void startMonitoring(altec app) throws Exception {
        script.add(new String[]{"Yes"});
        script.add(new String[]{"OK"});
        action(app, "startMonitoring");
    }

    static ArrayList<altec.Appliance> list(altec app) throws Exception { return get(app, "appliances"); }
    static Map<String, altec.Appliance> map(altec app) throws Exception { return get(app, "applianceMap"); }
    static ArrayList<altec.MonthlyRecord> recs(altec app) throws Exception { return get(app, "records"); }

    static int pass = 0, fail = 0;
    static void result(String id, String name, boolean ok) {
        if (ok) pass++; else fail++;
        System.out.println(">>> " + id + " " + name + ": " + (ok ? "PASS" : "FAIL"));
        System.out.println();
    }
    static void say(String s) { System.out.println("    " + s); }
    static String lastDialogs(int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < dialogLog.size(); i++) sb.append("      dialog ").append(dialogLog.get(i)).append('\n');
        return sb.toString().replaceAll("\n$", "");
    }

    // ---------------------------------------------------------------- tests ------------------
    static void tv12() throws Exception {
        System.out.println("=== TV-12 Fractional Operating Time ===");
        wipe();
        // (a) direct values on the real Appliance class
        altec.Appliance a = new altec.Appliance("A000", "T", 1000, 1);
        a.totalTime = 90_000L;
        String k90 = String.format("%.4f", a.getKWh(true));
        say("1000 W, 90 s -> hours=" + a.getHours(true) + " kWh=" + k90 + " (expected 0.0250)");
        altec.Appliance b = new altec.Appliance("A000", "T", 1, 1);
        b.totalTime = 1000L;
        say("1 W, 1 s -> kWh=" + b.getKWh(true) + " (must be > 0, about 2.78E-7)");
        // (b) through the running program
        altec app = newApp();
        addAppliance(app, "Fractional Test", "1000", "1");
        startMonitoring(app);
        select(app, 0);
        action(app, "toggleAppliance");          // ON
        Thread.sleep(3500);
        action(app, "toggleAppliance");          // OFF
        altec.Appliance x = list(app).get(0);
        double expected = 1000 * 1 * (x.totalTime / 3_600_000.0) / 1000.0;
        javax.swing.table.DefaultTableModel m = get(app, "applianceModel");
        say("real program: ON for ~3.5 s -> totalTime=" + x.totalTime + " ms, hours=" + String.format("%.6f", x.getHours(true))
                + ", kWh=" + String.format("%.6f", x.getKWh(true)) + ", table shows Hours=" + m.getValueAt(0, 5)
                + " kWh=" + m.getValueAt(0, 6));
        boolean ok = k90.equals("0.0250") && b.getKWh(true) > 0 && b.getKWh(true) < 1e-6
                && x.totalTime >= 3300 && x.totalTime <= 4600
                && Math.abs(x.getKWh(true) - expected) < 1e-12
                && m.getValueAt(0, 6).equals(String.format("%.4f", expected));
        closeApp(app);
        result("TV-12", "kWh uses elapsed milliseconds (no loss of seconds)", ok);
    }

    static void tv13() throws Exception {
        System.out.println("=== TV-13 Appliance Persistence ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Electric Fan", "34", "1");
        addAppliance(app, "LED Bulb", "12", "5");
        addAppliance(app, "Air Conditioner", "2000", "1");
        select(app, 1);
        action(app, "toggleAppliance");          // LED Bulb ON (monitoring inactive)
        closeApp(app);
        altec app2 = newApp();
        ArrayList<altec.Appliance> l = list(app2);
        StringBuilder sb = new StringBuilder();
        for (altec.Appliance a : l) sb.append(a.id).append(' ').append(a.name).append(' ').append(a.watts).append('W').append(" x").append(a.quantity).append(a.on ? " ON" : " OFF").append("; ");
        say("after reopening: " + sb);
        say("ID map keys: " + new TreeSet<>(map(app2).keySet()));
        boolean ok = l.size() == 3
                && l.get(0).id.equals("A001") && l.get(0).name.equals("Electric Fan") && l.get(0).watts == 34 && l.get(0).quantity == 1 && !l.get(0).on
                && l.get(1).id.equals("A002") && l.get(1).name.equals("LED Bulb") && l.get(1).watts == 12 && l.get(1).quantity == 5 && l.get(1).on
                && l.get(2).id.equals("A003") && l.get(2).name.equals("Air Conditioner") && l.get(2).watts == 2000 && !l.get(2).on
                && map(app2).size() == 3;
        closeApp(app2);
        result("TV-13", "saved appliance information is retrieved", ok);
    }

    static void tv14() throws Exception {
        System.out.println("=== TV-14 Active Monitoring Persistence ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Fan", "1000", "1");
        startMonitoring(app);
        select(app, 0);
        action(app, "toggleAppliance");          // ON, monitoring ACTIVE
        Thread.sleep(3000);
        closeApp(app);                           // window closing saves files
        Thread.sleep(2500);                      // program stays closed for 2.5 s
        altec app2 = newApp();
        boolean mon2 = (Boolean) get(app2, "monitoring");
        altec.Appliance a2 = list(app2).get(0);
        boolean on2 = a2.on;
        long t2 = a2.totalTime;
        say("reopened: monitoring=" + mon2 + ", appliance ON=" + on2 + ", totalTime=" + t2 + " ms (about 5500 expected: 3000 running + 2500 closed)");
        select(app2, 0);
        action(app2, "toggleAppliance");         // OFF
        long afterOff = a2.totalTime;
        say("turned OFF: totalTime=" + afterOff + " ms");
        closeApp(app2);
        Thread.sleep(1500);
        altec app3 = newApp();
        boolean mon3 = (Boolean) get(app3, "monitoring");
        altec.Appliance a3 = list(app3).get(0);
        say("reopened again with the appliance OFF: monitoring=" + mon3 + ", ON=" + a3.on + ", totalTime=" + a3.totalTime + " ms (must equal " + afterOff + ": no double counting)");
        boolean ok = mon2 && on2 && t2 >= 5300 && t2 <= 7500 && afterOff >= t2 && afterOff <= t2 + 500
                && mon3 && !a3.on && a3.totalTime == afterOff;
        closeApp(app3);
        result("TV-14", "monitoring state and saved timing are restored, closed time counted once", ok);
    }

    static void tv15() throws Exception {
        System.out.println("=== TV-15 Invalid Numeric Input ===");
        wipe();
        altec app = newApp();
        String[] badWatts = {"", "abc", "0", "-5", "NaN", "Infinity", "1e309"};
        String[] badQty = {"", "abc", "0", "-1", "2.5", "99999999999"};
        int firstLog = dialogLog.size();
        boolean allRejected = true;
        String errText = "Enter a valid name, positive wattage, and positive quantity.";
        for (String w : badWatts) {
            script.add(new String[]{"OK", "Test", w, "1"});
            script.add(new String[]{"OK"});
            action(app, "addAppliance");
            boolean rejected = list(app).isEmpty() && dialogLog.get(dialogLog.size() - 1).contains(errText);
            say("wattage '" + w + "' -> " + (rejected ? "rejected with message" : "NOT REJECTED"));
            allRejected &= rejected;
        }
        for (String q : badQty) {
            script.add(new String[]{"OK", "Test", "100", q});
            script.add(new String[]{"OK"});
            action(app, "addAppliance");
            boolean rejected = list(app).isEmpty() && dialogLog.get(dialogLog.size() - 1).contains(errText);
            say("quantity '" + q + "' -> " + (rejected ? "rejected with message" : "NOT REJECTED"));
            allRejected &= rejected;
        }
        script.add(new String[]{"OK", "", "100", "1"});
        script.add(new String[]{"OK"});
        action(app, "addAppliance");
        boolean blankName = list(app).isEmpty();
        say("blank name -> " + (blankName ? "rejected" : "NOT REJECTED"));
        double rate0 = (Double) get(app, "rate");
        boolean ratesOk = true;
        for (String r : new String[]{"", "abc", "0", "-1", "NaN", "Infinity", "1e309"}) {
            script.add(new String[]{"OK", r});
            script.add(new String[]{"OK"});
            action(app, "setRate");
            boolean rej = ((Double) get(app, "rate")) == rate0 && dialogLog.get(dialogLog.size() - 1).contains("Please enter a valid positive rate.");
            say("rate '" + r + "' -> " + (rej ? "rejected, rate unchanged (" + rate0 + ")" : "NOT REJECTED"));
            ratesOk &= rej;
        }
        double budget0 = (Double) get(app, "budget");
        boolean budgetOk = true;
        for (String r : new String[]{"", "abc", "-1", "NaN", "Infinity", "1e309"}) {
            script.add(new String[]{"OK", r});
            script.add(new String[]{"OK"});
            action(app, "setBudget");
            boolean rej = ((Double) get(app, "budget")) == budget0 && dialogLog.get(dialogLog.size() - 1).contains("Please enter a valid budget.");
            say("budget '" + r + "' -> " + (rej ? "rejected, budget unchanged (" + budget0 + ")" : "NOT REJECTED"));
            budgetOk &= rej;
        }
        // positive controls: valid values must be accepted, so the test is not just rejecting everything
        addAppliance(app, "Valid Fan", "34", "1");
        script.add(new String[]{"OK", "0"});
        action(app, "setBudget");
        boolean validAccepted = list(app).size() == 1 && ((Double) get(app, "budget")) == 0.0;
        say("controls: valid appliance accepted=" + (list(app).size() == 1) + ", budget 0 accepted=" + (((Double) get(app, "budget")) == 0.0));
        // observation: very large values are accepted (no upper limit)
        addAppliance(app, "Huge", "1e308", "2");
        say("observation: wattage 1e308 with quantity 2 -> " + (list(app).size() == 2 ? "ACCEPTED (no upper limit)" : "rejected"));
        closeApp(app);
        result("TV-15", "invalid values rejected with an error message", allRejected && blankName && ratesOk && budgetOk && validAccepted);
    }

    static void recordPersistence(String id) throws Exception {
        System.out.println("=== " + id + " Record Persistence ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Fan", "1000", "1");
        startMonitoring(app);
        select(app, 0);
        action(app, "toggleAppliance");
        Thread.sleep(2500);
        action(app, "toggleAppliance");
        script.add(new String[]{"Yes"});
        script.add(new String[]{"OK", "Test-Period-1"});
        script.add(new String[]{"OK"});
        int from = dialogLog.size();
        action(app, "stopMonitoring");
        altec.MonthlyRecord r1 = recs(app).get(0);
        say("saved record: label=" + r1.label + ", " + r1.startDate + " to " + r1.endDate + ", kWh=" + r1.kWh + ", cost=" + r1.cost);
        say(lastDialogs(from).replace("\n", "\n    "));
        boolean reset = !((Boolean) get(app, "monitoring")) && list(app).get(0).totalTime == 0;
        say("after saving: monitoring=" + get(app, "monitoring") + ", appliance totalTime=" + list(app).get(0).totalTime);
        closeApp(app);
        altec app2 = newApp();
        altec.MonthlyRecord r2 = recs(app2).size() == 1 ? recs(app2).get(0) : null;
        javax.swing.table.DefaultTableModel m = get(app2, "recordsModel");
        say("after reopening: records=" + recs(app2).size() + (r2 == null ? "" : ", label=" + r2.label + ", kWh=" + r2.kWh + ", cost=" + r2.cost)
                + ", Records table rows=" + m.getRowCount());
        boolean ok = reset && r2 != null && r2.label.equals("Test-Period-1") && r2.kWh == r1.kWh && r2.cost == r1.cost
                && r2.startDate.equals(r1.startDate) && r2.endDate.equals(r1.endDate) && m.getRowCount() == 1;
        closeApp(app2);
        result(id, "saved monitoring records are loaded and displayed", ok);
    }

    static void tv16() throws Exception { recordPersistence("TV-16"); }

    static void tv17() throws Exception {
        System.out.println("=== TV-17 Appliance Search ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Electric Fan", "34", "1");
        addAppliance(app, "LED Bulb", "12", "5");
        addAppliance(app, "Air Conditioner", "2000", "1");
        boolean ok = true;
        JTable t = get(app, "applianceTable");
        for (String id : new String[]{"A002", "a002", " A002 "}) {
            script.add(new String[]{"OK", id});
            script.add(new String[]{"OK"});
            int from = dialogLog.size();
            action(app, "searchAppliance");
            String found = dialogLog.get(dialogLog.size() - 1);
            int[] sel = new int[]{t.getSelectedRow()};
            boolean good = found.contains("Appliance Found!") && found.contains("Name: LED Bulb") && sel[0] == 1;
            say("search '" + id + "' -> " + (good ? "found LED Bulb, row " + sel[0] + " highlighted" : "FAILED: " + found));
            ok &= good;
        }
        say("   details shown: " + dialogLog.get(dialogLog.size() - 1).replaceAll(".*\\] ", "").replaceAll("  -> click.*", ""));
        script.add(new String[]{"OK", "A999"});
        script.add(new String[]{"OK"});
        action(app, "searchAppliance");
        String nf = dialogLog.get(dialogLog.size() - 1);
        boolean g1 = nf.contains("No appliance was found with ID: A999");
        say("search 'A999' -> " + (g1 ? "not-found message shown" : "FAILED: " + nf));
        script.add(new String[]{"OK", ""});
        script.add(new String[]{"OK"});
        action(app, "searchAppliance");
        String em = dialogLog.get(dialogLog.size() - 1);
        boolean g2 = em.contains("Please enter an appliance ID.");
        say("search '' (empty) -> " + (g2 ? "'Please enter an appliance ID.' shown" : "FAILED: " + em));
        script.add(new String[]{"Cancel"});
        int before = dialogLog.size();
        action(app, "searchAppliance");
        boolean g3 = dialogLog.size() == before + 1;
        say("search Cancel -> " + (g3 ? "no further message (nothing happens)" : "FAILED"));
        // search after deleting an appliance
        select(app, 1);
        script.add(new String[]{"Yes"});
        action(app, "deleteAppliance");
        script.add(new String[]{"OK", "A002"});
        script.add(new String[]{"OK"});
        action(app, "searchAppliance");
        boolean g4 = dialogLog.get(dialogLog.size() - 1).contains("No appliance was found with ID: A002") && list(app).size() == 2 && map(app).size() == 2;
        say("delete A002, then search 'A002' -> " + (g4 ? "not found; list=2, map=2 (in step)" : "FAILED"));
        // empty list message
        wipe();
        altec empty = newApp();
        script.add(new String[]{"OK"});
        action(empty, "searchAppliance");
        boolean g5 = dialogLog.get(dialogLog.size() - 1).contains("No appliances are available to search.");
        say("search with an empty list -> " + (g5 ? "'No appliances are available to search.' shown" : "FAILED"));
        closeApp(app);
        closeApp(empty);
        result("TV-17", "existing ID found, nonexistent/empty IDs show a message", ok && g1 && g2 && g3 && g4 && g5);
    }


    // ---------------------------------------------------------------- TV-01 to TV-11 --------
    static final String PESO = "\u20B1";

    static JPanel panelOf(altec app, String creator) throws Exception {
        Method m = altec.class.getDeclaredMethod(creator);
        m.setAccessible(true);
        return (JPanel) m.invoke(app);
    }

    static JButton findButton(Container c, String text) {
        List<Component> all = new ArrayList<>();
        collect(c, all);
        for (Component k : all) if (k instanceof JButton b && text.equals(b.getText())) return b;
        return null;
    }

    static javax.swing.table.DefaultTableModel model(altec app, String f) throws Exception { return get(app, f); }

    static void tv01() throws Exception {
        System.out.println("=== TV-01 Add an appliance ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Electric Fan", "34", "1");
        javax.swing.table.DefaultTableModel m = model(app, "applianceModel");
        altec.Appliance a = list(app).get(0);
        say("list size=" + list(app).size() + "; table rows=" + m.getRowCount() + "; row 0 = "
                + m.getValueAt(0, 0) + ", " + m.getValueAt(0, 1) + ", " + m.getValueAt(0, 2) + ", " + m.getValueAt(0, 3) + ", "
                + m.getValueAt(0, 4) + ", " + m.getValueAt(0, 5) + ", " + m.getValueAt(0, 6) + ", " + m.getValueAt(0, 7));
        boolean ok = list(app).size() == 1 && a.id.equals("A001") && a.name.equals("Electric Fan") && a.watts == 34 && a.quantity == 1
                && m.getRowCount() == 1 && m.getValueAt(0, 1).equals("Electric Fan") && m.getValueAt(0, 4).equals("OFF")
                && Files.readAllLines(Paths.get(System.getProperty("user.home"), "ALTEC", "altec_appliances.csv")).size() == 1;
        closeApp(app);
        result("TV-01", "appliance added and displayed", ok);
    }

    static void tv02() throws Exception {
        System.out.println("=== TV-02 Remove an appliance ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Electric Fan", "34", "1");
        addAppliance(app, "LED Bulb", "12", "5");
        select(app, 0);
        script.add(new String[]{"No"});
        action(app, "deleteAppliance");
        boolean keptOnNo = list(app).size() == 2;
        say("Delete, answer No -> list size " + list(app).size());
        select(app, 0);
        script.add(new String[]{"Yes"});
        action(app, "deleteAppliance");
        javax.swing.table.DefaultTableModel m = model(app, "applianceModel");
        say("Delete, answer Yes -> list size " + list(app).size() + ", table rows " + m.getRowCount() + ", remaining row = " + m.getValueAt(0, 1)
                + ", map size " + map(app).size() + ", A001 in map=" + map(app).containsKey("A001"));
        boolean ok = keptOnNo && list(app).size() == 1 && m.getRowCount() == 1 && m.getValueAt(0, 1).equals("LED Bulb")
                && map(app).size() == 1 && !map(app).containsKey("A001");
        closeApp(app);
        result("TV-02", "selected appliance removed from list and table", ok);
    }

    static void tv03_04() throws Exception {
        System.out.println("=== TV-03 / TV-04 Consumption and cost (dataset D1-D7 at P17.00) ===");
        wipe();
        altec app = newApp();
        String[][] d = {{"Electric Fan", "34", "1", "8"}, {"LED Bulb", "12", "5", "6"}, {"Air Conditioner", "2000", "1", "4"},
                {"Test Unit", "100", "2", "5"}, {"Rice Cooker", "700", "1", "0.5"}, {"Refrigerator", "150", "1", "24"}, {"Laptop Charger", "60", "1", "6"}};
        for (String[] r : d) addAppliance(app, r[0], r[1], r[2]);
        script.add(new String[]{"OK", "17"});
        action(app, "setRate");
        for (int i = 0; i < d.length; i++) list(app).get(i).totalTime = (long) (Double.parseDouble(d[i][3]) * 3_600_000L);
        action(app, "updateAll");
        javax.swing.table.DefaultTableModel m = model(app, "applianceModel");
        String[] kwh = {"0.2720", "0.3600", "8.0000", "1.0000", "0.3500", "3.6000", "0.3600"};
        String[] cost = {PESO + "4.62", PESO + "6.12", PESO + "136.00", PESO + "17.00", PESO + "5.95", PESO + "61.20", PESO + "6.12"};
        boolean kOk = true, cOk = true;
        for (int i = 0; i < d.length; i++) {
            kOk &= m.getValueAt(i, 6).equals(kwh[i]);
            cOk &= m.getValueAt(i, 7).equals(cost[i]);
            say(d[i][0] + ": kWh " + m.getValueAt(i, 6) + " (expected " + kwh[i] + "), cost " + m.getValueAt(i, 7) + " (expected " + cost[i] + ")");
        }
        String u = ((JLabel) get(app, "dashboardUsage")).getText();
        String c = ((JLabel) get(app, "dashboardCost")).getText();
        say("Dashboard: " + u + " | " + c);
        kOk &= u.equals("Current Period Consumption: 13.9420 kWh");
        cOk &= c.equals("Current Period Estimated Cost: " + PESO + "237.01");
        closeApp(app);
        result("TV-03", "consumption equals manual calculation (13.9420 kWh total)", kOk);
        result("TV-04", "cost equals kWh x rate (P237.01 total)", cOk);
    }

    static void tv05_recordSaved() throws Exception {
        System.out.println("=== TV-05 Save a monitoring record ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Fan", "1000", "1");
        startMonitoring(app);
        list(app).get(0).totalTime = 3_600_000L;          // 1 hour of operation, set directly
        script.add(new String[]{"Yes"});
        script.add(new String[]{"OK", "Test-Period-1"});
        script.add(new String[]{"OK"});
        action(app, "stopMonitoring");
        altec.MonthlyRecord r = recs(app).get(0);
        javax.swing.table.DefaultTableModel m = model(app, "recordsModel");
        say("record: " + r.label + ", " + r.startDate + ", " + r.endDate + ", " + r.kWh + " kWh, cost " + r.cost
                + "; Records table: " + m.getValueAt(0, 0) + " | " + m.getValueAt(0, 1) + " | " + m.getValueAt(0, 2) + " | " + m.getValueAt(0, 3) + " | " + m.getValueAt(0, 4));
        say("fields of MonthlyRecord: " + java.util.Arrays.toString(altec.MonthlyRecord.class.getDeclaredFields()).replaceAll("[a-z.]*altec\\$MonthlyRecord\\.|java\\.[a-z.]*|\\bjava.lang.", ""));
        boolean hasRate = false;
        for (Field f : altec.MonthlyRecord.class.getDeclaredFields()) if (f.getName().toLowerCase().contains("rate")) hasRate = true;
        say("record has a rate field: " + hasRate);
        boolean ok = recs(app).size() == 1 && r.label.equals("Test-Period-1") && Math.abs(r.kWh - 1.0) < 1e-9 && m.getRowCount() == 1
                && m.getValueAt(0, 3).equals("1.0000") && m.getValueAt(0, 4).equals(PESO + "12.00");
        closeApp(app);
        result("TV-05", "record saved and shown (label, dates, kWh, cost; NO rate field: " + !hasRate + ")", ok);
    }

    static void tv06_recordsReopen() throws Exception { recordPersistence("TV-06"); }

    static void tv07() throws Exception {
        System.out.println("=== TV-07 Start and stop monitoring ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Fan", "1000", "1");
        String s0 = ((JLabel) get(app, "monitoringStatus")).getText();
        startMonitoring(app);
        String s1 = ((JLabel) get(app, "monitoringStatus")).getText();
        select(app, 0);
        action(app, "toggleAppliance");
        Thread.sleep(2000);
        long tracked = list(app).get(0).getElapsedMillis(true);
        script.add(new String[]{"Yes"});
        script.add(new String[]{"OK", "Period"});
        script.add(new String[]{"OK"});
        action(app, "stopMonitoring");
        String s2 = ((JLabel) get(app, "monitoringStatus")).getText();
        say("before start: '" + s0 + "'; after start: '" + s1 + "'; running ~2 s tracked " + tracked + " ms; after finish: '" + s2 + "'");
        boolean ok = s0.equals("Monitoring: INACTIVE") && s1.startsWith("Monitoring: ACTIVE | Started: ") && tracked >= 1800 && tracked <= 3500
                && s2.equals("Monitoring: INACTIVE");
        closeApp(app);
        result("TV-07", "monitoring status and tracked time follow start and stop", ok);
    }

    static void tv08_09() throws Exception {
        System.out.println("=== TV-08 / TV-09 Sort by Consumption ===");
        wipe();
        altec app = newApp();
        // empty list first (TV-09), using the real Sort button
        JPanel p = panelOf(app, "createAppliancesPanel");
        action(app, "updateAll");
        JButton sort = findButton(p, "Sort by Consumption");
        boolean noError = true;
        try { sort.doClick(); } catch (Throwable t) { noError = false; say("exception: " + t); }
        boolean empty = list(app).isEmpty() && model(app, "applianceModel").getRowCount() == 0;
        say("empty list: Sort button clicked, exception=" + !noError + ", list size " + list(app).size() + ", table rows " + model(app, "applianceModel").getRowCount());
        // TV-08: different consumption values
        addAppliance(app, "C", "100", "1");
        addAppliance(app, "A", "1000", "1");
        addAppliance(app, "B", "500", "1");
        for (altec.Appliance a : list(app)) a.totalTime = 3_600_000L;
        p = panelOf(app, "createAppliancesPanel");
        action(app, "updateAll");
        sort = findButton(p, "Sort by Consumption");
        sort.doClick();
        javax.swing.table.DefaultTableModel m = model(app, "applianceModel");
        String order = m.getValueAt(0, 1) + "," + m.getValueAt(1, 1) + "," + m.getValueAt(2, 1);
        say("added in order C, A, B (100 W, 1000 W, 500 W, 1 h each) -> after Sort the table shows " + order
                + " with kWh " + m.getValueAt(0, 6) + ", " + m.getValueAt(1, 6) + ", " + m.getValueAt(2, 6));
        boolean ok8 = order.equals("A,B,C") && list(app).get(0).name.equals("A");
        closeApp(app);
        result("TV-08", "appliances arranged from highest to lowest consumption", ok8);
        result("TV-09", "sorting an empty list gives no error", noError && empty);
    }

    static void tv10_11() throws Exception {
        System.out.println("=== TV-10 / TV-11 Search by ID ===");
        wipe();
        altec app = newApp();
        addAppliance(app, "Electric Fan", "34", "1");
        addAppliance(app, "LED Bulb", "12", "5");
        script.add(new String[]{"OK", "A001"});
        script.add(new String[]{"OK"});
        action(app, "searchAppliance");
        String found = dialogLog.get(dialogLog.size() - 1);
        boolean ok10 = found.contains("Appliance Found!") && found.contains("ID: A001") && found.contains("Name: Electric Fan");
        say("existing ID A001 -> " + found.replaceAll(".*\\] ", "").replaceAll("  -> click.*", ""));
        script.add(new String[]{"OK", "A777"});
        script.add(new String[]{"OK"});
        action(app, "searchAppliance");
        String nf = dialogLog.get(dialogLog.size() - 1);
        boolean ok11 = nf.contains("No appliance was found with ID: A777");
        say("nonexistent ID A777 -> " + nf.replaceAll(".*\\] ", "").replaceAll("  -> click.*", ""));
        closeApp(app);
        result("TV-10", "existing ID is found and displayed", ok10);
        result("TV-11", "nonexistent ID shows a not-found message", ok11);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("java " + System.getProperty("java.version") + ", user.home=" + System.getProperty("user.home")
                + ", headless=" + GraphicsEnvironment.isHeadless());
        String home = System.getProperty("user.home").toLowerCase();
        if (!home.contains("altec_test")) {
            System.out.println("STOP: this test deletes the ALTEC data folder inside user.home.");
            System.out.println("Run it with a test folder, for example: -Duser.home=/tmp/altec_test_home");
            System.exit(2);
        }
        startDriver();
        tv01(); tv02(); tv03_04(); tv05_recordSaved(); tv06_recordsReopen(); tv07(); tv08_09(); tv10_11();
        tv12(); tv13(); tv14(); tv15(); tv16(); tv17();
        System.out.println("TOTAL: " + (pass + fail) + " tests, " + pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
