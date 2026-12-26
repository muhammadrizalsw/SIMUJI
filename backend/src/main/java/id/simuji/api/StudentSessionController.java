package id.simuji.api;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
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
@RequestMapping("/api/student/sessions")
public class StudentSessionController {

    private final JdbcTemplate jdbcTemplate;
    private final SessionAuth sessionAuth;

    public StudentSessionController(JdbcTemplate jdbcTemplate, SessionAuth sessionAuth) {
        this.jdbcTemplate = jdbcTemplate;
        this.sessionAuth = sessionAuth;
    }

    @GetMapping
    public List<Map<String, Object>> list(HttpSession session) {
        SessionUser student = sessionAuth.requireRole(session, "MAHASISWA");
        expireOverdueSessions(student.id());
        return jdbcTemplate.query("""
                SELECT s.id, s.title, s.course, s.status, s.duration_minutes,
                       u.display_name AS teacher_name, p.submitted_at, p.started_at,
                       CAST(UNIX_TIMESTAMP(DATE_ADD(p.started_at, INTERVAL s.duration_minutes MINUTE)) AS UNSIGNED)
                           AS expires_at_seconds,
                       EXISTS (
                           SELECT 1 FROM exam_violations v
                           WHERE v.session_id = s.id AND v.student_id = p.student_id
                       ) AS violated
                FROM exam_participants p
                JOIN exam_sessions s ON s.id = p.session_id
                JOIN users u ON u.id = s.owner_id
                WHERE p.student_id = ?
                ORDER BY p.joined_at DESC
                """, (result, rowNumber) -> Map.of(
                "id", result.getLong("id"),
                "title", result.getString("title"),
                "course", result.getString("course"),
                "status", result.getString("status"),
                "teacherName", result.getString("teacher_name"),
                "durationMinutes", result.getInt("duration_minutes"),
                "expiresAtEpochMs", result.getLong("expires_at_seconds") * 1000L,
                "submitted", result.getTimestamp("submitted_at") != null,
                "violated", result.getBoolean("violated")), student.id());
    }

