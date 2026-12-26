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

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private static final String SELECT_COLUMNS =
            "id, course, title, prompt, option_a, option_b, option_c, option_d, correct_answer";

    private final JdbcTemplate jdbcTemplate;
    private final SessionAuth sessionAuth;

    public QuestionController(JdbcTemplate jdbcTemplate, SessionAuth sessionAuth) {
        this.jdbcTemplate = jdbcTemplate;
        this.sessionAuth = sessionAuth;
    }

    @GetMapping
    public List<Map<String, Object>> list(HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        return jdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM questions WHERE owner_id = ? ORDER BY id DESC",
                (result, rowNumber) -> toQuestion(result.getLong("id"), result.getString("course"),
                        result.getString("title"), result.getString("prompt"), result.getString("option_a"),
                        result.getString("option_b"), result.getString("option_c"), result.getString("option_d"),
                        result.getString("correct_answer")), user.id());
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable long id, HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        return jdbcTemplate.query("SELECT " + SELECT_COLUMNS + " FROM questions WHERE id = ? AND owner_id = ?",
                (result, rowNumber) -> toQuestion(result.getLong("id"), result.getString("course"),
                        result.getString("title"), result.getString("prompt"), result.getString("option_a"),
                        result.getString("option_b"), result.getString("option_c"), result.getString("option_d"),
                        result.getString("correct_answer")), id, user.id())
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Soal tidak ditemukan."));
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody QuestionRequest question, HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        validate(question);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO questions (owner_id, course, title, prompt, option_a, option_b, option_c, option_d, correct_answer) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, user.id());
            bind(statement, question, 2);
            return statement;
        }, keyHolder);
        Number id = keyHolder.getKey();
        if (id == null) {
            throw new IllegalStateException("ID soal tidak berhasil dibuat.");
        }
        return get(id.longValue(), session);
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable long id, @RequestBody QuestionRequest question, HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        validate(question);
        int updated = jdbcTemplate.update(
                "UPDATE questions SET course = ?, title = ?, prompt = ?, option_a = ?, option_b = ?, option_c = ?, option_d = ?, correct_answer = ? WHERE id = ? AND owner_id = ?",
                question.course().trim(), question.title().trim(), question.prompt().trim(),
                question.optionA().trim(), question.optionB().trim(), question.optionC().trim(),
                question.optionD().trim(), question.correctAnswer(), id, user.id());
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Soal tidak ditemukan.");
        }
        return get(id, session);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable long id, HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        Integer linkedSessions = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM exam_session_questions sq
                JOIN exam_sessions s ON s.id = sq.session_id
                WHERE sq.question_id = ? AND s.owner_id = ?
                """, Integer.class, id, user.id());
        if (linkedSessions != null && linkedSessions > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Soal masih digunakan oleh sesi ujian.");
        }
        int deleted = jdbcTemplate.update("DELETE FROM questions WHERE id = ? AND owner_id = ?", id, user.id());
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

    private static void bind(java.sql.PreparedStatement statement, QuestionRequest question, int startIndex)
            throws java.sql.SQLException {
        statement.setString(startIndex, question.course().trim());
        statement.setString(startIndex + 1, question.title().trim());
        statement.setString(startIndex + 2, question.prompt().trim());
        statement.setString(startIndex + 3, question.optionA().trim());
        statement.setString(startIndex + 4, question.optionB().trim());
        statement.setString(startIndex + 5, question.optionC().trim());
        statement.setString(startIndex + 6, question.optionD().trim());
        statement.setString(startIndex + 7, question.correctAnswer());
    }

    private static Map<String, Object> toQuestion(long id, String course, String title, String prompt,
            String optionA, String optionB, String optionC, String optionD, String correctAnswer) {
        return Map.of("id", id, "course", course, "title", title, "prompt", prompt,
                "optionA", optionA, "optionB", optionB, "optionC", optionC, "optionD", optionD,
                "correctAnswer", correctAnswer);
    }
}
