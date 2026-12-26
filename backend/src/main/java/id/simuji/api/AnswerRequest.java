package id.simuji.api;

public record AnswerRequest(String answer) {

    public void validate() {
        if (answer == null || !answer.matches("[ABCD]")) {
            throw new IllegalArgumentException("Pilih jawaban A, B, C, atau D.");
        }
    }
}
