package id.simuji.api;

public record QuestionRequest(
        String course,
        String title,
        String prompt,
        String optionA,
        String optionB,
        String optionC,
        String optionD,
        String correctAnswer) {

    public void validate() {
        require(course, "Mata kuliah");
        require(title, "Judul soal");
        require(prompt, "Pertanyaan");
        require(optionA, "Pilihan A");
        require(optionB, "Pilihan B");
        require(optionC, "Pilihan C");
        require(optionD, "Pilihan D");
        if (correctAnswer == null || !correctAnswer.matches("[ABCD]")) {
            throw new IllegalArgumentException("Jawaban benar harus A, B, C, atau D.");
        }
    }

    private static void require(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " wajib diisi.");
        }
    }
}
