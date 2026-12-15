package id.simuji.api;

import java.sql.Statement;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private static final String SELECT_COLUMNS =
            "id, course, title, prompt, option_a, option_b, option_c, option_d, correct_answer";

    private final JdbcTemplate jdbcTemplate;

    public QuestionController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return jdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM questions ORDER BY id DESC",
                (result, rowNumber) -> toQuestion(result.getLong("id"), result.getString("course"),
                        result.getString("title"), result.getString("prompt"), result.getString("option_a"),
                        result.getString("option_b"), result.getString("option_c"), result.getString("option_d"),
                        result.getString("correct_answer")));
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable long id) {
        return jdbcTemplate.query("SELECT " + SELECT_COLUMNS + " FROM questions WHERE id = ?",
                (result, rowNumber) -> toQuestion(result.getLong("id"), result.getString("course"),
                        result.getString("title"), result.getString("prompt"), result.getString("option_a"),
                        result.getString("option_b"), result.getString("option_c"), result.getString("option_d"),
                        result.getString("correct_answer")), id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Soal tidak ditemukan."));
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody QuestionRequest question) {
        validate(question);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO questions (course, title, prompt, option_a, option_b, option_c, option_d, correct_answer) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            bind(statement, question);
            return statement;
        }, keyHolder);
        Number id = keyHolder.getKey();
        if (id == null) {
            throw new IllegalStateException("ID soal tidak berhasil dibuat.");
        }
        return get(id.longValue());
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable long id, @RequestBody QuestionRequest question) {
        validate(question);
        int updated = jdbcTemplate.update(
                "UPDATE questions SET course = ?, title = ?, prompt = ?, option_a = ?, option_b = ?, option_c = ?, option_d = ?, correct_answer = ? WHERE id = ?",
                question.course().trim(), question.title().trim(), question.prompt().trim(),
                question.optionA().trim(), question.optionB().trim(), question.optionC().trim(),
                question.optionD().trim(), question.correctAnswer(), id);
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Soal tidak ditemukan.");
        }
        return get(id);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable long id) {
        int deleted = jdbcTemplate.update("DELETE FROM questions WHERE id = ?", id);
        if (deleted == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Soal tidak ditemukan.");
        }
    }

    private static void validate(QuestionRequest question) {
        try {
            question.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
    }

    private static void bind(java.sql.PreparedStatement statement, QuestionRequest question)
            throws java.sql.SQLException {
        statement.setString(1, question.course().trim());
        statement.setString(2, question.title().trim());
        statement.setString(3, question.prompt().trim());
        statement.setString(4, question.optionA().trim());
        statement.setString(5, question.optionB().trim());
        statement.setString(6, question.optionC().trim());
        statement.setString(7, question.optionD().trim());
        statement.setString(8, question.correctAnswer());
    }

    private static Map<String, Object> toQuestion(long id, String course, String title, String prompt,
            String optionA, String optionB, String optionC, String optionD, String correctAnswer) {
        return Map.of("id", id, "course", course, "title", title, "prompt", prompt,
                "optionA", optionA, "optionB", optionB, "optionC", optionC, "optionD", optionD,
                "correctAnswer", correctAnswer);
    }
}