    @PostMapping("/join")
    public Map<String, Object> join(@RequestBody TokenJoinRequest request, HttpSession session) {
        SessionUser student = sessionAuth.requireRole(session, "MAHASISWA");
        try {
            request.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
        List<Map<String, Object>> sessions = jdbcTemplate.query("""
                SELECT s.id, s.title, s.course, s.status, s.duration_minutes,
                       u.display_name AS teacher_name,
                       (SELECT COUNT(*) FROM exam_session_questions sq WHERE sq.session_id = s.id) AS question_count
                FROM exam_sessions s
                JOIN users u ON u.id = s.owner_id
                WHERE s.token = ? AND s.status = 'ACTIVE'
                """, (result, rowNumber) -> Map.of(
                "id", result.getLong("id"),
                "title", result.getString("title"),
                "course", result.getString("course"),
                "status", result.getString("status"),
                "teacherName", result.getString("teacher_name"),
                "durationMinutes", result.getInt("duration_minutes"),
                "questionCount", result.getInt("question_count")), request.token().trim());

        if (sessions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Token tidak ditemukan atau sesi sudah ditutup.");
        }
        Map<String, Object> exam = sessions.get(0);
        long sessionId = ((Number) exam.get("id")).longValue();
        jdbcTemplate.update("INSERT IGNORE INTO exam_participants (session_id, student_id) VALUES (?, ?)",
                sessionId, student.id());
        Attempt attempt = requireAttempt(sessionId, student.id(), false);
        if (attempt.submittedAt() != null || attempt.violated()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ujian ini sudah selesai.");
        }
        if (isExpired(attempt)) {
            markExpired(sessionId, student.id(), attempt);
            throw new ResponseStatusException(HttpStatus.GONE, "Waktu ujian sudah habis.");
        }
        return Map.of(
                "id", sessionId,
                "title", exam.get("title"),
                "course", exam.get("course"),
                "status", exam.get("status"),
                "teacherName", exam.get("teacherName"),
                "durationMinutes", attempt.durationMinutes(),
                "questionCount", exam.get("questionCount"),
                "expiresAtEpochMs", expiresAtEpochMs(attempt));
    }

    @GetMapping("/{sessionId}/questions")
    public List<Map<String, Object>> questions(@PathVariable long sessionId, HttpSession session) {
        SessionUser student = sessionAuth.requireRole(session, "MAHASISWA");
        Attempt attempt = requireAttempt(sessionId, student.id(), false);
        ensureOpen(sessionId, student.id(), attempt);
        return jdbcTemplate.query("""
                SELECT q.id, q.course, q.title, q.prompt, q.option_a, q.option_b, q.option_c, q.option_d,
                       COALESCE(a.answer, '') AS selected_answer
                FROM exam_sessions s
                JOIN exam_session_questions sq ON sq.session_id = s.id
                JOIN questions q ON q.id = sq.question_id AND q.owner_id = s.owner_id
                LEFT JOIN exam_answers a
                    ON a.session_id = s.id AND a.question_id = q.id AND a.student_id = ?
                WHERE s.id = ?
                ORDER BY sq.position
                """, (result, rowNumber) -> Map.of(
                "id", result.getLong("id"),
                "course", result.getString("course"),
                "title", result.getString("title"),
                "prompt", result.getString("prompt"),
                "optionA", result.getString("option_a"),
                "optionB", result.getString("option_b"),
                "optionC", result.getString("option_c"),
                "optionD", result.getString("option_d"),
                "selectedAnswer", result.getString("selected_answer")), student.id(), sessionId);
    }

    @PutMapping("/{sessionId}/answers/{questionId}")
    @Transactional
    public Map<String, String> saveAnswer(@PathVariable long sessionId, @PathVariable long questionId,
            @RequestBody AnswerRequest request, HttpSession session) {
        SessionUser student = sessionAuth.requireRole(session, "MAHASISWA");
        try {
            request.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
        Attempt attempt = requireAttempt(sessionId, student.id(), true);
        ensureNotSubmitted(attempt);
        ensureActive(sessionId);
        if (isExpired(attempt)) {
            return Map.of("status", "expired");
        }
        Integer included = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exam_session_questions
                WHERE session_id = ? AND question_id = ?
                """, Integer.class, sessionId, questionId);
        if (included == null || included == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Soal tidak ditemukan di sesi ini.");
        }
        jdbcTemplate.update("""
                INSERT INTO exam_answers (session_id, student_id, question_id, answer)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE answer = VALUES(answer), submitted_at = CURRENT_TIMESTAMP
                """, sessionId, student.id(), questionId, request.answer());
        return Map.of("status", "saved");
    }

    @PostMapping("/{sessionId}/submit")
    @Transactional
    public Map<String, Object> submit(@PathVariable long sessionId, @RequestBody SubmitAnswerRequest request,
            HttpSession session) {
        SessionUser student = sessionAuth.requireRole(session, "MAHASISWA");
        try {
            request.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
        Attempt attempt = requireAttempt(sessionId, student.id(), true);
        ensureNotSubmitted(attempt);
        ensureActive(sessionId);
        if (isExpired(attempt)) {
            markExpired(sessionId, student.id(), attempt);
            return submissionResult(sessionId, student.id(), true);
        }
        List<Long> sessionQuestionIds = jdbcTemplate.query(
                "SELECT question_id FROM exam_session_questions WHERE session_id = ? ORDER BY position",
                (result, rowNumber) -> result.getLong("question_id"), sessionId);
        List<SubmitAnswerRequest.Answer> answers = request.answers();
        if (answers == null) {
            answers = List.of(new SubmitAnswerRequest.Answer(sessionQuestionIds.get(0), request.answer()));
        }
        if (answers.stream().anyMatch(answer -> !sessionQuestionIds.contains(answer.questionId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Jawaban memuat soal yang tidak termasuk dalam sesi ini.");
        }
        saveAnswers(sessionId, student.id(), answers);
        jdbcTemplate.update("""
                UPDATE exam_participants SET submitted_at = CURRENT_TIMESTAMP
                WHERE session_id = ? AND student_id = ? AND submitted_at IS NULL
                """, sessionId, student.id());
        return submissionResult(sessionId, student.id(), false);
    }

    @PostMapping("/{sessionId}/violations")
    @Transactional
    public Map<String, Object> reportViolation(@PathVariable long sessionId, @RequestBody ViolationRequest request,
            HttpSession session) {
        SessionUser student = sessionAuth.requireRole(session, "MAHASISWA");
        try {
            request.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
        Attempt attempt = requireAttempt(sessionId, student.id(), true);
        ensureNotSubmitted(attempt);
        ensureActive(sessionId);
        if (isExpired(attempt)) {
            markExpired(sessionId, student.id(), attempt);
            return Map.of("status", "expired");
        }
        jdbcTemplate.update("""
                INSERT INTO exam_violations (session_id, student_id, violation_type)
                VALUES (?, ?, ?)
                """, sessionId, student.id(), request.type());
        jdbcTemplate.update("""
                UPDATE exam_participants SET submitted_at = CURRENT_TIMESTAMP
                WHERE session_id = ? AND student_id = ? AND submitted_at IS NULL
                """, sessionId, student.id());
        return submissionResult(sessionId, student.id(), false);
    }

    private Map<String, Object> submissionResult(long sessionId, long studentId, boolean timeExpired) {
        Map<String, Object> totals = jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS total,
                       COALESCE(SUM(a.answer = q.correct_answer), 0) AS correct,
                       COUNT(a.id) AS answered
                FROM exam_session_questions sq
                LEFT JOIN exam_answers a
                    ON a.session_id = sq.session_id AND a.question_id = sq.question_id AND a.student_id = ?
                LEFT JOIN questions q ON q.id = sq.question_id
                WHERE sq.session_id = ?
                """, studentId, sessionId);
        long total = ((Number) totals.get("total")).longValue();
        long correct = ((Number) totals.get("correct")).longValue();
        long answered = ((Number) totals.get("answered")).longValue();
        int score = total == 0 ? 0 : (int) Math.round(correct * 100.0 / total);
        return Map.<String, Object>of(
                "status", "submitted",
                "answerCount", (int) answered,
                "timeExpired", timeExpired,
                "score", score,
                "correctCount", (int) correct);
    }

    private Attempt requireAttempt(long sessionId, long studentId, boolean lock) {
        String query = """
                SELECT p.started_at, p.submitted_at, s.duration_minutes, s.status,
                       EXISTS (
                           SELECT 1 FROM exam_violations v
                           WHERE v.session_id = s.id AND v.student_id = p.student_id
                       ) AS violated
                FROM exam_participants p
                JOIN exam_sessions s ON s.id = p.session_id
                WHERE p.session_id = ? AND p.student_id = ?
                """ + (lock ? " FOR UPDATE" : "");
        List<Attempt> attempts = jdbcTemplate.query(query, (result, rowNumber) -> new Attempt(
                result.getTimestamp("started_at"),
                result.getTimestamp("submitted_at"),
                result.getInt("duration_minutes"),
                result.getString("status"),
                result.getBoolean("violated")), sessionId, studentId);
        if (attempts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Masukkan token sesi sebelum membuka ujian.");
        }
        return attempts.get(0);
    }

    private void ensureOpen(long sessionId, long studentId, Attempt attempt) {
        ensureActive(sessionId);
        ensureNotSubmitted(attempt);
        if (isExpired(attempt)) {
            markExpired(sessionId, studentId, attempt);
            throw new ResponseStatusException(HttpStatus.GONE, "Waktu ujian sudah habis.");
        }
    }

    private void ensureActive(long sessionId) {
        Integer active = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_sessions WHERE id = ? AND status = 'ACTIVE'",
                Integer.class, sessionId);
        if (active == null || active == 0) {
            throw new ResponseStatusException(HttpStatus.GONE, "Sesi ujian sudah ditutup.");
        }
    }

