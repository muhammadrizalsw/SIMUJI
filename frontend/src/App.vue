<script setup>
import { onMounted, ref } from 'vue'

const page = ref('home')
const role = ref('mahasiswa')
const loginName = ref('')
const password = ref('')
const loginError = ref('')
const selectedAnswer = ref('c')
const submitted = ref(false)
const adminTab = ref('questions')
const questions = ref([])
const questionError = ref('')
const questionMessage = ref('')
const questionLoading = ref(false)
const questionEditingId = ref(null)
const questionForm = ref(emptyQuestion())
const sessionTitle = ref('')
const sessionCourse = ref('')
const sessionQuestionId = ref('')
const sessionToken = ref('')
const sessions = ref([])
const sessionEditingId = ref(null)

function emptyQuestion() {
  return {
    course: '',
    title: '',
    prompt: '',
    optionA: '',
    optionB: '',
    optionC: '',
    optionD: '',
    correctAnswer: 'A',
  }
}

const upcomingExams = [
  { title: 'Pemrograman Berorientasi Objek', code: 'IF204 · Semester 4', date: 'Hari ini', time: '09.00 – 10.30', status: 'Berlangsung' },
  { title: 'Basis Data', code: 'IF202 · Semester 4', date: 'Kamis, 12 Juni', time: '13.00 – 14.30', status: 'Terjadwal' },
]

const students = [
  { name: 'Ayu Lestari', id: '202401001', progress: 100, status: 'Selesai', score: '92' },
  { name: 'Bima Pratama', id: '202401002', progress: 72, status: 'Mengerjakan', score: '—' },
  { name: 'Citra Maharani', id: '202401003', progress: 100, status: 'Selesai', score: '88' },
  { name: 'Daffa Ramadhan', id: '202401004', progress: 0, status: 'Belum mulai', score: '—' },
]

const calendarDays = [
  'Min', 'Sen', 'Sel', 'Rab', 'Kam', 'Jum', 'Sab',
  '', '', '1', '2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12',
  '13', '14', '15', '16', '17', '18', '19', '20', '21', '22', '23', '24',
  '25', '26', '27', '28', '29', '30', '31',
]

function openLogin(selectedRole = 'mahasiswa') {
  role.value = selectedRole
  loginError.value = ''
  page.value = 'login'
}

function login() {
  if (!loginName.value.trim() || !password.value) {
    loginError.value = 'Isi username/NIM dan password untuk melanjutkan.'
    return
  }
  loginError.value = ''
  if (role.value === 'admin') {
    page.value = 'admin'
    adminTab.value = 'questions'
    loadQuestions()
  } else {
    page.value = 'student'
  }
}

function signOut() {
  page.value = 'home'
  loginName.value = ''
  password.value = ''
  submitted.value = false
}

async function loadQuestions() {
  questionLoading.value = true
  questionError.value = ''
  try {
    const response = await fetch('/api/questions')
    if (!response.ok) throw new Error(await response.text())
    questions.value = await response.json()
  } catch (error) {
    questionError.value = 'Bank soal gagal dimuat. Pastikan backend dan MySQL sedang berjalan.'
  } finally {
    questionLoading.value = false
  }
}

function openQuestionEditor(question = null) {
  questionEditingId.value = question?.id ?? null
  questionForm.value = question ? { ...question } : emptyQuestion()
  questionError.value = ''
  questionMessage.value = ''
  adminTab.value = 'editor'
}

async function saveQuestion() {
  questionError.value = ''
  questionMessage.value = ''
  try {
    const editing = questionEditingId.value !== null
    const response = await fetch(editing ? `/api/questions/${questionEditingId.value}` : '/api/questions', {
      method: editing ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(questionForm.value),
    })
    if (!response.ok) {
      const error = await response.json().catch(() => null)
      throw new Error(error?.detail || error?.message || 'Soal gagal disimpan.')
    }
    questionMessage.value = editing ? 'Soal berhasil diperbarui.' : 'Soal berhasil ditambahkan.'
    adminTab.value = 'questions'
    await loadQuestions()
  } catch (error) {
    questionError.value = error.message || 'Soal gagal disimpan.'
  }
}

