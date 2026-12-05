package ui;

import db.DBConnection;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class SubscriptionScreen extends JFrame {

    private static final int VENDOR_ID = 1;   // single-vendor demo

    // Small helper so a combo box can hold an id and show a label
    private static class Item {
        final int id;
        final String label;
        final int meals;

        Item(int id, String label, int meals) {
            this.id = id;
            this.label = label;
            this.meals = meals;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final JComboBox<Item> cmbCustomer = new JComboBox<>();
    private final JComboBox<Item> cmbPlan = new JComboBox<>();
    private final JTextField txtStart = new JTextField(LocalDate.now().toString());
    private final JTextField txtEnd = new JTextField();

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Sub ID", "Customer", "Plan", "Start", "End", "Status", "Total Due", "Total Paid"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    private final JTable table = new JTable(model);

    public SubscriptionScreen() {
        setTitle("TiffinTrack - Subscription Management");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(900, 540);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // ----- form -----
        txtEnd.setEditable(false);
        JPanel form = new JPanel(new GridLayout(4, 2, 8, 8));
        form.setBorder(BorderFactory.createTitledBorder("New Subscription"));
        form.add(new JLabel("Customer:"));
        form.add(cmbCustomer);
        form.add(new JLabel("Plan:"));
        form.add(cmbPlan);
        form.add(new JLabel("Start date (yyyy-MM-dd):"));
        form.add(txtStart);
        form.add(new JLabel("End date (auto):"));
        form.add(txtEnd);

        // ----- buttons -----
        JButton btnCreate = new JButton("Create Subscription");
        JButton btnCancel = new JButton("Cancel Selected");
        JButton btnRefresh = new JButton("Refresh");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        buttons.add(btnCreate);
        buttons.add(btnCancel);
        buttons.add(btnRefresh);

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        top.add(form, BorderLayout.CENTER);
        top.add(buttons, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        // ----- events -----
        btnCreate.addActionListener(e -> createSubscription());
        btnCancel.addActionListener(e -> cancelSubscription());
        btnRefresh.addActionListener(e -> {
            loadCombos();
            loadSubscriptions();
        });
        cmbPlan.addActionListener(e -> updateEndDate());
        txtStart.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                updateEndDate();
            }
        });

        loadCombos();
        loadSubscriptions();
    }

    // ================= DATABASE METHODS =================

    private void loadCombos() {
        cmbCustomer.removeAllItems();
        cmbPlan.removeAllItems();
        try (Connection con = DBConnection.getConnection()) {

            String custSql = "SELECT customer_id, name FROM Customer WHERE vendor_id = ? ORDER BY name";
            try (PreparedStatement ps = con.prepareStatement(custSql)) {
                ps.setInt(1, VENDOR_ID);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int id = rs.getInt("customer_id");
                        cmbCustomer.addItem(new Item(id, id + " - " + rs.getString("name"), 0));
                    }
                }
            }

            String planSql = "SELECT plan_id, plan_type, price_per_meal, meals_included FROM Plan ORDER BY plan_id";
            try (PreparedStatement ps = con.prepareStatement(planSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String label = rs.getString("plan_type") + " (Rs." + rs.getBigDecimal("price_per_meal")
                            + "/meal, " + rs.getInt("meals_included") + " meals)";
                    cmbPlan.addItem(new Item(rs.getInt("plan_id"), label, rs.getInt("meals_included")));
                }
            }
        } catch (SQLException ex) {
            showError("Could not load customers/plans: " + ex.getMessage());
        }
        updateEndDate();
    }

    private void loadSubscriptions() {
        model.setRowCount(0);
        String expireSql = "UPDATE Subscription SET status = 'Expired' "
                         + "WHERE status = 'Active' AND end_date < CURDATE()";
        String listSql = "SELECT s.sub_id, c.name, p.plan_type, s.start_date, s.end_date, "
                       + "s.status, s.total_due, s.total_paid "
                       + "FROM Subscription s "
                       + "JOIN Customer c ON s.customer_id = c.customer_id "
                       + "JOIN Plan p ON s.plan_id = p.plan_id "
                       + "WHERE c.vendor_id = ? ORDER BY s.sub_id DESC";
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement(expireSql)) {
                ps.executeUpdate();   // automatically marks finished subscriptions as Expired
            }
            try (PreparedStatement ps = con.prepareStatement(listSql)) {
                ps.setInt(1, VENDOR_ID);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        model.addRow(new Object[]{
                            rs.getInt("sub_id"),
                            rs.getString("name"),
                            rs.getString("plan_type"),
                            rs.getDate("start_date"),
                            rs.getDate("end_date"),
                            rs.getString("status"),
                            rs.getBigDecimal("total_due"),
                            rs.getBigDecimal("total_paid")
                        });
                    }
                }
            }
        } catch (SQLException ex) {
            showError("Could not load subscriptions: " + ex.getMessage());
        }
    }

    private void createSubscription() {
        Item customer = (Item) cmbCustomer.getSelectedItem();
        Item plan = (Item) cmbPlan.getSelectedItem();
        if (customer == null || plan == null) {
            showError("Please select a customer and a plan.");
            return;
        }

        LocalDate start;
        try {
            start = LocalDate.parse(txtStart.getText().trim());
        } catch (DateTimeParseException ex) {
            showError("Start date must be in yyyy-MM-dd format, e.g. 2026-10-12.");
            return;
        }
        LocalDate end = start.plusDays(plan.meals - 1);

        try (Connection con = DBConnection.getConnection()) {

            // Rule: a customer can have only one Active subscription at a time
            String checkSql = "SELECT COUNT(*) FROM Subscription WHERE customer_id = ? AND status = 'Active'";
            try (PreparedStatement ps = con.prepareStatement(checkSql)) {
                ps.setInt(1, customer.id);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) > 0) {
                        showError("This customer already has an Active subscription.\n"
                                + "Cancel it first or choose another customer.");
                        return;
                    }
                }
            }

            String insertSql = "INSERT INTO Subscription (customer_id, plan_id, start_date, end_date, status) "
                             + "VALUES (?, ?, ?, ?, 'Active')";
            try (PreparedStatement ps = con.prepareStatement(insertSql)) {
                ps.setInt(1, customer.id);
                ps.setInt(2, plan.id);
                ps.setDate(3, java.sql.Date.valueOf(start));
                ps.setDate(4, java.sql.Date.valueOf(end));
                ps.executeUpdate();
            }
            JOptionPane.showMessageDialog(this, "Subscription created.");
            loadSubscriptions();

        } catch (SQLException ex) {
            showError("Could not create subscription: " + ex.getMessage());
        }
    }

    private void cancelSubscription() {
        int row = table.getSelectedRow();
        if (row < 0) {
            showError("Select a subscription from the table first.");
            return;
        }
        int subId = (Integer) model.getValueAt(row, 0);
        String status = String.valueOf(model.getValueAt(row, 5));
        if (!status.equals("Active")) {
            showError("Only Active subscriptions can be cancelled.");
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Cancel subscription " + subId + "?\nDelivery and payment history will be kept.",
                "Confirm cancel", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        String sql = "UPDATE Subscription SET status = 'Cancelled' WHERE sub_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, subId);
            ps.executeUpdate();
            loadSubscriptions();
        } catch (SQLException ex) {
            showError("Could not cancel subscription: " + ex.getMessage());
        }
    }

    // ================= HELPERS =================

    private void updateEndDate() {
        Item plan = (Item) cmbPlan.getSelectedItem();
        if (plan == null) {
            txtEnd.setText("");
            return;
        }
        try {
            LocalDate start = LocalDate.parse(txtStart.getText().trim());
            txtEnd.setText(start.plusDays(plan.meals - 1).toString());
        } catch (DateTimeParseException ex) {
            txtEnd.setText("");
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // Lets you run this screen on its own for testing
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new SubscriptionScreen().setVisible(true));
    }
}