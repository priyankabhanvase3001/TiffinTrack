package ui;

import db.DBConnection;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.swing.*;

public class Dashboard extends JFrame {

    private static final int VENDOR_ID = 1;   // single-vendor demo

    private final JLabel lblVendor = new JLabel(" ");
    private final JLabel lblCustomers = makeValueLabel();
    private final JLabel lblPendingToday = makeValueLabel();
    private final JLabel lblOutstanding = makeValueLabel();
    private final JLabel lblRevenue = makeValueLabel();

    public Dashboard() {
        setTitle("TiffinTrack - Dashboard");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);   // closing the dashboard closes the whole app
        setSize(860, 480);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));
        
        JMenuBar menuBar = new JMenuBar();
        JMenu account = new JMenu("Account");
        JMenuItem logout = new JMenuItem("Logout");
        logout.addActionListener(e -> {
            db.Session.logout();
            for (Window w : Window.getWindows()) {
                w.dispose();   // closes the dashboard and any open screens
            }
            new LoginScreen().setVisible(true);
        });
        account.add(logout);
        menuBar.add(account);
        setJMenuBar(menuBar);
        
        // ----- header -----
        JLabel title = new JLabel("TiffinTrack", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 30f));

        lblVendor.setHorizontalAlignment(SwingConstants.CENTER);
        lblVendor.setForeground(Color.DARK_GRAY);

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(16, 10, 4, 10));
        header.add(title, BorderLayout.CENTER);
        header.add(lblVendor, BorderLayout.SOUTH);

        // ----- stat cards -----
        JPanel stats = new JPanel(new GridLayout(1, 4, 12, 12));
        stats.add(makeCard("Active customers", lblCustomers));
        stats.add(makeCard("Deliveries pending today", lblPendingToday));
        stats.add(makeCard("Total outstanding", lblOutstanding));
        stats.add(makeCard("Revenue this month", lblRevenue));

        // ----- buttons -----
        JButton btnCustomers = makeButton("Customers");
        JButton btnSubscriptions = makeButton("Subscriptions");
        JButton btnDeliveries = makeButton("Daily Deliveries");
        JButton btnPayments = makeButton("Payments");
        JButton btnReports = makeButton("Reports");
        JButton btnRefresh = makeButton("Refresh Numbers");

        JPanel buttons = new JPanel(new GridLayout(2, 3, 12, 12));
        buttons.add(btnCustomers);
        buttons.add(btnSubscriptions);
        buttons.add(btnDeliveries);
        buttons.add(btnPayments);
        buttons.add(btnReports);
        buttons.add(btnRefresh);

        JPanel center = new JPanel(new BorderLayout(10, 16));
        center.setBorder(BorderFactory.createEmptyBorder(8, 16, 16, 16));
        center.add(stats, BorderLayout.NORTH);
        center.add(buttons, BorderLayout.CENTER);

        add(header, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);

        // ----- events -----
        btnCustomers.addActionListener(e -> openScreen(new CustomerScreen()));
        btnSubscriptions.addActionListener(e -> openScreen(new SubscriptionScreen()));
        btnDeliveries.addActionListener(e -> openScreen(new DeliveryScreen()));
        btnPayments.addActionListener(e -> openScreen(new PaymentScreen()));
        btnReports.addActionListener(e -> openScreen(new ReportsScreen()));
        btnRefresh.addActionListener(e -> loadStats());

        loadStats();
    }

    // ================= DATABASE METHODS =================

    private void loadStats() {
        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.ENGLISH));

        String vendorSql = "SELECT name FROM Vendor WHERE vendor_id = ?";

        String customersSql = "SELECT COUNT(DISTINCT s.customer_id) FROM Subscription s "
                + "JOIN Customer c ON s.customer_id = c.customer_id "
                + "WHERE c.vendor_id = ? AND s.status = 'Active'";

        String pendingSql = "SELECT COUNT(*) FROM Subscription s "
                + "JOIN Customer c ON s.customer_id = c.customer_id "
                + "LEFT JOIN DeliveryLog d ON d.sub_id = s.sub_id AND d.delivery_date = CURDATE() "
                + "WHERE c.vendor_id = ? AND s.status = 'Active' "
                + "AND CURDATE() BETWEEN s.start_date AND s.end_date AND d.log_id IS NULL";

        String outstandingSql = "SELECT COALESCE(SUM(balance), 0) FROM pending_dues";

        String revenueSql = "SELECT COALESCE(SUM(p.amount_paid), 0) FROM Payment p "
                + "JOIN Subscription s ON p.sub_id = s.sub_id "
                + "JOIN Customer c ON s.customer_id = c.customer_id "
                + "WHERE c.vendor_id = ? AND YEAR(p.payment_date) = YEAR(CURDATE()) "
                + "AND MONTH(p.payment_date) = MONTH(CURDATE())";

        try (Connection con = DBConnection.getConnection()) {
            lblVendor.setText(scalar(con, vendorSql, true) + "   |   " + today);
            lblCustomers.setText(scalar(con, customersSql, true));
            lblPendingToday.setText(scalar(con, pendingSql, true));
            lblOutstanding.setText("Rs." + scalar(con, outstandingSql, false));
            lblRevenue.setText("Rs." + scalar(con, revenueSql, true));
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Could not load dashboard numbers: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // Runs a query that returns a single value
    private String scalar(Connection con, String sql, boolean withVendor) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            if (withVendor) {
                ps.setInt(1, VENDOR_ID);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : "0";
            }
        }
    }

    // ================= HELPERS =================

    // Opens a screen and refreshes the numbers when that screen is closed
    private void openScreen(JFrame screen) {
        screen.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                loadStats();
            }
        });
        screen.setVisible(true);
    }

    private static JLabel makeValueLabel() {
        JLabel label = new JLabel("-", SwingConstants.CENTER);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 24f));
        return label;
    }

    private static JPanel makeCard(String caption, JLabel valueLabel) {
        JLabel cap = new JLabel(caption, SwingConstants.CENTER);
        cap.setForeground(Color.DARK_GRAY);

        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200)),
                BorderFactory.createEmptyBorder(16, 8, 16, 8)));
        card.add(valueLabel, BorderLayout.CENTER);
        card.add(cap, BorderLayout.SOUTH);
        return card;
    }

    private static JButton makeButton(String text) {
        JButton button = new JButton(text);
        button.setFont(button.getFont().deriveFont(Font.BOLD, 15f));
        return button;
    }

    // Lets you run the dashboard directly
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Dashboard().setVisible(true));
    }
}