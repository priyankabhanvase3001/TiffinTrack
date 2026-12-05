package ui;

import db.DBConnection;
import java.awt.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public class DeliveryScreen extends JFrame {

    private static final int VENDOR_ID = 1;   // single-vendor demo
    private static final int COL_STATUS = 4;

    private final JTextField txtDate = new JTextField(LocalDate.now().toString(), 10);
    private final JLabel lblSummary = new JLabel(" ");

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Sub ID", "Customer", "Address", "Plan", "Status", "Total Due", "Total Paid"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    private final JTable table = new JTable(model);

    public DeliveryScreen() {
        setTitle("TiffinTrack - Daily Delivery Marking");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(920, 540);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // ----- top: date selection + summary -----
        JButton btnLoad = new JButton("Load");
        JButton btnToday = new JButton("Today");
        JPanel datePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 5));
        datePanel.add(new JLabel("Delivery date (yyyy-MM-dd):"));
        datePanel.add(txtDate);
        datePanel.add(btnLoad);
        datePanel.add(btnToday);

        lblSummary.setBorder(BorderFactory.createEmptyBorder(0, 12, 5, 0));
        lblSummary.setFont(lblSummary.getFont().deriveFont(Font.BOLD));

        JPanel top = new JPanel(new BorderLayout());
        top.add(datePanel, BorderLayout.NORTH);
        top.add(lblSummary, BorderLayout.SOUTH);

        // ----- bottom: buttons -----
        JButton btnDelivered = new JButton("Mark Delivered");
        JButton btnSkipped = new JButton("Mark Skipped");
        JButton btnHoliday = new JButton("Mark Holiday");
        JButton btnAll = new JButton("Mark All Pending as Delivered");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
        buttons.add(btnDelivered);
        buttons.add(btnSkipped);
        buttons.add(btnHoliday);
        buttons.add(btnAll);

        // ----- table look -----
        table.setRowHeight(26);
        table.getColumnModel().getColumn(COL_STATUS).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean selected, boolean focus, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                if (!selected) {
                    switch (String.valueOf(value)) {
                        case "Delivered": c.setForeground(new Color(0, 128, 0)); break;
                        case "Skipped":   c.setForeground(new Color(200, 100, 0)); break;
                        case "Holiday":   c.setForeground(new Color(90, 90, 160)); break;
                        default:          c.setForeground(Color.GRAY);
                    }
                }
                return c;
            }
        });

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);

        // ----- events -----
        btnLoad.addActionListener(e -> loadDeliveries());
        txtDate.addActionListener(e -> loadDeliveries());
        btnToday.addActionListener(e -> {
            txtDate.setText(LocalDate.now().toString());
            loadDeliveries();
        });
        btnDelivered.addActionListener(e -> markSelected("Delivered"));
        btnSkipped.addActionListener(e -> markSelected("Skipped"));
        btnHoliday.addActionListener(e -> markSelected("Holiday"));
        btnAll.addActionListener(e -> markAllPendingDelivered());

        loadDeliveries();
    }

    // ================= DATABASE METHODS =================

    private void loadDeliveries() {
        LocalDate date = readDate();
        if (date == null) {
            return;
        }
        model.setRowCount(0);
        String sql = "SELECT s.sub_id, c.name, c.address, p.plan_type, "
                   + "COALESCE(d.status, 'Pending') AS today_status, s.total_due, s.total_paid "
                   + "FROM Subscription s "
                   + "JOIN Customer c ON s.customer_id = c.customer_id "
                   + "JOIN Plan p ON s.plan_id = p.plan_id "
                   + "LEFT JOIN DeliveryLog d ON d.sub_id = s.sub_id AND d.delivery_date = ? "
                   + "WHERE c.vendor_id = ? AND s.status = 'Active' "
                   + "AND ? BETWEEN s.start_date AND s.end_date "
                   + "ORDER BY c.name";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDate(1, java.sql.Date.valueOf(date));
            ps.setInt(2, VENDOR_ID);
            ps.setDate(3, java.sql.Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    model.addRow(new Object[]{
                        rs.getInt("sub_id"),
                        rs.getString("name"),
                        rs.getString("address"),
                        rs.getString("plan_type"),
                        rs.getString("today_status"),
                        rs.getBigDecimal("total_due"),
                        rs.getBigDecimal("total_paid")
                    });
                }
            }
        } catch (SQLException ex) {
            showError("Could not load deliveries: " + ex.getMessage());
        }
        updateSummary();
    }

    private void markSelected(String status) {
        int row = table.getSelectedRow();
        if (row < 0) {
            showError("Select a customer from the table first.");
            return;
        }
        String current = String.valueOf(model.getValueAt(row, COL_STATUS));
        if (!current.equals("Pending")) {
            showError("Already marked as " + current + " for this date.\n"
                    + "A recorded delivery cannot be changed.");
            return;
        }
        LocalDate date = readDate();
        if (date == null) {
            return;
        }
        int subId = (Integer) model.getValueAt(row, 0);

        try (Connection con = DBConnection.getConnection()) {
            insertLog(con, subId, date, status);   // the trigger updates total_due here
        } catch (SQLIntegrityConstraintViolationException ex) {
            showError("This delivery is already recorded for that date.");
        } catch (SQLException ex) {
            showError("Could not save delivery: " + ex.getMessage());
        }

        loadDeliveries();
        if (row < model.getRowCount()) {
            table.setRowSelectionInterval(row, row);
        }
    }

    private void markAllPendingDelivered() {
        LocalDate date = readDate();
        if (date == null) {
            return;
        }
        int pending = 0;
        for (int i = 0; i < model.getRowCount(); i++) {
            if ("Pending".equals(model.getValueAt(i, COL_STATUS))) {
                pending++;
            }
        }
        if (pending == 0) {
            showError("Nothing is pending for this date.");
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Mark " + pending + " pending customer(s) as Delivered for " + date + "?",
                "Confirm", JOptionPane.YES_NO_OPTION);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            for (int i = 0; i < model.getRowCount(); i++) {
                if ("Pending".equals(model.getValueAt(i, COL_STATUS))) {
                    insertLog(con, (Integer) model.getValueAt(i, 0), date, "Delivered");
                }
            }
        } catch (SQLException ex) {
            showError("Could not save deliveries: " + ex.getMessage());
        }
        loadDeliveries();
    }

    private void insertLog(Connection con, int subId, LocalDate date, String status) throws SQLException {
        String sql = "INSERT INTO DeliveryLog (sub_id, delivery_date, status) VALUES (?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, subId);
            ps.setDate(2, java.sql.Date.valueOf(date));
            ps.setString(3, status);
            ps.executeUpdate();
        }
    }

    // ================= HELPERS =================

    private LocalDate readDate() {
        try {
            return LocalDate.parse(txtDate.getText().trim());
        } catch (DateTimeParseException ex) {
            showError("Date must be in yyyy-MM-dd format, e.g. 2026-10-12.");
            return null;
        }
    }

    private void updateSummary() {
        int delivered = 0, skipped = 0, holiday = 0, pending = 0;
        for (int i = 0; i < model.getRowCount(); i++) {
            switch (String.valueOf(model.getValueAt(i, COL_STATUS))) {
                case "Delivered": delivered++; break;
                case "Skipped":   skipped++; break;
                case "Holiday":   holiday++; break;
                default:          pending++;
            }
        }
        lblSummary.setText("Delivered: " + delivered + "    Skipped: " + skipped
                + "    Holiday: " + holiday + "    Pending: " + pending);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // Lets you run this screen on its own for testing
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new DeliveryScreen().setVisible(true));
    }
}