async function deleteQuestion(question) {
  if (!window.confirm(`Hapus soal "${question.title}"?`)) return
  questionError.value = ''
  questionMessage.value = ''
  try {
    const response = await fetch(`/api/questions/${question.id}`, { method: 'DELETE' })
    if (!response.ok) throw new Error('Soal gagal dihapus.')
    questions.value = questions.value.filter((item) => item.id !== question.id)
    questionMessage.value = 'Soal berhasil dihapus.'
  } catch (error) {
    questionError.value = error.message || 'Soal gagal dihapus.'
  }
}

async function loadSessions() {
  questionError.value = ''
  try {
    const response = await fetch('/api/sessions')
    if (!response.ok) throw new Error('Daftar sesi gagal dimuat.')
    sessions.value = await response.json()
    sessionToken.value = sessions.value[0]?.token ?? ''
  } catch (error) {
    questionError.value = error.message || 'Daftar sesi gagal dimuat.'
  }
}

async function saveSession() {
  questionError.value = ''
  try {
    const editing = sessionEditingId.value !== null
    const response = await fetch(editing ? `/api/sessions/${sessionEditingId.value}` : '/api/sessions', {
      method: editing ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        title: sessionTitle.value,
        course: sessionCourse.value,
        questionId: Number(sessionQuestionId.value),
      }),
    })
    if (!response.ok) {
      const error = await response.json().catch(() => null)
      throw new Error(error?.detail || error?.message || 'Sesi gagal disimpan.')
    }
    const savedSession = await response.json()
    sessionToken.value = savedSession.token
    sessionEditingId.value = null
    sessionTitle.value = ''
    sessionCourse.value = ''
    sessionQuestionId.value = ''
    await loadSessions()
  } catch (error) {
    questionError.value = error.message || 'Sesi gagal disimpan.'
  }
}

function editSession(session) {
  sessionEditingId.value = session.id
  sessionTitle.value = session.title
  sessionCourse.value = session.course
  sessionQuestionId.value = String(session.questionId)
}

async function toggleSession(session) {
  const status = session.status === 'ACTIVE' ? 'CLOSED' : 'ACTIVE'
  try {
    const response = await fetch(`/api/sessions/${session.id}/status`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status }),
    })
    if (!response.ok) throw new Error('Status sesi gagal diperbarui.')
    const updatedSession = await response.json()
    sessions.value = sessions.value.map((item) => item.id === session.id ? updatedSession : item)
  } catch (error) {
    questionError.value = error.message || 'Status sesi gagal diperbarui.'
  }
}

async function deleteSession(sessionId) {
  if (!window.confirm('Hapus sesi ujian ini?')) return
  try {
    const response = await fetch(`/api/sessions/${sessionId}`, { method: 'DELETE' })
    if (!response.ok) throw new Error('Sesi gagal dihapus.')
    sessions.value = sessions.value.filter((session) => session.id !== sessionId)
    if (sessions.value.length === 0) sessionToken.value = ''
  } catch (error) {
    questionError.value = error.message || 'Sesi gagal dihapus.'
  }
}

function openSessions() {
  adminTab.value = 'sessions'
  loadQuestions()
  loadSessions()
}

async function copySessionToken() {
  try {
    await navigator.clipboard.writeText(sessionToken.value)
  } catch (error) {
    questionError.value = 'Token tidak dapat disalin. Salin token secara manual.'
  }
}

onMounted(() => {
  if (page.value === 'admin') loadQuestions()
})
</script>