    private void ensureNotSubmitted(Attempt attempt) {
        if (attempt.submittedAt() != null || attempt.violated()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ujian ini sudah selesai.");
        }
    }

    private boolean isExpired(Attempt attempt) {
        return System.currentTimeMillis() >= expiresAtEpochMs(attempt);
    }

    private long expiresAtEpochMs(Attempt attempt) {
        return attempt.startedAt().getTime() + attempt.durationMinutes() * 60_000L;
    }

    private void markExpired(long sessionId, long studentId, Attempt attempt) {
        Timestamp deadline = new Timestamp(expiresAtEpochMs(attempt));
        jdbcTemplate.update("""
                UPDATE exam_participants SET submitted_at = ?
                WHERE session_id = ? AND student_id = ? AND submitted_at IS NULL
                """, deadline, sessionId, studentId);
    }

    private void expireOverdueSessions(long studentId) {
        jdbcTemplate.update("""
                UPDATE exam_participants p
                JOIN exam_sessions s ON s.id = p.session_id
                SET p.submitted_at = DATE_ADD(p.started_at, INTERVAL s.duration_minutes MINUTE)
                WHERE p.student_id = ? AND p.submitted_at IS NULL
                  AND CURRENT_TIMESTAMP >= DATE_ADD(p.started_at, INTERVAL s.duration_minutes MINUTE)
                """, studentId);
    }

    private void saveAnswers(long sessionId, long studentId, List<SubmitAnswerRequest.Answer> answers) {
        if (answers.isEmpty()) {
            return;
        }
        List<Object[]> rows = new ArrayList<>();
        for (SubmitAnswerRequest.Answer answer : answers) {
            rows.add(new Object[] { sessionId, studentId, answer.questionId(), answer.answer() });
        }
        jdbcTemplate.batchUpdate("""
                INSERT INTO exam_answers (session_id, student_id, question_id, answer)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE answer = VALUES(answer), submitted_at = CURRENT_TIMESTAMP
                """, rows);
    }

    private record Attempt(Timestamp startedAt, Timestamp submittedAt, int durationMinutes,
            String sessionStatus, boolean violated) {
    }
}
