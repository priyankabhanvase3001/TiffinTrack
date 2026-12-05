package ui;

import db.DBConnection;
import java.awt.*;
import java.sql.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class CustomerScreen extends JFrame {

    private static final int VENDOR_ID = 1;   // single-vendor demo (Annapurna Tiffin Service)

    private final JTextField txtId = new JTextField();
    private final JTextField txtName = new JTextField();
    private final JTextField txtContact = new JTextField();
    private final JTextField txtAddress = new JTextField();

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"ID", "Name", "Contact", "Address"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    private final JTable table = new JTable(model);

    public CustomerScreen() {
        setTitle("TiffinTrack - Customer Management");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(750, 520);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // ----- form -----
        txtId.setEditable(false);
        JPanel form = new JPanel(new GridLayout(4, 2, 8, 8));
        form.setBorder(BorderFactory.createTitledBorder("Customer Details"));
        form.add(new JLabel("ID (auto):"));  form.add(txtId);
        form.add(new JLabel("Name:"));       form.add(txtName);
        form.add(new JLabel("Contact:"));    form.add(txtContact);
        form.add(new JLabel("Address:"));    form.add(txtAddress);

        // ----- buttons -----
        JButton btnAdd = new JButton("Add");
        JButton btnUpdate = new JButton("Update");
        JButton btnDelete = new JButton("Delete");
        JButton btnClear = new JButton("Clear");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        buttons.add(btnAdd);
        buttons.add(btnUpdate);
        buttons.add(btnDelete);
        buttons.add(btnClear);

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        top.add(form, BorderLayout.CENTER);
        top.add(buttons, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        // ----- events -----
        btnAdd.addActionListener(e -> addCustomer());
        btnUpdate.addActionListener(e -> updateCustomer());
        btnDelete.addActionListener(e -> deleteCustomer());
        btnClear.addActionListener(e -> clearForm());
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                fillFormFromRow();
            }
        });

        loadCustomers();
    }

    // ================= DATABASE METHODS =================

    private void loadCustomers() {
        model.setRowCount(0);
        String sql = "SELECT customer_id, name, contact, address FROM Customer "
                   + "WHERE vendor_id = ? ORDER BY customer_id";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, VENDOR_ID);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    model.addRow(new Object[]{
                        rs.getInt("customer_id"),
                        rs.getString("name"),
                        rs.getString("contact"),
                        rs.getString("address")
                    });
                }
            }
        } catch (SQLException ex) {
            showError("Could not load customers: " + ex.getMessage());
        }
    }

    private void addCustomer() {
        if (!inputIsValid()) {
            return;
        }
        String sql = "INSERT INTO Customer (vendor_id, name, contact, address) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, VENDOR_ID);
            ps.setString(2, txtName.getText().trim());
            ps.setString(3, txtContact.getText().trim());
            ps.setString(4, txtAddress.getText().trim());
            ps.executeUpdate();
            JOptionPane.showMessageDialog(this, "Customer added.");
            clearForm();
            loadCustomers();
        } catch (SQLException ex) {
            showError("Could not add customer: " + ex.getMessage());
        }
    }

    private void updateCustomer() {
        if (txtId.getText().isEmpty()) {
            showError("Select a customer from the table first.");
            return;
        }
        if (!inputIsValid()) {
            return;
        }
        String sql = "UPDATE Customer SET name = ?, contact = ?, address = ? WHERE customer_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, txtName.getText().trim());
            ps.setString(2, txtContact.getText().trim());
            ps.setString(3, txtAddress.getText().trim());
            ps.setInt(4, Integer.parseInt(txtId.getText()));
            ps.executeUpdate();
            JOptionPane.showMessageDialog(this, "Customer updated.");
            clearForm();
            loadCustomers();
        } catch (SQLException ex) {
            showError("Could not update customer: " + ex.getMessage());
        }
    }

    private void deleteCustomer() {
        if (txtId.getText().isEmpty()) {
            showError("Select a customer from the table first.");
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete this customer?\nTheir subscriptions, deliveries and payments will also be deleted.",
                "Confirm delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        String sql = "DELETE FROM Customer WHERE customer_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, Integer.parseInt(txtId.getText()));
            ps.executeUpdate();
            clearForm();
            loadCustomers();
        } catch (SQLException ex) {
            showError("Could not delete customer: " + ex.getMessage());
        }
    }

    // ================= HELPERS =================

    private boolean inputIsValid() {
        if (txtName.getText().trim().isEmpty()) {
            showError("Name cannot be empty.");
            return false;
        }
        if (!txtContact.getText().trim().matches("\\d{10}")) {
            showError("Contact must be exactly 10 digits.");
            return false;
        }
        return true;
    }

    private void fillFormFromRow() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        txtId.setText(cell(row, 0));
        txtName.setText(cell(row, 1));
        txtContact.setText(cell(row, 2));
        txtAddress.setText(cell(row, 3));
    }

    private String cell(int row, int col) {
        Object value = model.getValueAt(row, col);
        return value == null ? "" : value.toString();
    }

    private void clearForm() {
        txtId.setText("");
        txtName.setText("");
        txtContact.setText("");
        txtAddress.setText("");
        table.clearSelection();
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // Lets you run this screen on its own for testing
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new CustomerScreen().setVisible(true));
    }
}