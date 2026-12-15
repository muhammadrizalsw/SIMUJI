package id.simuji.api;

import java.sql.Statement;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/sessions")
public class ExamSessionController {

    private static final String SELECT_SESSION = """
            SELECT s.id, s.title, s.course, s.question_id, q.title AS question_title,
                   s.token, s.status
            FROM exam_sessions s
            JOIN questions q ON q.id = s.question_id
            """;

    private final JdbcTemplate jdbcTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    public ExamSessionController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return jdbcTemplate.query(SELECT_SESSION + " ORDER BY s.id DESC",
                (result, rowNumber) -> toSession(result.getLong("id"), result.getString("title"),
                        result.getString("course"), result.getLong("question_id"),
                        result.getString("question_title"), result.getString("token"),
                        result.getString("status")));
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody ExamSessionRequest request) {
        validate(request);
        String token = createToken();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO exam_sessions (title, course, question_id, token, status) VALUES (?, ?, ?, ?, 'ACTIVE')",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, request.title().trim());
            statement.setString(2, request.course().trim());
            statement.setLong(3, request.questionId());
            statement.setString(4, token);
            return statement;
        }, keyHolder);
        Number id = keyHolder.getKey();
        if (id == null) {
            throw new IllegalStateException("ID sesi tidak berhasil dibuat.");
        }
        return get(id.longValue());
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable long id, @RequestBody ExamSessionRequest request) {
        validate(request);
        int updated = jdbcTemplate.update(
                "UPDATE exam_sessions SET title = ?, course = ?, question_id = ? WHERE id = ?",
                request.title().trim(), request.course().trim(), request.questionId(), id);
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan.");
        }
        return get(id);
    }

    @PatchMapping("/{id}/status")
    public Map<String, Object> updateStatus(@PathVariable long id, @RequestBody SessionStatusRequest request) {
        if (request.status() == null || !request.status().matches("ACTIVE|CLOSED")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status harus ACTIVE atau CLOSED.");
        }
        int updated = jdbcTemplate.update("UPDATE exam_sessions SET status = ? WHERE id = ?", request.status(), id);
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan.");
        }
        return get(id);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable long id) {
        int deleted = jdbcTemplate.update("DELETE FROM exam_sessions WHERE id = ?", id);
        if (deleted == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan.");
        }
    }

    private Map<String, Object> get(long id) {
        return jdbcTemplate.query(SELECT_SESSION + " WHERE s.id = ?",
                (result, rowNumber) -> toSession(result.getLong("id"), result.getString("title"),
                        result.getString("course"), result.getLong("question_id"),
                        result.getString("question_title"), result.getString("token"),
                        result.getString("status")), id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan."));
    }

    private String createToken() {
        String token;
        do {
            token = String.format("%06d", secureRandom.nextInt(1_000_000));
        } while (jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_sessions WHERE token = ?", Integer.class, token) > 0);
        return token;
    }

    private static void validate(ExamSessionRequest request) {
        try {
            request.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
    }

    private static Map<String, Object> toSession(long id, String title, String course, long questionId,
            String questionTitle, String token, String status) {
        return Map.of("id", id, "title", title, "course", course, "questionId", questionId,
                "questionTitle", questionTitle, "token", token, "status", status);
    }
}
