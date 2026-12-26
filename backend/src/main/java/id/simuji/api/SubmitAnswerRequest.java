package id.simuji.api;

import java.util.List;

public record SubmitAnswerRequest(List<Answer> answers, String answer) {

    public record Answer(Long questionId, String answer) {
    }

    public void validate() {
        if (answers == null) {
            if (answer == null || !answer.matches("[ABCD]")) {
                throw new IllegalArgumentException("Pilih jawaban A, B, C, atau D.");
            }
            return;
        }
        if (answers.stream().anyMatch(item -> item == null || item.questionId() == null
                || item.questionId() < 1 || item.answer() == null || !item.answer().matches("[ABCD]"))) {
            throw new IllegalArgumentException("Setiap jawaban harus memiliki soal dan pilihan A, B, C, atau D.");
        }
        if (answers.size() != answers.stream().map(Answer::questionId).distinct().count()) {
            throw new IllegalArgumentException("Jawaban untuk soal yang sama tidak boleh dikirim lebih dari sekali.");
        }
    }
}
