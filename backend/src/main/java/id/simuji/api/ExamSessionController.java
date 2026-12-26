package id.simuji.api;

import java.sql.Statement;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.transaction.annotation.Transactional;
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

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/sessions")
public class ExamSessionController {

    private static final String SELECT_SESSION = """
            SELECT s.id, s.title, s.course, s.question_id, s.duration_minutes,
                   s.token, s.status, u.display_name AS teacher_name
            FROM exam_sessions s
            JOIN users u ON u.id = s.owner_id
            """;

    private final JdbcTemplate jdbcTemplate;
    private final SessionAuth sessionAuth;
    private final SecureRandom secureRandom = new SecureRandom();

    public ExamSessionController(JdbcTemplate jdbcTemplate, SessionAuth sessionAuth) {
        this.jdbcTemplate = jdbcTemplate;
        this.sessionAuth = sessionAuth;
    }

    @GetMapping
    public List<Map<String, Object>> list(HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        return jdbcTemplate.query(SELECT_SESSION + " WHERE s.owner_id = ? ORDER BY s.id DESC",
                (result, rowNumber) -> toSession(result.getLong("id"), result.getString("title"),
                        result.getString("course"), result.getLong("question_id"),
                        result.getInt("duration_minutes"), result.getString("token"),
                        result.getString("status"), result.getString("teacher_name")), user.id());
    }

