package id.simuji.api;

import java.util.List;

public record ExamSessionRequest(String title, String course, List<Long> questionIds, Long questionId,
        Integer durationMinutes) {

    public List<Long> selectedQuestionIds() {
        if (questionIds != null && !questionIds.isEmpty()) {
            return questionIds;
        }
        return questionId == null ? List.of() : List.of(questionId);
    }

    public int selectedDurationMinutes() {
        return durationMinutes == null ? 60 : durationMinutes;
    }

    public void validate() {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Nama sesi wajib diisi.");
        }
        if (course == null || course.isBlank()) {
            throw new IllegalArgumentException("Mata kuliah wajib diisi.");
        }
        List<Long> selectedIds = selectedQuestionIds();
        if (selectedIds.isEmpty() || selectedIds.stream().anyMatch(id -> id == null || id < 1)) {
            throw new IllegalArgumentException("Pilih minimal satu soal untuk sesi ujian.");
        }
        if (selectedIds.size() != selectedIds.stream().distinct().count()) {
            throw new IllegalArgumentException("Soal yang sama tidak boleh dipilih lebih dari sekali.");
        }
        if (selectedDurationMinutes() < 1 || selectedDurationMinutes() > 300) {
            throw new IllegalArgumentException("Durasi sesi harus antara 1 sampai 300 menit.");
        }
    }
}
