package ui;

import db.DBConnection;
import db.Session;
import java.awt.*;
import java.sql.*;
import java.util.Arrays;
import javax.swing.*;

public class LoginScreen extends JFrame {

    private static final int MAX_ATTEMPTS = 3;
    private int attempts = 0;

    private final JTextField txtUser = new JTextField();
    private final JPasswordField txtPass = new JPasswordField();
    private final JLabel lblMessage = new JLabel(" ", SwingConstants.CENTER);

    public LoginScreen() {
        setTitle("TiffinTrack - Vendor Login");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);   // closing the login closes the app
        setSize(420, 320);
        setResizable(false);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // ----- title -----
        JLabel title = new JLabel("TiffinTrack", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 28f));
        JLabel subtitle = new JLabel("Vendor Login", SwingConstants.CENTER);
        subtitle.setForeground(Color.DARK_GRAY);

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(20, 10, 0, 10));
        header.add(title, BorderLayout.CENTER);
        header.add(subtitle, BorderLayout.SOUTH);

        // ----- form -----
        JPanel form = new JPanel(new GridLayout(2, 2, 8, 12));
        form.setBorder(BorderFactory.createEmptyBorder(10, 40, 0, 40));
        form.add(new JLabel("Username:"));
        form.add(txtUser);
        form.add(new JLabel("Password:"));
        form.add(txtPass);

        // ----- buttons + message -----
        JButton btnLogin = new JButton("Login");
        JButton btnExit = new JButton("Exit");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 5));
        buttons.add(btnLogin);
        buttons.add(btnExit);

        lblMessage.setForeground(new Color(180, 0, 0));

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 10, 20, 10));
        bottom.add(buttons, BorderLayout.NORTH);
        bottom.add(lblMessage, BorderLayout.SOUTH);

        add(header, BorderLayout.NORTH);
        add(form, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        // ----- events -----
        btnLogin.addActionListener(e -> login());
        btnExit.addActionListener(e -> System.exit(0));
        getRootPane().setDefaultButton(btnLogin);   // pressing Enter clicks Login
    }

    private void login() {
        String user = txtUser.getText().trim();
        char[] chars = txtPass.getPassword();
        String password = new String(chars);
        Arrays.fill(chars, ' ');   // clear the password from memory

        if (user.isEmpty() || password.isEmpty()) {
            lblMessage.setText("Enter your username and password.");
            return;
        }

        // The database hashes the typed password and compares it with the stored hash
        String sql = "SELECT vendor_id, name FROM Vendor WHERE username = ? AND password_hash = SHA2(?, 256)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, user);
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Session.login(rs.getInt("vendor_id"), rs.getString("name"));
                    new Dashboard().setVisible(true);
                    dispose();
                } else {
                    failedAttempt();
                }
            }
        } catch (SQLException ex) {
            lblMessage.setText("Database error: " + ex.getMessage());
        }
    }

    private void failedAttempt() {
        attempts++;
        txtPass.setText("");
        if (attempts >= MAX_ATTEMPTS) {
            JOptionPane.showMessageDialog(this, "Too many failed attempts. The application will close.",
                    "Login failed", JOptionPane.ERROR_MESSAGE);
            System.exit(0);
        }
        lblMessage.setText("Wrong username or password.  Attempts left: " + (MAX_ATTEMPTS - attempts));
    }

    public static void main(String[] args) {
        javax.swing.SwingUtilities.invokeLater(() -> new LoginScreen().setVisible(true));
    }
}