<template>
  <div class="app">
    <header v-if="page === 'student' || page === 'admin'" class="topbar">
      <a class="brand" href="#" @click.prevent="page = 'home'">
        <span class="brand-symbol">S</span><span>SIMUJI</span>
      </a>
      <div class="topbar-right">
        <span class="topbar-date">Kamis, 10 Desember 2026</span>
        <button class="icon-button" aria-label="Notifikasi">♧<i></i></button>
        <button class="profile-button" @click="signOut">
          <span class="user-avatar">{{ page === 'admin' ? 'AD' : 'MA' }}</span>
          <span>{{ page === 'admin' ? 'Admin Dosen' : 'Maya Anindita' }}</span>
          <span class="chevron">⌄</span>
        </button>
      </div>
    </header>

    <main v-if="page === 'home'" class="public-page">
      <header class="home-nav">
        <a class="brand brand-light" href="#"><span class="brand-symbol">S</span><span>SIMUJI</span></a>
        <div class="home-nav-actions">
          <button class="button button-white" @click="openLogin('mahasiswa')">Masuk Mahasiswa</button>
          <button class="button button-nav-green" @click="openLogin('admin')">Masuk Dosen</button>
        </div>
      </header>
      <section class="home-hero">
        <div class="home-copy">
          <span class="overline light-overline">PORTAL UJIAN KAMPUS</span>
          <h1>Ujian kampus,<br />satu portal.</h1>
          <p>Ikuti ujian berbasis komputer, atau kelola soal dan sesi ujian dalam satu tempat.</p>
        </div>
        <aside class="home-activity">
          <span class="activity-title">AKTIVITAS DI SIMUJI</span>
          <div><span>01</span> Ujian berbasis token</div>
          <div><span>02</span> Pengelolaan sesi</div>
          <div><span>03</span> Pemantauan peserta</div>
        </aside>
      </section>

      <section id="fitur" class="home-guide">
        <span class="overline">PANDUAN SINGKAT</span>
        <h2>Cara menggunakan SIMUJI</h2>
        <div class="guide-grid">
          <article><span>01</span><h3>Siapkan akses</h3><p>Mahasiswa masuk dengan NIM dan token ujian dari dosen.</p></article>
          <article><span>02</span><h3>Ikuti ujian</h3><p>Kerjakan soal sesuai waktu sesi. Jawaban tersimpan otomatis.</p></article>
          <article><span>03</span><h3>Kelola pelaksanaan</h3><p>Dosen menyiapkan soal, mengatur sesi, dan memantau peserta.</p></article>
        </div>
      </section>
      <footer class="public-footer"><span>SIMUJI</span><span>Portal Ujian Kampus</span></footer>
    </main>

    <main v-else-if="page === 'login'" class="login-page">
      <section class="login-banner">
        <a class="brand brand-light" href="#" @click.prevent="page = 'home'"><span class="brand-symbol">S</span><span>SIMUJI</span></a>
        <div class="login-banner-copy">
          <span class="overline light-overline">{{ role === 'admin' ? 'PANEL PENGELOLA UJIAN' : 'PORTAL UJIAN KAMPUS' }}</span>
          <h1 v-if="role === 'admin'">Kelola ujian.<br />Pantau sesi.</h1>
          <h1 v-else>Ujianmu.<br />Fokusmu.</h1>
          <p>{{ role === 'admin' ? 'Siapkan soal dan pantau ujian dalam satu tempat.' : 'Satu langkah lebih dekat menuju hasil terbaik.' }}</p>
        </div>
        <span class="banner-decoration"></span>
        <span class="banner-caption">Sistem Ujian Terintegrasi</span>
      </section>
      <section class="login-side">
        <button class="back-home" @click="page = 'home'">← Kembali ke beranda</button>
        <form class="login-form" @submit.prevent="login">
          <div class="login-form-heading">
            <span class="form-icon">▣</span>
            <span class="overline">SELAMAT DATANG</span>
            <h2>Masuk {{ role === 'admin' ? 'Admin / Dosen' : 'Mahasiswa' }}</h2>
            <p>Masuk menggunakan akun {{ role === 'admin' ? 'dosen atau administrator' : 'mahasiswa' }} Anda.</p>
          </div>
          <label>{{ role === 'admin' ? 'Username / Email' : 'NIM' }}<input v-model="loginName" :placeholder="role === 'admin' ? 'Masukkan username atau email' : 'Masukkan NIM Anda'" autocomplete="username" /></label>
          <label>Password<input v-model="password" type="password" placeholder="Masukkan password" autocomplete="current-password" /></label>
          <div class="password-row"><span></span><a href="mailto:admin@simuji.local">Lupa password?</a></div>
          <div v-if="loginError" class="form-error">{{ loginError }}</div>
          <button class="button button-green full-button" type="submit">Masuk sebagai {{ role === 'admin' ? 'Dosen' : 'Mahasiswa' }} <span>→</span></button>
          <p class="login-demo-note">Mode demo: form ini belum memverifikasi akun.</p>
          <button class="back-home login-back-link" type="button" @click="page = 'home'">← Kembali ke beranda</button>
        </form>
        <div class="login-side-footer">© 2026 SIMUJI. Seluruh hak cipta dilindungi.</div>
      </section>
    </main>

    <main v-else-if="page === 'student'" class="dashboard">
      <aside class="sidebar">
        <span class="sidebar-caption">MENU UTAMA</span>
        <button class="side-link selected"><span>▦</span> Beranda</button>
        <button class="side-link" @click="page = 'exam'"><span>▤</span> Ujian saya</button>
        <button class="side-link"><span>◷</span> Riwayat ujian</button>
        <div class="sidebar-help"><span class="help-icon">?</span><b>Butuh bantuan?</b><p>Hubungi admin jika ada kendala saat ujian.</p><a href="mailto:admin@simuji.local">Hubungi admin →</a></div>
        <button class="side-logout" @click="signOut">↪ Keluar</button>
      </aside>
      <section class="dashboard-content">
        <div class="welcome-row">
          <div><span class="overline">KAMIS, 10 DESEMBER 2026</span><h1>Beranda ujian</h1><p>Selamat datang kembali, Maya. Semoga harimu menyenangkan!</p></div>
          <span class="semester-badge">Semester Gasal 2026/2027</span>
        </div>
        <div class="student-grid">
          <section class="student-main">
            <article class="next-exam">
              <div><span class="next-label">UJIAN BERIKUTNYA</span><span class="live-pill"><i></i> Dimulai sebentar lagi</span></div>
              <h2>Pemrograman Berorientasi Objek</h2>
              <p>IF204 <span>·</span> Semester 4 <span>·</span> Dosen: Budi Santoso, M.Kom.</p>
              <div class="next-bottom"><span>◷ &nbsp; Hari ini, 09.00 – 10.30</span><button class="button button-white" @click="page = 'exam'">Masuk ruang ujian →</button></div>
            </article>
            <div class="subheading"><div><h2>Ujian saya</h2><p>Daftar ujian yang perlu kamu kerjakan.</p></div><button class="view-all">Lihat semua →</button></div>
            <div class="exam-list">
              <article v-for="exam in upcomingExams" :key="exam.code" class="exam-list-item">
                <span class="list-icon">▤</span><div class="list-exam-title"><b>{{ exam.title }}</b><span>{{ exam.code }}</span></div>
                <div class="list-exam-date"><b>{{ exam.date }}</b><span>{{ exam.time }}</span></div>
                <span :class="['status-pill', exam.status === 'Berlangsung' ? 'status-live' : 'status-scheduled']">{{ exam.status }}</span>
              </article>
            </div>
          </section>
          <aside class="student-aside">
            <article class="profile-card"><div class="profile-card-top"><span class="overline">PROFIL MAHASISWA</span><button>•••</button></div><div class="profile-info"><span class="profile-avatar">MA</span><div><b>Maya Anindita</b><span>202401001 · Teknik Informatika</span></div></div><div class="profile-stats"><div><span>Semester</span><b>4</b></div><div><span>IPK</span><b>3.78</b></div><div><span>Status</span><b class="active-text">Aktif</b></div></div></article>
            <article class="calendar-card"><div class="calendar-heading"><div><b>Jadwal ujian</b><span>Desember 2026</span></div><div><button>‹</button><button>›</button></div></div><div class="calendar-grid"><span v-for="(day, index) in calendarDays" :key="index" :class="{ 'calendar-weekday': index < 7, 'calendar-today': day === '10' }">{{ day }}</span></div><div class="calendar-legend"><i></i> Jadwal ujian</div></article>
            <article class="notice-card"><span>✦</span><div><b>Tips sebelum ujian</b><p>Pastikan koneksi internet stabil dan perangkatmu siap.</p></div></article>
          </aside>
        </div>
      </section>
    </main>

    <main v-else-if="page === 'exam'" class="exam-page">
      <header class="exam-topbar">
        <a class="brand brand-light" href="#" @click.prevent="page = 'student'"><span class="brand-symbol">S</span><span>SIMUJI</span></a>
        <div class="exam-top-title"><b>Pemrograman Berorientasi Objek</b><span>IF204 · Ujian Tengah Semester</span></div>
        <div class="timer"><span>◷</span><div><small>SISA WAKTU</small><b>01:24:36</b></div></div>
        <button class="button button-red" @click="submitted = true">Selesaikan ujian</button>
      </header>
      <div v-if="submitted" class="submitted-banner">Jawaban tersimpan. Demo ini tidak mengirim jawaban ke server.<button @click="page = 'student'">Kembali ke beranda</button></div>
      <div class="exam-layout">
        <section class="question-panel">
          <div class="question-meta"><span>SOAL 1 DARI 20</span><span class="question-type">Pilihan ganda</span></div>
          <div class="question-progress"><i></i></div>
          <h1>Apa tujuan utama dari konsep <i>encapsulation</i> dalam pemrograman berorientasi objek?</h1>
          <p class="question-instruction">Pilih satu jawaban yang paling tepat.</p>
          <div class="answer-list">
            <label v-for="(answer, index) in ['Membuat objek dapat mewarisi properti dari kelas lain', 'Menyembunyikan detail implementasi dan melindungi data dalam sebuah objek', 'Mengubah banyak bentuk dari satu metode yang sama', 'Membuat program berjalan dengan proses yang lebih cepat']" :key="answer" :class="['answer-option', { checked: selectedAnswer === String.fromCharCode(97 + index) }]">
              <input v-model="selectedAnswer" type="radio" :value="String.fromCharCode(97 + index)" />
              <span class="answer-letter">{{ String.fromCharCode(65 + index) }}</span><span>{{ answer }}</span><span class="radio-dot"></span>
            </label>
          </div>
          <div class="question-footer"><button class="button button-outline" @click="page = 'student'">← Keluar</button><span>Perubahan tersimpan otomatis</span><button class="button button-green" @click="selectedAnswer = 'b'">Soal berikutnya →</button></div>
        </section>
        <aside class="question-aside">
          <article class="candidate-card"><span class="candidate-avatar">MA</span><div><b>Maya Anindita</b><span>202401001</span></div></article>
          <article class="question-nav-card"><div class="question-nav-title"><b>Navigasi soal</b><span>1/20 terjawab</span></div><div class="question-numbers"><button v-for="number in 20" :key="number" :class="{ current: number === 1, answered: number === 1 }">{{ number }}</button></div><div class="question-legend"><span><i class="legend-current"></i> Sedang dikerjakan</span><span><i class="legend-empty"></i> Belum dijawab</span></div></article>
          <div class="exam-secure">▣ &nbsp; Jangan tutup halaman selama ujian berlangsung.</div>
        </aside>
      </div>
    </main>

    <main v-else class="dashboard admin-dashboard">
      <aside class="sidebar">
        <span class="sidebar-caption">MENU UTAMA</span>
        <button :class="['side-link', { selected: adminTab === 'questions' }]" @click="adminTab = 'questions'; loadQuestions()"><span>▣</span> Bank soal</button>
        <button :class="['side-link', { selected: adminTab === 'editor' }]" @click="openQuestionEditor()"><span>＋</span> Editor soal</button>
        <button :class="['side-link', { selected: adminTab === 'sessions' }]" @click="openSessions"><span>◷</span> Sesi &amp; token</button>
        <button :class="['side-link', { selected: adminTab === 'results' }]" @click="adminTab = 'results'"><span>▤</span> Rekap nilai</button>
        <div class="sidebar-help admin-help"><span class="help-icon">?</span><b>Kelola ujian dengan mudah.</b><p>Pantau sesi dan bantu mahasiswa.</p><a href="#">Pusat bantuan →</a></div>
        <button class="side-logout" @click="signOut">↪ Keluar</button>
      </aside>
      <section class="dashboard-content admin-content">
        <div class="welcome-row">
          <div><span class="overline">PANEL ADMINISTRATOR</span><h1>{{ adminTab === 'questions' ? 'Bank soal' : adminTab === 'editor' ? (questionEditingId ? 'Edit soal' : 'Editor soal') : adminTab === 'sessions' ? 'Sesi & token' : 'Rekap nilai' }}</h1><p>{{ adminTab === 'questions' ? 'Kelola koleksi soal untuk ujian kampus.' : adminTab === 'editor' ? 'Lengkapi informasi soal dan pilihan jawabannya.' : adminTab === 'sessions' ? 'Buat sesi ujian dan bagikan token kepada peserta.' : 'Pantau hasil ujian mahasiswa.' }}</p></div>
          <button v-if="adminTab === 'questions'" class="button button-green" @click="openQuestionEditor()">＋ Tambah soal</button>
        </div>

        <div v-if="questionError" class="notice notice-error" role="alert">{{ questionError }}</div>
        <div v-if="questionMessage" class="notice notice-success" role="status">{{ questionMessage }}</div>

        <section v-if="adminTab === 'questions'" class="admin-table-card">
          <div class="table-heading"><div><h2>Daftar soal</h2><p>{{ questions.length }} soal tersimpan di bank soal.</p></div><button class="button button-outline small-button" @click="loadQuestions">Muat ulang</button></div>
          <div v-if="questionLoading" class="empty-state">Memuat bank soal…</div>
          <div v-else-if="questions.length === 0" class="empty-state">Belum ada soal. Klik “Tambah soal” untuk membuat soal pertama.</div>
          <div v-else class="question-list">
            <article v-for="question in questions" :key="question.id" class="question-row">
              <span class="question-row-icon">▤</span>
              <div class="question-row-copy"><b>{{ question.title }}</b><span>{{ question.course }} · Pilihan ganda</span><p>{{ question.prompt }}</p></div>
              <div class="question-row-actions"><button class="text-action" @click="openQuestionEditor(question)">Ubah</button><button class="text-action danger-action" @click="deleteQuestion(question)">Hapus</button></div>
            </article>
          </div>
        </section>

        <form v-else-if="adminTab === 'editor'" class="editor-card" @submit.prevent="saveQuestion">
          <div class="editor-section"><h2>Informasi soal</h2><label>Mata kuliah<input v-model="questionForm.course" required placeholder="Contoh: IF204 · Pemrograman Berorientasi Objek" /></label><label>Judul soal<input v-model="questionForm.title" required placeholder="Contoh: Konsep enkapsulasi" /></label><label>Pertanyaan<textarea v-model="questionForm.prompt" required rows="3" placeholder="Tuliskan pertanyaan"></textarea></label></div>
          <div class="editor-section"><h2>Pilihan jawaban</h2><label v-for="letter in ['A', 'B', 'C', 'D']" :key="letter" class="option-editor"><span>{{ letter }}</span><input v-model="questionForm[`option${letter}`]" required :placeholder="`Isi pilihan ${letter}`" /></label><label>Jawaban benar<select v-model="questionForm.correctAnswer"><option v-for="letter in ['A', 'B', 'C', 'D']" :key="letter" :value="letter">Pilihan {{ letter }}</option></select></label></div>
          <div class="editor-actions"><button type="button" class="button button-outline" @click="adminTab = 'questions'">Batal</button><button type="submit" class="button button-green">{{ questionEditingId ? 'Simpan perubahan' : 'Simpan soal' }}</button></div>
        </form>

        <section v-else-if="adminTab === 'sessions'" class="session-layout">
          <form class="editor-card session-form" @submit.prevent="saveSession">
            <div class="editor-section"><h2>{{ sessionEditingId ? 'Edit sesi' : 'Jadwalkan sesi' }}</h2><p class="form-description">Buat sesi ujian dan token akses untuk mahasiswa.</p><label>Nama sesi<input v-model="sessionTitle" required placeholder="Contoh: Ujian Tengah Semester" /></label><label>Mata kuliah<input v-model="sessionCourse" required placeholder="Contoh: Pemrograman Berorientasi Objek" /></label><label>Bank soal<select v-model="sessionQuestionId" required><option value="">Pilih bank soal</option><option v-for="question in questions" :key="question.id" :value="String(question.id)">{{ question.title }}</option></select></label><button class="button button-green full-button" type="submit">{{ sessionEditingId ? 'Simpan perubahan' : 'Buat sesi & token' }}</button><button v-if="sessionEditingId" class="button button-outline full-button" type="button" @click="sessionEditingId = null; sessionTitle = ''; sessionCourse = ''; sessionQuestionId = ''">Batal edit</button></div>
          </form>
          <div class="session-side">
            <article class="token-card"><span class="overline">TOKEN SESI TERBARU</span><strong>{{ sessionToken || '— — — — — —' }}</strong><p>{{ sessionToken ? 'Bagikan token ini hanya kepada peserta ujian.' : 'Token akan muncul setelah sesi dibuat.' }}</p><button v-if="sessionToken" class="button button-green full-button" @click="copySessionToken">Salin token</button></article>
            <article class="admin-table-card session-list-card"><div class="table-heading"><div><h2>Sesi ujian</h2><p>{{ sessions.length }} sesi tersimpan.</p></div><button class="button button-outline small-button" @click="loadSessions">Muat ulang</button></div><div v-if="sessions.length === 0" class="empty-state">Belum ada sesi aktif.</div><article v-for="session in sessions" :key="session.id" class="session-row"><div><b>{{ session.title }}</b><span>{{ session.course }} · {{ session.questionTitle }} · Token {{ session.token }}</span><span :class="['status-pill', session.status === 'ACTIVE' ? 'status-live' : 'status-idle']">{{ session.status === 'ACTIVE' ? 'Aktif' : 'Ditutup' }}</span></div><div class="question-row-actions"><button class="text-action" @click="editSession(session)">Ubah</button><button class="text-action" @click="toggleSession(session)">{{ session.status === 'ACTIVE' ? 'Tutup' : 'Aktifkan' }}</button><button class="text-action danger-action" @click="deleteSession(session.id)">Hapus</button></div></article></article>
          </div>
        </section>

        <section v-else class="admin-table-card">
          <div class="table-heading"><div><h2>Rekap ujian</h2><p>Nilai peserta ujian yang sudah dinilai.</p></div><button class="button button-outline small-button">Unduh rekap</button></div>
          <div class="table-scroll"><table><thead><tr><th>MAHASISWA</th><th>MATA KULIAH</th><th>TANGGAL</th><th>NILAI</th><th>STATUS</th></tr></thead><tbody><tr v-for="student in students" :key="student.id"><td><b>{{ student.name }}</b><span>{{ student.id }}</span></td><td>Pemrograman Berorientasi Objek</td><td>10 Des 2026</td><td>{{ student.score }}</td><td><span :class="['status-pill', student.status === 'Selesai' ? 'status-scheduled' : 'status-idle']">{{ student.status === 'Selesai' ? 'Dinilai' : 'Menunggu' }}</span></td></tr></tbody></table></div>
        </section>
      </section>
    </main>
  </div>
</template>
