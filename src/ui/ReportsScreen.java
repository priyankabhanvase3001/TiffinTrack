package ui;

import db.DBConnection;
import java.awt.*;
import java.math.BigDecimal;
import java.sql.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class ReportsScreen extends JFrame {

    private static final int VENDOR_ID = 1;   // single-vendor demo

    private final DefaultTableModel duesModel = newModel();
    private final DefaultTableModel skipModel = newModel();
    private final DefaultTableModel revenueModel = newModel();

    private final JTable duesTable = new JTable(duesModel);
    private final JTable skipTable = new JTable(skipModel);
    private final JTable revenueTable = new JTable(revenueModel);

    private final JLabel duesSummary = new JLabel(" ");
    private final JLabel skipSummary = new JLabel(" ");
    private final JLabel revenueSummary = new JLabel(" ");

    public ReportsScreen() {
        setTitle("TiffinTrack - Reports");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(860, 520);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Pending Dues", buildTab(duesTable, duesSummary,
                "Customers who still owe money.   Source: view pending_dues   (balance = total due - total paid)"));
        tabs.addTab("Frequent Skippers", buildTab(skipTable, skipSummary,
                "Customers who skipped 3 or more deliveries this month.   Source: view frequent_skippers"));
        tabs.addTab("Monthly Revenue", buildTab(revenueTable, revenueSummary,
                "Payments received per month.   Source: view monthly_revenue"));

        JButton btnRefresh = new JButton("Refresh");
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
        bottom.add(btnRefresh);

        add(tabs, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        btnRefresh.addActionListener(e -> refreshAll());
        tabs.addChangeListener(e -> refreshAll());

        refreshAll();
    }

    // ================= BUILDING THE SCREEN =================

    private static DefaultTableModel newModel() {
        return new DefaultTableModel() {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
    }

    private JPanel buildTab(JTable table, JLabel summary, String description) {
        table.setRowHeight(26);

        JLabel info = new JLabel(description);
        info.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        info.setForeground(Color.DARK_GRAY);

        summary.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        summary.setFont(summary.getFont().deriveFont(Font.BOLD));

        JPanel panel = new JPanel(new BorderLayout());
        panel.add(info, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        panel.add(summary, BorderLayout.SOUTH);
        return panel;
    }

    // ================= DATABASE METHODS =================

    private void refreshAll() {
        // Tab 1: pending dues
        loadReport(duesModel,
                "SELECT customer_id, name, sub_id, total_due, total_paid, balance "
              + "FROM pending_dues ORDER BY balance DESC", null);
        duesSummary.setText(duesModel.getRowCount() == 0
                ? "No pending dues."
                : duesModel.getRowCount() + " subscription(s) with dues.   Total outstanding: Rs."
                  + sumColumn(duesModel, 5));

        // Tab 2: frequent skippers
        loadReport(skipModel,
                "SELECT sub_id, name, skip_count FROM frequent_skippers ORDER BY skip_count DESC", null);
        skipSummary.setText(skipModel.getRowCount() == 0
                ? "No customer has skipped 3 or more deliveries this month."
                : skipModel.getRowCount() + " customer(s) with 3 or more skips this month.");

        // Tab 3: monthly revenue
        loadReport(revenueModel,
                "SELECT `year`, "
              + "ELT(`month`, 'January','February','March','April','May','June','July',"
              + "'August','September','October','November','December') AS month_name, revenue "
              + "FROM monthly_revenue WHERE vendor_id = ? ORDER BY `year` DESC, `month` DESC",
                VENDOR_ID);
        revenueSummary.setText(revenueModel.getRowCount() == 0
                ? "No payments recorded yet."
                : "Total revenue across all months: Rs." + sumColumn(revenueModel, 2));
    }

    // Reads any query and fills the table; column names come from the query itself
    private void loadReport(DefaultTableModel model, String sql, Integer param) {
        model.setRowCount(0);
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (param != null) {
                ps.setInt(1, param);
            }
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int cols = meta.getColumnCount();

                Object[] headers = new Object[cols];
                for (int i = 1; i <= cols; i++) {
                    headers[i - 1] = meta.getColumnLabel(i).replace('_', ' ');
                }
                model.setColumnIdentifiers(headers);

                while (rs.next()) {
                    Object[] row = new Object[cols];
                    for (int i = 1; i <= cols; i++) {
                        row[i - 1] = rs.getObject(i);
                    }
                    model.addRow(row);
                }
            }
        } catch (SQLException ex) {
            showError("Could not load report: " + ex.getMessage());
        }
    }

    // ================= HELPERS =================

    private BigDecimal sumColumn(DefaultTableModel model, int col) {
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < model.getRowCount(); i++) {
            Object value = model.getValueAt(i, col);
            if (value != null) {
                total = total.add(new BigDecimal(value.toString()));
            }
        }
        return total;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // Lets you run this screen on its own for testing
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ReportsScreen().setVisible(true));
    }
}