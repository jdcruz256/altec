import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

public class altec extends JFrame {

    private final ArrayList<Appliance> appliances = new ArrayList<>();
    private final Map<String, Appliance> applianceMap = new HashMap<>();
    private final ArrayList<MonthlyRecord> records = new ArrayList<>();

    private int nextApplianceNumber = 1;

    private final String folder =
            System.getProperty("user.home") + File.separator + "ALTEC";

    private final Path appliancesFile =
            Paths.get(folder, "altec_appliances.csv");
    private final Path recordsFile =
            Paths.get(folder, "altec_records.csv");
    private final Path settingsFile =
            Paths.get(folder, "altec_settings.txt");

    private double rate = 12.0;
    private double budget = 2000.0;
    private LocalDate monitoringStart = LocalDate.now();
    private boolean monitoring = false;

    private JLabel dashboardUsage;
    private JLabel dashboardCost;
    private JLabel dashboardBudget;
    private JLabel monitoringStatus;

    private JTable applianceTable;
    private DefaultTableModel applianceModel;

    private JTable recordsTable;
    private DefaultTableModel recordsModel;

    private JTable budgetTable;
    private DefaultTableModel budgetModel;

    public altec() {
        setTitle("ALTEC - Appliance-Level Tracking and Electricity Consumption Monitoring");
        setSize(1100, 680);
        setMinimumSize(new Dimension(900, 570));
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setLocationRelativeTo(null);

        new File(folder).mkdirs();

        loadSettings();
        loadRecords();
        loadAppliances();

        buildInterface();
        updateAll();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                saveAppliances();
                saveRecords();
                saveSettings();
                dispose();
            }
        });

        new javax.swing.Timer(1000, e -> checkMonitoringPeriod())
                .start();
    }

    private void buildInterface() {
        JTabbedPane tabs = new JTabbedPane();

        tabs.addTab("Dashboard", createDashboardPanel());
        tabs.addTab("Appliances", createAppliancesPanel());
        tabs.addTab("Records", createRecordsPanel());
        tabs.addTab("Budget", createBudgetPanel());

        add(tabs);
    }

    private JPanel createDashboardPanel() {
        JPanel panel = new JPanel(new GridLayout(5, 1, 10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(25, 30, 25, 30));

        dashboardUsage = new JLabel();
        dashboardCost = new JLabel();
        dashboardBudget = new JLabel();
        monitoringStatus = new JLabel();

        dashboardUsage.setFont(new Font("Arial", Font.BOLD, 20));
        dashboardCost.setFont(new Font("Arial", Font.BOLD, 20));
        dashboardBudget.setFont(new Font("Arial", Font.PLAIN, 16));
        monitoringStatus.setFont(new Font("Arial", Font.PLAIN, 16));

        JLabel usageFormula = new JLabel(
                "Wattage to kWh: Wattage x operating time x quantity ÷ 1000");
        JLabel costFormula = new JLabel(
                "Estimated cost: kWh x electricity rate");

        usageFormula.setFont(new Font("Arial", Font.BOLD, 15));
        costFormula.setFont(new Font("Arial", Font.BOLD, 15));

        JPanel usagePanel = new JPanel();
        usagePanel.setLayout(new BoxLayout(usagePanel, BoxLayout.Y_AXIS));
        usagePanel.add(Box.createVerticalGlue());
        usagePanel.add(dashboardUsage);
        usagePanel.add(usageFormula);
        usagePanel.add(Box.createVerticalGlue());

        JPanel costPanel = new JPanel();
        costPanel.setLayout(new BoxLayout(costPanel, BoxLayout.Y_AXIS));
        costPanel.add(Box.createVerticalGlue());
        costPanel.add(dashboardCost);
        costPanel.add(costFormula);
        costPanel.add(Box.createVerticalGlue());

        JButton startButton = new JButton("Start 30-Day Monitoring");
        JButton stopButton = new JButton("Finish & Save Period");

        startButton.setPreferredSize(new Dimension(230, 45));
        stopButton.setPreferredSize(new Dimension(230, 45));

        startButton.addActionListener(e -> startMonitoring());
        stopButton.addActionListener(e -> stopMonitoring());

        panel.add(usagePanel);      // CHANGED: was panel.add(dashboardUsage);
        panel.add(costPanel);       // CHANGED: was panel.add(dashboardCost);
        panel.add(dashboardBudget);
        panel.add(monitoringStatus);

        JPanel buttons = new JPanel();
        buttons.add(startButton);
        buttons.add(stopButton);

        panel.add(buttons);

        return panel;
    }

    private JPanel createAppliancesPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        applianceModel = new DefaultTableModel(
                new String[]{
                        "ID", "Name", "Watts", "Quantity", "Status",
                        "Hours Used", "Estimated kWh", "Estimated Cost"
                }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        applianceTable = new JTable(applianceModel);
        applianceTable.setRowHeight(35);
        applianceTable.setFont(new Font("Arial", Font.PLAIN, 14));
        applianceTable.getTableHeader().setFont(
                new Font("Arial", Font.BOLD, 13));
        applianceTable.setSelectionMode(
                ListSelectionModel.SINGLE_SELECTION);

        panel.add(new JScrollPane(applianceTable), BorderLayout.CENTER);

        JButton addButton = new JButton("Add Appliance");
        JButton toggleButton = new JButton("Turn ON / OFF");
        JButton deleteButton = new JButton("Delete Appliance");
        JButton sortButton = new JButton("Sort by Consumption");
        JButton searchButton = new JButton("Search by ID");

        Dimension buttonSize = new Dimension(200, 45);

        addButton.setPreferredSize(buttonSize);
        toggleButton.setPreferredSize(buttonSize);
        deleteButton.setPreferredSize(buttonSize);
        sortButton.setPreferredSize(buttonSize);
        searchButton.setPreferredSize(buttonSize);

        addButton.addActionListener(e -> addAppliance());
        toggleButton.addActionListener(e -> toggleAppliance());
        deleteButton.addActionListener(e -> deleteAppliance());
        searchButton.addActionListener(e -> searchAppliance());

        sortButton.addActionListener(e -> {
            appliances.sort((a, b) ->
                    Double.compare(
                            b.getKWh(monitoring),
                            a.getKWh(monitoring)));

            updateAppliances();
            saveAppliances();
        });

        JPanel buttons = new JPanel(
                new FlowLayout(FlowLayout.CENTER, 6, 8));

        buttons.add(addButton);
        buttons.add(toggleButton);
        buttons.add(deleteButton);
        buttons.add(sortButton);
        buttons.add(searchButton);

        panel.add(buttons, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel createRecordsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        recordsModel = new DefaultTableModel(
                new String[]{
                        "Label", "Start Date", "End Date",
                        "Total kWh", "Estimated Cost"
                }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        recordsTable = new JTable(recordsModel);
        recordsTable.setRowHeight(35);

        panel.add(new JScrollPane(recordsTable), BorderLayout.CENTER);

        JButton refreshButton = new JButton("Refresh Records");
        refreshButton.setPreferredSize(new Dimension(200, 45));
        refreshButton.addActionListener(e -> updateRecords());

        JPanel buttons = new JPanel();
        buttons.add(refreshButton);

        panel.add(buttons, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel createBudgetPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        budgetModel = new DefaultTableModel(
                new String[]{"Setting", "Value"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        budgetTable = new JTable(budgetModel);
        budgetTable.setRowHeight(35);

        panel.add(new JScrollPane(budgetTable), BorderLayout.CENTER);

        JButton rateButton = new JButton("Set Electricity Rate");
        JButton budgetButton = new JButton("Set Monthly Budget");

        rateButton.setPreferredSize(new Dimension(210, 45));
        budgetButton.setPreferredSize(new Dimension(210, 45));

        rateButton.addActionListener(e -> setRate());
        budgetButton.addActionListener(e -> setBudget());

        JPanel buttons = new JPanel();
        buttons.add(rateButton);
        buttons.add(budgetButton);

        panel.add(buttons, BorderLayout.SOUTH);

        return panel;
    }

    private void addAppliance() {
        JTextField nameField = new JTextField(15);
        JTextField wattsField = new JTextField(15);
        JTextField quantityField = new JTextField("1", 15);

        JPanel input = new JPanel(new GridLayout(3, 2, 8, 8));
        input.add(new JLabel("Appliance Name:"));
        input.add(nameField);
        input.add(new JLabel("Wattage (W):"));
        input.add(wattsField);
        input.add(new JLabel("Quantity:"));
        input.add(quantityField);

        int result = JOptionPane.showConfirmDialog(
                this, input, "Add Appliance",
                JOptionPane.OK_CANCEL_OPTION);

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            String name = nameField.getText().trim();
            double watts = Double.parseDouble(wattsField.getText().trim());
            int quantity = Integer.parseInt(quantityField.getText().trim());

            if (name.isEmpty() ||
                    !Double.isFinite(watts) ||
                    watts <= 0 || quantity <= 0) {
                throw new IllegalArgumentException();
            }

            Appliance newAppliance = new Appliance(
                    generateApplianceId(), name, watts, quantity);

            appliances.add(newAppliance);
            applianceMap.put(normalizeApplianceId(newAppliance.id), newAppliance);

            updateAll();
            saveAppliances();

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    this,
                    "Enter a valid name, positive wattage, and positive quantity.",
                    "Invalid Input",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    // Search appliance by unique ID.
    private void searchAppliance() {
        if (appliances.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this, "No appliances are available to search.");
            return;
        }

        String id = JOptionPane.showInputDialog(
                this,
                "Enter the appliance ID to search (e.g., A001):",
                "Search Appliance by ID",
                JOptionPane.QUESTION_MESSAGE);

        if (id == null) {
            return;
        }

        id = id.trim();

        if (id.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this, "Please enter an appliance ID.");
            return;
        }

        Appliance found = applianceMap.get(normalizeApplianceId(id));

        if (found == null) {
            JOptionPane.showMessageDialog(
                    this,
                    "No appliance was found with ID: " + id,
                    "Search Result",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String message =
                "Appliance Found!\n\n" +
                        "ID: " + found.id + "\n" +
                        "Name: " + found.name + "\n" +
                        "Wattage: " + found.watts + " W\n" +
                        "Quantity: " + found.quantity + "\n" +
                        "Status: " + (found.on ? "ON" : "OFF") + "\n" +
                        "Hours Used: " +
                        String.format("%.2f", found.getHours(monitoring)) + "\n" +
                        "Estimated Consumption: " +
                        String.format("%.4f", found.getKWh(monitoring)) + " kWh\n" +
                        "Estimated Cost: " +
                        String.format("₱%.2f",
                                found.getKWh(monitoring) * rate);

        int index = appliances.indexOf(found);

        if (index >= 0) {
            int viewRow = applianceTable.convertRowIndexToView(index);

            if (viewRow >= 0) {
                applianceTable.setRowSelectionInterval(viewRow, viewRow);
                applianceTable.scrollRectToVisible(
                        applianceTable.getCellRect(viewRow, 0, true));
            }
        }

        JOptionPane.showMessageDialog(
                this,
                message,
                "Search Result",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private String generateApplianceId() {
        return String.format("A%03d", nextApplianceNumber++);
    }

    // Normalize IDs so searches are case-insensitive.
    private String normalizeApplianceId(String id) {
        return id.trim().toUpperCase(Locale.ROOT);
    }

    private void toggleAppliance() {
        int row = applianceTable.getSelectedRow();

        if (row < 0) {
            JOptionPane.showMessageDialog(
                    this, "Please select an appliance.");
            return;
        }

        int modelRow = applianceTable.convertRowIndexToModel(row);
        Appliance appliance = appliances.get(modelRow);

        if (appliance.on) {
            appliance.turnOff(monitoring);
        } else {
            appliance.turnOn(monitoring);
        }

        updateAll();
        saveAppliances();
    }

    private void deleteAppliance() {
        int row = applianceTable.getSelectedRow();

        if (row < 0) {
            JOptionPane.showMessageDialog(
                    this, "Please select an appliance.");
            return;
        }

        int modelRow = applianceTable.convertRowIndexToModel(row);

        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete this appliance?",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION);

        if (confirm == JOptionPane.YES_OPTION) {
            Appliance removed = appliances.remove(modelRow);
            if (removed != null) {
                applianceMap.remove(normalizeApplianceId(removed.id));
            }
            updateAll();
            saveAppliances();
        }
    }

    private void startMonitoring() {
        if (monitoring) {
            JOptionPane.showMessageDialog(
                    this, "Monitoring is already active.");
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Start a new monitoring period?\n\n" +
                        "Current consumption will be reset to zero.\n" +
                        "Previously saved records will be preserved.",
                "Start New Monitoring Period",
                JOptionPane.YES_NO_OPTION);

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        long now = System.currentTimeMillis();

        for (Appliance appliance : appliances) {
            appliance.totalTime = 0;
            appliance.startTime = appliance.on ? now : 0;
        }

        monitoringStart = LocalDate.now();
        monitoring = true;

        saveSettings();
        saveAppliances();
        updateAll();

        JOptionPane.showMessageDialog(
                this,
                "A new 30-day monitoring period has started.\n" +
                        "Current consumption is now zero.");
    }

    private void stopMonitoring() {
        if (!monitoring) {
            JOptionPane.showMessageDialog(
                    this, "Monitoring is not currently active.");
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Finish this monitoring period and save its consumption?",
                "Finish Monitoring",
                JOptionPane.YES_NO_OPTION);

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        String label = JOptionPane.showInputDialog(
                this,
                "Enter a label for this monitoring record:",
                "Save Monitoring Record",
                JOptionPane.PLAIN_MESSAGE);

        if (label == null) {
            return;
        }

        label = label.trim();

        if (label.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this, "Please enter a label for the record.");
            return;
        }

        double totalKWh = 0;

        for (Appliance appliance : appliances) {
            totalKWh += appliance.getKWh(true);
        }

        LocalDate endDate = LocalDate.now();
        double totalCost = totalKWh * rate;

        MonthlyRecord record = new MonthlyRecord(
                label, monitoringStart, endDate, totalKWh, totalCost);

        records.add(record);

        if (!saveRecords()) {
            records.remove(records.size() - 1);

            JOptionPane.showMessageDialog(
                    this,
                    "The record could not be saved. Consumption has not been reset.",
                    "Save Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        monitoring = false;

        for (Appliance appliance : appliances) {
            appliance.totalTime = 0;
            appliance.startTime = 0;
        }

        saveSettings();
        saveAppliances();
        updateAll();

        JOptionPane.showMessageDialog(
                this,
                "Monitoring period saved successfully!\n\n" +
                        "Record: " + label + "\n" +
                        "Start Date: " + monitoringStart + "\n" +
                        "End Date: " + endDate + "\n" +
                        String.format("Consumption: %.4f kWh\n", totalKWh) +
                        String.format("Estimated Cost: ₱%.2f\n\n", totalCost) +
                        "Current consumption has been reset to zero.\n" +
                        "Your appliances and saved records are preserved.");
    }

    private void checkMonitoringPeriod() {
        updateDashboard();
        updateApplianceValuesWithoutClearingSelection();
    }

    private void updateApplianceValuesWithoutClearingSelection() {
        if (applianceModel == null) {
            return;
        }

        for (int i = 0; i < appliances.size(); i++) {
            Appliance a = appliances.get(i);

            applianceModel.setValueAt(a.id, i, 0);
            applianceModel.setValueAt(a.name, i, 1);
            applianceModel.setValueAt(a.watts, i, 2);
            applianceModel.setValueAt(a.quantity, i, 3);
            applianceModel.setValueAt(a.on ? "ON" : "OFF", i, 4);
            applianceModel.setValueAt(
                    String.format("%.2f", a.getHours(monitoring)), i, 5);
            applianceModel.setValueAt(
                    String.format("%.4f", a.getKWh(monitoring)), i, 6);
            applianceModel.setValueAt(
                    String.format("₱%.2f", a.getKWh(monitoring) * rate), i, 7);
        }
    }

    private void setRate() {
        String value = JOptionPane.showInputDialog(
                this, "Enter electricity rate per kWh (₱):", rate);

        if (value == null) {
            return;
        }

        try {
            double newRate = Double.parseDouble(value.trim());

            if (!Double.isFinite(newRate) || newRate <= 0) {
                throw new NumberFormatException();
            }

            rate = newRate;
            saveSettings();
            updateAll();

        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(
                    this, "Please enter a valid positive rate.");
        }
    }

    private void setBudget() {
        String value = JOptionPane.showInputDialog(
                this, "Enter monthly electricity budget (₱):", budget);

        if (value == null) {
            return;
        }

        try {
            double newBudget = Double.parseDouble(value.trim());

            if (!Double.isFinite(newBudget) || newBudget < 0) {
                throw new NumberFormatException();
            }

            budget = newBudget;
            saveSettings();
            updateAll();

        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(
                    this, "Please enter a valid budget.");
        }
    }

    private void updateAll() {
        updateDashboard();
        updateAppliances();
        updateRecords();
        updateBudget();
    }

    private void updateDashboard() {
        double totalKWh = 0;

        for (Appliance appliance : appliances) {
            totalKWh += appliance.getKWh(monitoring);
        }

        double cost = totalKWh * rate;

        dashboardUsage.setText(
                String.format("Current Period Consumption: %.4f kWh", totalKWh));

        dashboardCost.setText(
                String.format("Current Period Estimated Cost: ₱%.2f", cost));

        dashboardBudget.setText(
                String.format("Monthly Budget: ₱%.2f | Current Estimate: ₱%.2f",
                        budget, cost));

        dashboardBudget.setForeground(
                cost > budget ? Color.RED : new Color(0, 120, 0));

        monitoringStatus.setText(
                monitoring
                        ? "Monitoring: ACTIVE | Started: " + monitoringStart
                        : "Monitoring: INACTIVE");
    }

    private void updateAppliances() {
        int selectedModelRow = -1;

        if (applianceTable != null) {
            int selectedRow = applianceTable.getSelectedRow();

            if (selectedRow >= 0) {
                selectedModelRow =
                        applianceTable.convertRowIndexToModel(selectedRow);
            }
        }

        applianceModel.setRowCount(0);

        for (Appliance a : appliances) {
            applianceModel.addRow(new Object[]{
                    a.id,
                    a.name,
                    a.watts,
                    a.quantity,
                    a.on ? "ON" : "OFF",
                    String.format("%.2f", a.getHours(monitoring)),
                    String.format("%.4f", a.getKWh(monitoring)),
                    String.format("₱%.2f", a.getKWh(monitoring) * rate)
            });
        }

        if (selectedModelRow >= 0 &&
                selectedModelRow < applianceTable.getRowCount()) {
            int viewRow =
                    applianceTable.convertRowIndexToView(selectedModelRow);

            if (viewRow >= 0) {
                applianceTable.setRowSelectionInterval(viewRow, viewRow);
            }
        }
    }

    private void updateRecords() {
        recordsModel.setRowCount(0);

        for (MonthlyRecord r : records) {
            recordsModel.addRow(new Object[]{
                    r.label,
                    r.startDate,
                    r.endDate,
                    String.format("%.4f", r.kWh),
                    String.format("₱%.2f", r.cost)
            });
        }
    }

    private void updateBudget() {
        budgetModel.setRowCount(0);

        budgetModel.addRow(new Object[]{
                "Electricity Rate", String.format("₱%.2f per kWh", rate)});

        budgetModel.addRow(new Object[]{
                "Monthly Budget", String.format("₱%.2f", budget)});
    }

    private void saveAppliances() {
        long now = System.currentTimeMillis();

        try (BufferedWriter writer = Files.newBufferedWriter(
                appliancesFile, StandardCharsets.UTF_8)) {

            for (Appliance a : appliances) {
                long savedTime = a.totalTime;

                if (monitoring && a.on && a.startTime > 0) {
                    savedTime += Math.max(0, now - a.startTime);
                }

                String encodedName = Base64.getEncoder().encodeToString(
                        a.name.getBytes(StandardCharsets.UTF_8));

                writer.write(a.id + "," + encodedName + "," +
                        a.watts + "," +
                        a.quantity + "," +
                        savedTime + "," +
                        a.on + "," +
                        now);

                writer.newLine();
            }

        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this, "Could not save appliance data: " + ex.getMessage());
        }
    }

    private void loadAppliances() {
        if (!Files.exists(appliancesFile)) {
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(
                appliancesFile, StandardCharsets.UTF_8)) {

            String line;
            long now = System.currentTimeMillis();

            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", -1);

                if (parts.length != 6 && parts.length != 7) {
                    continue;
                }

                try {
                    boolean oldFormat = parts.length == 6;
                    String savedId = oldFormat ? "" : parts[0];
                    int offset = oldFormat ? 0 : 1;

                    String name = new String(
                            Base64.getDecoder().decode(parts[offset]),
                            StandardCharsets.UTF_8);

                    double watts = Double.parseDouble(parts[offset + 1]);
                    int quantity = Integer.parseInt(parts[offset + 2]);
                    long savedTime = Long.parseLong(parts[offset + 3]);
                    boolean wasOn = Boolean.parseBoolean(parts[offset + 4]);
                    long savedAt = Long.parseLong(parts[offset + 5]);

                    String id;

                    if (savedId.matches("A\\d{3,}")) {
                        id = savedId;

                        try {
                            nextApplianceNumber = Math.max(
                                    nextApplianceNumber,
                                    Integer.parseInt(savedId.substring(1)) + 1);
                        } catch (NumberFormatException ignored) {
                            // Keep the current next ID.
                        }
                    } else {
                        id = generateApplianceId();
                    }

                    Appliance a = new Appliance(id, name, watts, quantity);
                    a.totalTime = savedTime;
                    a.on = wasOn;

                    if (monitoring && wasOn) {
                        a.totalTime += Math.max(0, now - savedAt);
                        a.startTime = now;
                    } else {
                        a.startTime = 0;
                    }

                    appliances.add(a);
                    applianceMap.put(normalizeApplianceId(a.id), a);

                } catch (Exception ignored) {
                    // Skip invalid appliance entries.
                }
            }

        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this, "Could not load appliance data: " + ex.getMessage());
        }
    }

    private boolean saveRecords() {
        try (BufferedWriter writer = Files.newBufferedWriter(
                recordsFile, StandardCharsets.UTF_8)) {

            for (MonthlyRecord r : records) {
                String encodedLabel = Base64.getEncoder().encodeToString(
                        r.label.getBytes(StandardCharsets.UTF_8));

                writer.write(encodedLabel + "," +
                        r.startDate + "," +
                        r.endDate + "," +
                        r.kWh + "," +
                        r.cost);

                writer.newLine();
            }

            return true;

        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this, "Could not save records: " + ex.getMessage());
            return false;
        }
    }

    private void loadRecords() {
        if (!Files.exists(recordsFile)) {
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(
                recordsFile, StandardCharsets.UTF_8)) {

            String line;

            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", -1);

                if (parts.length != 5) {
                    continue;
                }

                try {
                    String label = new String(
                            Base64.getDecoder().decode(parts[0]),
                            StandardCharsets.UTF_8);

                    records.add(new MonthlyRecord(
                            label,
                            LocalDate.parse(parts[1]),
                            LocalDate.parse(parts[2]),
                            Double.parseDouble(parts[3]),
                            Double.parseDouble(parts[4])));

                } catch (Exception ignored) {
                    // Skip invalid record entries.
                }
            }

        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this, "Could not load records: " + ex.getMessage());
        }
    }

    private void saveSettings() {
        try (BufferedWriter writer = Files.newBufferedWriter(
                settingsFile, StandardCharsets.UTF_8)) {

            writer.write(monitoringStart.toString());
            writer.newLine();
            writer.write(Boolean.toString(monitoring));
            writer.newLine();
            writer.write(Double.toString(rate));
            writer.newLine();
            writer.write(Double.toString(budget));
            writer.newLine();

        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this, "Could not save settings: " + ex.getMessage());
        }
    }

    private void loadSettings() {
        if (!Files.exists(settingsFile)) {
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(
                settingsFile, StandardCharsets.UTF_8)) {

            String date = reader.readLine();
            String active = reader.readLine();
            String savedRate = reader.readLine();
            String savedBudget = reader.readLine();

            if (date != null) {
                monitoringStart = LocalDate.parse(date);
            }

            if (active != null) {
                monitoring = Boolean.parseBoolean(active);
            }

            if (savedRate != null) {
                rate = Double.parseDouble(savedRate);
            }

            if (savedBudget != null) {
                budget = Double.parseDouble(savedBudget);
            }

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    this, "Some settings could not be loaded.");
        }
    }

    static class Appliance {
        String id;
        String name;
        double watts;
        int quantity;

        boolean on = false;
        long startTime = 0;
        long totalTime = 0;

        Appliance(String id, String name, double watts, int quantity) {
            this.id = id;
            this.name = name;
            this.watts = watts;
            this.quantity = quantity;
        }

        void turnOn(boolean monitoring) {
            if (!on) {
                on = true;
                startTime = monitoring
                        ? System.currentTimeMillis() : 0;
            }
        }

        void turnOff(boolean monitoring) {
            if (on) {
                if (monitoring && startTime > 0) {
                    totalTime += Math.max(
                            0, System.currentTimeMillis() - startTime);
                }

                on = false;
                startTime = 0;
            }
        }

        long getElapsedMillis(boolean monitoring) {
            if (monitoring && on && startTime > 0) {
                return totalTime + Math.max(
                        0, System.currentTimeMillis() - startTime);
            }

            return totalTime;
        }

        double getHours(boolean monitoring) {
            return getElapsedMillis(monitoring) / 3600000.0;
        }

        double getKWh(boolean monitoring) {
            return watts * quantity * getHours(monitoring) / 1000.0;
        }
    }

    static class MonthlyRecord {
        String label;
        LocalDate startDate;
        LocalDate endDate;
        double kWh;
        double cost;

        MonthlyRecord(String label, LocalDate startDate,
                      LocalDate endDate, double kWh, double cost) {
            this.label = label;
            this.startDate = startDate;
            this.endDate = endDate;
            this.kWh = kWh;
            this.cost = cost;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new altec().setVisible(true));
    }
}
