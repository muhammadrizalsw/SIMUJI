CREATE TABLE IF NOT EXISTS questions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    course VARCHAR(120) NOT NULL,
    title VARCHAR(180) NOT NULL,
    prompt TEXT NOT NULL,
    option_a TEXT NOT NULL,
    option_b TEXT NOT NULL,
    option_c TEXT NOT NULL,
    option_d TEXT NOT NULL,
    correct_answer CHAR(1) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_questions_course_title (course, title)
);

INSERT IGNORE INTO questions (course, title, prompt, option_a, option_b, option_c, option_d, correct_answer)
VALUES
    ('IF204 - Pemrograman Berorientasi Objek', 'Konsep enkapsulasi',
     'Apa tujuan utama dari konsep enkapsulasi dalam pemrograman berorientasi objek?',
     'Mewariskan properti dari kelas lain', 'Menyembunyikan detail implementasi dan melindungi data',
     'Mengubah banyak bentuk metode yang sama', 'Mempercepat proses kompilasi', 'B'),
    ('IF204 - Pemrograman Berorientasi Objek', 'Pewarisan kelas',
     'Kata kunci apa yang digunakan Java untuk mewarisi sebuah kelas?',
     'implements', 'extends', 'inherits', 'instanceof', 'B'),
    ('IF202 - Basis Data', 'Kunci utama',
     'Apa fungsi utama primary key pada sebuah tabel?',
     'Menghubungkan database ke server', 'Mengurutkan semua kolom',
     'Mengidentifikasi setiap baris secara unik', 'Menyimpan kata sandi', 'C');

CREATE TABLE IF NOT EXISTS exam_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(180) NOT NULL,
    course VARCHAR(120) NOT NULL,
    question_id BIGINT NOT NULL,
    token CHAR(6) NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_exam_sessions_question FOREIGN KEY (question_id) REFERENCES questions (id)
);