    @PostMapping
    @Transactional
    public Map<String, Object> create(@RequestBody ExamSessionRequest request, HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        validate(request);
        List<Long> questionIds = request.selectedQuestionIds();
        requireOwnedQuestions(user.id(), questionIds);
        String token = createToken();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO exam_sessions (owner_id, title, course, question_id, token, status, duration_minutes) VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, user.id());
            statement.setString(2, request.title().trim());
            statement.setString(3, request.course().trim());
            statement.setLong(4, questionIds.get(0));
            statement.setString(5, token);
            statement.setInt(6, request.selectedDurationMinutes());
            return statement;
        }, keyHolder);
        Number id = keyHolder.getKey();
        if (id == null) {
            throw new IllegalStateException("ID sesi tidak berhasil dibuat.");
        }
        replaceSessionQuestions(id.longValue(), questionIds);
        return get(id.longValue(), user.id());
    }

    @PutMapping("/{id}")
    @Transactional
    public Map<String, Object> update(@PathVariable long id, @RequestBody ExamSessionRequest request, HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        validate(request);
        List<Long> questionIds = request.selectedQuestionIds();
        requireOwnedQuestions(user.id(), questionIds);
        Integer ownedSession = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_sessions WHERE id = ? AND owner_id = ?", Integer.class, id, user.id());
        if (ownedSession == null || ownedSession == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan.");
        }
        Integer participantCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_participants WHERE session_id = ?", Integer.class, id);
        Integer currentDuration = jdbcTemplate.queryForObject(
                "SELECT duration_minutes FROM exam_sessions WHERE id = ?", Integer.class, id);
        List<Long> currentQuestionIds = jdbcTemplate.query(
                "SELECT question_id FROM exam_session_questions WHERE session_id = ? ORDER BY position",
                (result, rowNumber) -> result.getLong("question_id"), id);
        if (participantCount != null && participantCount > 0
                && (currentDuration != request.selectedDurationMinutes()
                        || !currentQuestionIds.equals(questionIds))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Durasi dan daftar soal tidak dapat diubah setelah mahasiswa mulai ujian.");
        }
        jdbcTemplate.update(
                "UPDATE exam_sessions SET title = ?, course = ?, question_id = ?, duration_minutes = ? WHERE id = ? AND owner_id = ?",
                request.title().trim(), request.course().trim(), questionIds.get(0),
                request.selectedDurationMinutes(), id, user.id());
        replaceSessionQuestions(id, questionIds);
        return get(id, user.id());
    }

    @GetMapping("/{id}/violations")
    public List<Map<String, Object>> violations(@PathVariable long id, HttpSession session) {
        SessionUser teacher = sessionAuth.requireRole(session, "DOSEN");
        Integer ownedSession = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_sessions WHERE id = ? AND owner_id = ?", Integer.class, id, teacher.id());
        if (ownedSession == null || ownedSession == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan.");
        }
        return jdbcTemplate.query("""
                SELECT v.id, v.violation_type, v.occurred_at, u.display_name AS student_name, u.username
                FROM exam_violations v
                JOIN users u ON u.id = v.student_id
                WHERE v.session_id = ?
                ORDER BY v.occurred_at DESC
                """, (result, rowNumber) -> Map.of(
                "id", result.getLong("id"),
                "type", result.getString("violation_type"),
                "occurredAt", result.getTimestamp("occurred_at"),
                "studentName", result.getString("student_name"),
                "username", result.getString("username")), id);
    }

    @GetMapping("/{id}/participants")
    public Map<String, Object> participants(@PathVariable long id, HttpSession session) {
        SessionUser teacher = sessionAuth.requireRole(session, "DOSEN");
        Integer ownedSession = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_sessions WHERE id = ? AND owner_id = ?", Integer.class, id, teacher.id());
        if (ownedSession == null || ownedSession == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan.");
        }
        Integer totalQuestions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_session_questions WHERE session_id = ?", Integer.class, id);
        List<Map<String, Object>> students = jdbcTemplate.query("""
                SELECT u.display_name, u.username, p.submitted_at,
                       (SELECT COUNT(*) FROM exam_answers a
                        WHERE a.session_id = p.session_id AND a.student_id = p.student_id) AS answered,
                       (SELECT COUNT(*) FROM exam_violations v
                        WHERE v.session_id = p.session_id AND v.student_id = p.student_id) AS violations
                FROM exam_participants p
                JOIN users u ON u.id = p.student_id
                WHERE p.session_id = ?
                ORDER BY p.joined_at, p.id
                """, (result, rowNumber) -> {
            // The client only reports the final strike, so any recorded violation means the attempt was locked.
            int violations = result.getInt("violations");
            String status = violations > 0 ? "LOCKED"
                    : result.getTimestamp("submitted_at") != null ? "SUBMITTED" : "ACTIVE";
            return Map.<String, Object>of(
                    "name", result.getString("display_name"),
                    "nim", result.getString("username"),
                    "answered", result.getInt("answered"),
                    "violations", violations > 0 ? 3 : violations,
                    "status", status);
        }, id);
        return Map.<String, Object>of("totalQuestions", totalQuestions == null ? 0 : totalQuestions, "students", students);
    }

    @PatchMapping("/{id}/status")
    public Map<String, Object> updateStatus(@PathVariable long id, @RequestBody SessionStatusRequest request,
            HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        if (request.status() == null || !request.status().matches("ACTIVE|CLOSED")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status harus ACTIVE atau CLOSED.");
        }
        jdbcTemplate.update("UPDATE exam_sessions SET status = ? WHERE id = ? AND owner_id = ?",
                request.status(), id, user.id());
        return get(id, user.id());
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable long id, HttpSession session) {
        SessionUser user = sessionAuth.requireRole(session, "DOSEN");
        int deleted = jdbcTemplate.update("DELETE FROM exam_sessions WHERE id = ? AND owner_id = ?", id, user.id());
        if (deleted == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan.");
        }
    }

    private Map<String, Object> get(long id, long teacherId) {
        return jdbcTemplate.query(SELECT_SESSION + " WHERE s.id = ? AND s.owner_id = ?",
                (result, rowNumber) -> toSession(result.getLong("id"), result.getString("title"),
                        result.getString("course"), result.getLong("question_id"),
                        result.getInt("duration_minutes"), result.getString("token"),
                        result.getString("status"), result.getString("teacher_name")), id, teacherId)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sesi tidak ditemukan."));
    }

    private Map<String, Object> toSession(long id, String title, String course, long questionId,
            int durationMinutes, String token, String status, String teacherName) {
        List<Long> questionIds = jdbcTemplate.query(
                "SELECT question_id FROM exam_session_questions WHERE session_id = ? ORDER BY position",
                (result, rowNumber) -> result.getLong("question_id"), id);
        List<String> questionTitles = jdbcTemplate.query("""
                SELECT q.title
                FROM exam_session_questions sq
                JOIN questions q ON q.id = sq.question_id
                WHERE sq.session_id = ?
                ORDER BY sq.position
                """, (result, rowNumber) -> result.getString("title"), id);
        Integer violationCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_violations WHERE session_id = ?", Integer.class, id);
        return Map.ofEntries(
                Map.entry("id", id),
                Map.entry("title", title),
                Map.entry("course", course),
                Map.entry("questionId", questionId),
                Map.entry("questionIds", questionIds),
                Map.entry("questionCount", questionIds.size()),
                Map.entry("questionTitle", String.join(", ", questionTitles)),
                Map.entry("token", token),
                Map.entry("durationMinutes", durationMinutes),
                Map.entry("violationCount", violationCount == null ? 0 : violationCount),
                Map.entry("status", status),
                Map.entry("teacherName", teacherName));
    }

    private void requireOwnedQuestions(long teacherId, List<Long> questionIds) {
        String placeholders = String.join(",", java.util.Collections.nCopies(questionIds.size(), "?"));
        List<Object> parameters = new ArrayList<>(questionIds);
        parameters.add(teacherId);
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM questions WHERE id IN (" + placeholders + ") AND owner_id = ?",
                Integer.class, parameters.toArray());
        if (count == null || count != questionIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Satu atau beberapa soal tidak ditemukan di bank soal akun dosen ini.");
        }
    }

    private void replaceSessionQuestions(long sessionId, List<Long> questionIds) {
        jdbcTemplate.update("DELETE FROM exam_session_questions WHERE session_id = ?", sessionId);
        List<Object[]> rows = new ArrayList<>();
        for (int position = 0; position < questionIds.size(); position++) {
            rows.add(new Object[] { sessionId, questionIds.get(position), position + 1 });
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO exam_session_questions (session_id, question_id, position) VALUES (?, ?, ?)", rows);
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

}
