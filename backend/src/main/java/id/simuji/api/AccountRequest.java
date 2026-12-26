package id.simuji.api;

public record AccountRequest(String username, String displayName, String password, String role) {
    public void validate() {
        require(username, "Username/NIM");
        require(displayName, "Nama lengkap");
        require(password, "Password");
        if (username.trim().length() < 3 || username.trim().length() > 120) {
            throw new IllegalArgumentException("Username/NIM harus berisi 3 sampai 120 karakter.");
        }
        if (displayName.trim().length() > 120) {
            throw new IllegalArgumentException("Nama lengkap maksimal 120 karakter.");
        }
        if (password.length() < 8 || password.length() > 72) {
            throw new IllegalArgumentException("Password harus berisi 8 sampai 72 karakter.");
        }
        if (!"MAHASISWA".equals(role) && !"DOSEN".equals(role)) {
            throw new IllegalArgumentException("Pilih peran Mahasiswa atau Dosen.");
        }
    }

    private static void require(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " wajib diisi.");
        }
    }
}
