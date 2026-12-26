package id.simuji.api;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DatabaseInitializer implements ApplicationRunner {

    private static final String DEMO_TEACHER = "dosen@simuji.local";
    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DatabaseInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        ensureColumn("questions", "owner_id", "BIGINT NULL");
        ensureColumn("exam_sessions", "owner_id", "BIGINT NULL");
        ensureColumn("exam_sessions", "duration_minutes", "INT NOT NULL DEFAULT 60");
        ensureColumn("exam_participants", "started_at", "TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP");
        ensureColumn("exam_participants", "submitted_at", "TIMESTAMP NULL");

        jdbcTemplate.update(
                "INSERT IGNORE INTO users (username, display_name, password_hash, role) VALUES (?, ?, ?, 'DOSEN')",
                DEMO_TEACHER, "Dosen Demo", passwordEncoder.encode("Demo123!"));
        long demoTeacherId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = ?", Long.class, DEMO_TEACHER);

        jdbcTemplate.update("UPDATE questions SET owner_id = ? WHERE owner_id IS NULL", demoTeacherId);
        jdbcTemplate.update("""
                UPDATE exam_sessions s
                LEFT JOIN questions q ON q.id = s.question_id
                SET s.owner_id = COALESCE(q.owner_id, ?)
                WHERE s.owner_id IS NULL
                """, demoTeacherId);
        jdbcTemplate.update("""
                INSERT IGNORE INTO exam_session_questions (session_id, question_id, position)
                SELECT id, question_id, 1 FROM exam_sessions
                """);
        migrateAnswerIndexes();
        jdbcTemplate.update("""
                UPDATE exam_participants p
                JOIN (
                    SELECT session_id, student_id, MAX(submitted_at) AS submitted_at
                    FROM exam_answers
                    GROUP BY session_id, student_id
                ) a ON a.session_id = p.session_id AND a.student_id = p.student_id
                SET p.submitted_at = a.submitted_at
                WHERE p.submitted_at IS NULL
                """);

        ensureQuestionIndexes();
        ensureForeignKey("questions", "fk_questions_owner",
                "ALTER TABLE questions ADD CONSTRAINT fk_questions_owner FOREIGN KEY (owner_id) REFERENCES users (id)");
        ensureForeignKey("exam_sessions", "fk_exam_sessions_owner",
                "ALTER TABLE exam_sessions ADD CONSTRAINT fk_exam_sessions_owner FOREIGN KEY (owner_id) REFERENCES users (id)");
        seedDemoQuestions(demoTeacherId);
    }

    private void ensureColumn(String table, String column, String definition) {
        Integer exists = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
                """, Integer.class, table, column);
        if (exists == null || exists == 0) {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    private void ensureQuestionIndexes() {
        if (indexExists("questions", "uq_questions_course_title")) {
            jdbcTemplate.execute("ALTER TABLE questions DROP INDEX uq_questions_course_title");
        }
        if (!indexExists("questions", "uq_questions_owner_course_title")) {
            jdbcTemplate.execute(
                    "ALTER TABLE questions ADD UNIQUE KEY uq_questions_owner_course_title (owner_id, course, title)");
        }
    }

    private boolean indexExists(String table, String index) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?
                """, Integer.class, table, index);
        return count != null && count > 0;
    }

    private void migrateAnswerIndexes() {
        if (!indexExists("exam_answers", "uq_exam_answer_by_question")) {
            jdbcTemplate.execute(
                    "ALTER TABLE exam_answers ADD UNIQUE KEY uq_exam_answer_by_question (session_id, student_id, question_id)");
        }
        if (indexExists("exam_answers", "uq_exam_answer")) {
            Integer columns = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM information_schema.statistics
                    WHERE table_schema = DATABASE() AND table_name = 'exam_answers'
                      AND index_name = 'uq_exam_answer'
                    """, Integer.class);
            if (columns != null && columns == 2) {
                jdbcTemplate.execute("ALTER TABLE exam_answers DROP INDEX uq_exam_answer");
            }
        }
    }

    private void ensureForeignKey(String table, String constraint, String ddl) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE constraint_schema = DATABASE() AND table_name = ? AND constraint_name = ?
                """, Integer.class, table, constraint);
        if (count == null || count == 0) {
            jdbcTemplate.execute(ddl);
        }
    }

    private void seedDemoQuestions(long teacherId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM questions WHERE owner_id = ?", Integer.class, teacherId);
        if (count != null && count > 0) {
            return;
        }
        jdbcTemplate.batchUpdate("""
                INSERT INTO questions
                    (owner_id, course, title, prompt, option_a, option_b, option_c, option_d, correct_answer)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, java.util.List.of(
                new Object[] { teacherId, "IF204 - Pemrograman Berorientasi Objek", "Konsep enkapsulasi",
                        "Apa tujuan utama dari konsep enkapsulasi dalam pemrograman berorientasi objek?",
                        "Mewariskan properti dari kelas lain", "Menyembunyikan detail implementasi dan melindungi data",
                        "Mengubah banyak bentuk metode yang sama", "Mempercepat proses kompilasi", "B" },
                new Object[] { teacherId, "IF204 - Pemrograman Berorientasi Objek", "Pewarisan kelas",
                        "Kata kunci apa yang digunakan Java untuk mewarisi sebuah kelas?",
                        "implements", "extends", "inherits", "instanceof", "B" },
                new Object[] { teacherId, "IF202 - Basis Data", "Kunci utama",
                        "Apa fungsi utama primary key pada sebuah tabel?",
                        "Menghubungkan database ke server", "Mengurutkan semua kolom",
                        "Mengidentifikasi setiap baris secara unik", "Menyimpan kata sandi", "C" }));
    }
}
