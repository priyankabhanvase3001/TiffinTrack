package ui;

import db.DBConnection;
import java.awt.*;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class PaymentScreen extends JFrame {

    private static final int VENDOR_ID = 1;   // single-vendor demo

    // Small helper so the combo box can hold an id and show a label
    private static class SubItem {
        final int id;
        final String label;

        SubItem(int id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private boolean loading = false;   // stops events firing while the combo is being filled

    private final JComboBox<SubItem> cmbSub = new JComboBox<>();
    private final JLabel lblDue = new JLabel("-");
    private final JLabel lblPaid = new JLabel("-");
    private final JLabel lblBalance = new JLabel("-");
    private final JTextField txtAmount = new JTextField();
    private final JTextField txtDate = new JTextField(LocalDate.now().toString());
    private final JComboBox<String> cmbMode = new JComboBox<>(new String[]{"Cash", "UPI", "Card"});

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Payment ID", "Date", "Amount (Rs.)", "Mode"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    private final JTable table = new JTable(model);

    public PaymentScreen() {
        setTitle("TiffinTrack - Record Payment");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(820, 600);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // ----- form -----
        Font bold = lblDue.getFont().deriveFont(Font.BOLD);
        lblDue.setFont(bold);
        lblPaid.setFont(bold);
        lblBalance.setFont(bold);

        JPanel form = new JPanel(new GridLayout(7, 2, 8, 8));
        form.setBorder(BorderFactory.createTitledBorder("Payment Details"));
        form.add(new JLabel("Subscription:"));
        form.add(cmbSub);
        form.add(new JLabel("Total due:"));
        form.add(lblDue);
        form.add(new JLabel("Total paid:"));
        form.add(lblPaid);
        form.add(new JLabel("Balance:"));
        form.add(lblBalance);
        form.add(new JLabel("Amount (Rs.):"));
        form.add(txtAmount);
        form.add(new JLabel("Payment date (yyyy-MM-dd):"));
        form.add(txtDate);
        form.add(new JLabel("Mode:"));
        form.add(cmbMode);

        // ----- buttons -----
        JButton btnPay = new JButton("Record Payment");
        JButton btnRefresh = new JButton("Refresh");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        buttons.add(btnPay);
        buttons.add(btnRefresh);

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        top.add(form, BorderLayout.CENTER);
        top.add(buttons, BorderLayout.SOUTH);

        JScrollPane historyPane = new JScrollPane(table);
        historyPane.setBorder(BorderFactory.createTitledBorder("Payment history of selected subscription"));

        add(top, BorderLayout.NORTH);
        add(historyPane, BorderLayout.CENTER);

        // ----- events -----
        cmbSub.addActionListener(e -> showSubscriptionDetails());
        btnPay.addActionListener(e -> recordPayment());
        btnRefresh.addActionListener(e -> {
            SubItem current = (SubItem) cmbSub.getSelectedItem();
            loadSubscriptions(current == null ? null : current.id);
        });

        loadSubscriptions(null);
    }

    // ================= DATABASE METHODS =================

    private void loadSubscriptions(Integer keepId) {
        loading = true;
        cmbSub.removeAllItems();
        String sql = "SELECT s.sub_id, c.name, p.plan_type, s.status, s.total_due, s.total_paid "
                   + "FROM Subscription s "
                   + "JOIN Customer c ON s.customer_id = c.customer_id "
                   + "JOIN Plan p ON s.plan_id = p.plan_id "
                   + "WHERE c.vendor_id = ? ORDER BY s.sub_id DESC";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, VENDOR_ID);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal balance = rs.getBigDecimal("total_due").subtract(rs.getBigDecimal("total_paid"));
                    String label = rs.getInt("sub_id") + " - " + rs.getString("name")
                            + " (" + rs.getString("plan_type") + ", " + rs.getString("status")
                            + ")  Balance: Rs." + balance;
                    cmbSub.addItem(new SubItem(rs.getInt("sub_id"), label));
                }
            }
        } catch (SQLException ex) {
            showError("Could not load subscriptions: " + ex.getMessage());
        }

        if (keepId != null) {
            for (int i = 0; i < cmbSub.getItemCount(); i++) {
                if (cmbSub.getItemAt(i).id == keepId) {
                    cmbSub.setSelectedIndex(i);
                    break;
                }
            }
        }
        loading = false;
        showSubscriptionDetails();
    }

    private void showSubscriptionDetails() {
        if (loading) {
            return;
        }
        model.setRowCount(0);
        SubItem sub = (SubItem) cmbSub.getSelectedItem();
        if (sub == null) {
            lblDue.setText("-");
            lblPaid.setText("-");
            lblBalance.setText("-");
            return;
        }

        String totalsSql = "SELECT total_due, total_paid FROM Subscription WHERE sub_id = ?";
        String historySql = "SELECT payment_id, payment_date, amount_paid, mode FROM Payment "
                          + "WHERE sub_id = ? ORDER BY payment_date DESC, payment_id DESC";
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement(totalsSql)) {
                ps.setInt(1, sub.id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        BigDecimal due = rs.getBigDecimal("total_due");
                        BigDecimal paid = rs.getBigDecimal("total_paid");
                        BigDecimal balance = due.subtract(paid);
                        lblDue.setText("Rs." + due);
                        lblPaid.setText("Rs." + paid);
                        lblBalance.setText("Rs." + balance);
                        lblBalance.setForeground(balance.signum() > 0
                                ? new Color(180, 0, 0) : new Color(0, 128, 0));
                    }
                }
            }
            try (PreparedStatement ps = con.prepareStatement(historySql)) {
                ps.setInt(1, sub.id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        model.addRow(new Object[]{
                            rs.getInt("payment_id"),
                            rs.getDate("payment_date"),
                            rs.getBigDecimal("amount_paid"),
                            rs.getString("mode")
                        });
                    }
                }
            }
        } catch (SQLException ex) {
            showError("Could not load subscription details: " + ex.getMessage());
        }
    }

    private void recordPayment() {
        SubItem sub = (SubItem) cmbSub.getSelectedItem();
        if (sub == null) {
            showError("Select a subscription first.");
            return;
        }

        // ----- validate amount -----
        BigDecimal amount;
        try {
            amount = new BigDecimal(txtAmount.getText().trim());
        } catch (NumberFormatException ex) {
            showError("Enter a valid amount, e.g. 500 or 250.50.");
            return;
        }
        if (amount.signum() <= 0) {
            showError("Amount must be greater than 0.");
            return;
        }
        if (amount.scale() > 2) {
            showError("Amount can have at most 2 decimal places.");
            return;
        }
        if (amount.compareTo(new BigDecimal("999999.99")) > 0) {
            showError("Amount is too large.");
            return;
        }

        // ----- validate date -----
        LocalDate date;
        try {
            date = LocalDate.parse(txtDate.getText().trim());
        } catch (DateTimeParseException ex) {
            showError("Date must be in yyyy-MM-dd format, e.g. 2026-10-12.");
            return;
        }
        if (date.isAfter(LocalDate.now())) {
            showError("Payment date cannot be in the future.");
            return;
        }

        String mode = (String) cmbMode.getSelectedItem();

        try (Connection con = DBConnection.getConnection()) {

            // Current balance, read fresh from the database
            BigDecimal balance = BigDecimal.ZERO;
            String balanceSql = "SELECT total_due - total_paid FROM Subscription WHERE sub_id = ?";
            try (PreparedStatement ps = con.prepareStatement(balanceSql)) {
                ps.setInt(1, sub.id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        balance = rs.getBigDecimal(1);
                    }
                }
            }

            // Paying more than is owed is allowed (advance payment), but ask first
            if (amount.compareTo(balance) > 0) {
                int choice = JOptionPane.showConfirmDialog(this,
                        "The amount (Rs." + amount + ") is more than the balance (Rs." + balance + ").\n"
                        + "The extra will count as an advance payment. Continue?",
                        "Confirm payment", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (choice != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            String insertSql = "INSERT INTO Payment (sub_id, amount_paid, payment_date, mode) VALUES (?, ?, ?, ?)";
            try (PreparedStatement ps = con.prepareStatement(insertSql)) {
                ps.setInt(1, sub.id);
                ps.setBigDecimal(2, amount);
                ps.setDate(3, java.sql.Date.valueOf(date));
                ps.setString(4, mode);
                ps.executeUpdate();   // the trigger updates total_paid here
            }

            JOptionPane.showMessageDialog(this, "Payment recorded.");
            txtAmount.setText("");
            loadSubscriptions(sub.id);

        } catch (SQLException ex) {
            showError("Could not record payment: " + ex.getMessage());
        }
    }

    // ================= HELPERS =================

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // Lets you run this screen on its own for testing
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new PaymentScreen().setVisible(true));
    }
}