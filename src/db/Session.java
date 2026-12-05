package db;

// Remembers which vendor is logged in
public class Session {

    private static int vendorId = 1;   // default 1 so each screen can still be run alone for testing
    private static String vendorName = "";

    public static void login(int id, String name) {
        vendorId = id;
        vendorName = name;
    }

    public static void logout() {
        vendorId = 0;
        vendorName = "";
    }

    public static int getVendorId() {
        return vendorId;
    }

    public static String getVendorName() {
        return vendorName;
    }
}