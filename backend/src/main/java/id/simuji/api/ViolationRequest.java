package id.simuji.api;

public record ViolationRequest(String type) {

    public void validate() {
        if (!"TAB_HIDDEN".equals(type) && !"FULLSCREEN_EXIT".equals(type)) {
            throw new IllegalArgumentException("Jenis pelanggaran tidak valid.");
        }
    }
}
