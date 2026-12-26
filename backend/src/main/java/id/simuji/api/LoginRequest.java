package id.simuji.api;

public record LoginRequest(String username, String password, String role) {
    public void validate() {
        if (username == null || username.isBlank() || password == null || password.isBlank()
                || (!"MAHASISWA".equals(role) && !"DOSEN".equals(role))) {
            throw new IllegalArgumentException("Username, password, dan peran wajib diisi.");
        }
    }
}
