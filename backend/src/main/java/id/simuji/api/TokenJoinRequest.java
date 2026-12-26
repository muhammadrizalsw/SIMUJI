package id.simuji.api;

public record TokenJoinRequest(String token) {
    public void validate() {
        if (token == null || !token.trim().matches("\\d{6}")) {
            throw new IllegalArgumentException("Token ujian harus terdiri dari 6 angka.");
        }
    }
}
