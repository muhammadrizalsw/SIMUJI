package id.simuji.api;

public record ExamSessionRequest(String title, String course, Long questionId) {

    public void validate() {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Nama sesi wajib diisi.");
        }
        if (course == null || course.isBlank()) {
            throw new IllegalArgumentException("Mata kuliah wajib diisi.");
        }
        if (questionId == null || questionId < 1) {
            throw new IllegalArgumentException("Bank soal wajib dipilih.");
        }
    }
}
