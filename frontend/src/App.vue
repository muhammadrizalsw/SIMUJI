<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'

const letters = ['A', 'B', 'C', 'D']
const MAX_VIOLATIONS = 3

const page = ref('home')
const role = ref('mahasiswa')
const loginName = ref('')
const displayName = ref('')
const password = ref('')
const loginError = ref('')
const authMode = ref('login')
const authBusy = ref(false)
const currentUser = ref(null)
const tokenEntry = ref('')
const tokenError = ref('')
const joinedSessions = ref([])
const activeExam = ref(null)
const examQuestions = ref([])
const examAnswers = ref({})
const currentQuestionIndex = ref(0)
const currentQuestion = computed(() => examQuestions.value[currentQuestionIndex.value] ?? null)
const flaggedQuestions = ref([])
const submitted = ref(false)
const submitting = ref(false)
const remainingSeconds = ref(0)
const violationCount = ref(0)
const violationModal = ref(0)
const submitModal = ref(false)
const examLocked = ref(false)
const examResult = ref(null)
const fullscreenEnforced = ref(false)
const adminTab = ref('monitor')
const questions = ref([])
const questionError = ref('')
const questionMessage = ref('')
const questionLoading = ref(false)
const questionSaving = ref(false)
const questionEditingId = ref(null)
const questionForm = ref(emptyQuestion())
const sessionTitle = ref('')
const sessionCourse = ref('')
const sessionQuestionIds = ref([])
const sessionDurationMinutes = ref(60)
const sessionToken = ref('')
const sessionSaving = ref(false)
const sessions = ref([])
const sessionEditingId = ref(null)
const sessionViolations = ref([])
const violationsForSessionId = ref(null)
const violationsLoading = ref(false)
const monitorStudents = ref([])
const monitorTotal = ref(0)
const monitorLoading = ref(false)
const monitorSessionId = ref(null)
const monitorError = ref('')
let examTimer = null

const formattedRemainingTime = computed(() => {
  const hours = Math.floor(remainingSeconds.value / 3600)
  const minutes = Math.floor((remainingSeconds.value % 3600) / 60)
  const seconds = remainingSeconds.value % 60
  return [hours, minutes, seconds].map((part) => String(part).padStart(2, '0')).join(':')
})

const answeredCount = computed(() => Object.keys(examAnswers.value).length)
const unansweredCount = computed(() => Math.max(0, examQuestions.value.length - answeredCount.value))
const isCurrentFlagged = computed(() => !!currentQuestion.value && flaggedQuestions.value.includes(currentQuestion.value.id))
const activeSession = computed(() => joinedSessions.value.find((exam) => exam.status === 'ACTIVE' && !exam.submitted && !exam.violated) ?? null)
const resultAnswered = computed(() => examResult.value?.answerCount ?? answeredCount.value)
const scoreDisplay = computed(() => examResult.value?.score ?? '—')
const correctDisplay = computed(() => examResult.value?.correctCount ?? scoreDisplay.value)
const weightLabel = computed(() => {
  const total = examQuestions.value.length
  if (!total) return '—'
  const value = 100 / total
  if (Number.isInteger(value)) return String(value)
  return value.toFixed(2).replace(/0+$/, '').replace(/\.$/, '').replace('.', ',')
})
const resultDescription = computed(() => {
  if (examLocked.value) {
    return 'Sesi mencapai 3 dari 3 pelanggaran. Jawabanmu dikirim otomatis. Hubungi dosen jika menurutmu terjadi kesalahan.'
  }
  const title = activeExam.value?.title || 'ini'
  if (examResult.value?.timeExpired) return `Waktu ujian habis. Jawabanmu untuk ujian ${title} telah dikirim otomatis.`
  return `Jawabanmu untuk ujian ${title} telah dikirim.`
})

const monitorSession = computed(() => sessions.value.find((session) => session.id === monitorSessionId.value) ?? sessions.value[0] ?? null)
const tokenSession = computed(() => sessions.value.find((session) => session.token === sessionToken.value) ?? sessions.value[0] ?? null)
const monitorStats = computed(() => {
  const stats = { active: 0, submitted: 0, warned: 0, locked: 0 }
  for (const student of monitorStudents.value) {
    if (student.status === 'LOCKED') stats.locked += 1
    else if (student.status === 'SUBMITTED') stats.submitted += 1
    else {
      stats.active += 1
      if (student.violations >= 2) stats.warned += 1
    }
  }
  return stats
})

const adminOverline = computed(() => ({
  monitor: 'PANEL ADMIN / DOSEN / SESI UJIAN',
  questions: 'PANEL ADMIN / DOSEN / KONTEN UJIAN',
  editor: 'PANEL ADMIN / DOSEN / BANK SOAL',
  sessions: 'PANEL ADMIN / DOSEN / JADWAL UJIAN',
  results: 'PANEL ADMIN / DOSEN / HASIL UJIAN',
}[adminTab.value]))
const adminTitle = computed(() => ({
  monitor: 'Pemantauan ujian',
  questions: 'Bank soal',
  editor: 'Detail soal',
  sessions: 'Sesi & token',
  results: 'Rekap nilai',
}[adminTab.value]))
const adminSubtitle = computed(() => {
  if (adminTab.value === 'monitor') {
    return monitorSession.value ? `${monitorSession.value.title} · ${monitorSession.value.durationMinutes} menit` : 'Belum ada sesi ujian.'
  }
  if (adminTab.value === 'questions') return 'Kelola soal pilihan ganda dan isian singkat sebelum sesi diterbitkan.'
  if (adminTab.value === 'editor') return 'Lengkapi isian soal lalu simpan perubahan.'
  if (adminTab.value === 'sessions') return 'Atur jadwal dan durasi, lalu rilis token enam digit untuk peserta.'
  return `Tinjau hasil ${monitorSession.value?.title || 'ujian'} dan unduh rekap nilai.`
})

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

function pad(value) {
  return String(value).padStart(2, '0')
}

function openLogin(selectedRole = 'mahasiswa') {
  role.value = selectedRole
  authMode.value = 'login'
  loginError.value = ''
  tokenError.value = ''
  page.value = 'login'
}

function setAuthMode(mode) {
  authMode.value = mode
  loginError.value = ''
  tokenError.value = ''
}

async function login() {
  authBusy.value = true
  loginError.value = ''
  tokenError.value = ''
  try {
    const endpoint = authMode.value === 'register' ? '/api/auth/register' : '/api/auth/login'
    const payload = {
      username: loginName.value.trim(),
      password: password.value,
      role: role.value === 'admin' ? 'DOSEN' : 'MAHASISWA',
    }
    if (authMode.value === 'register') payload.displayName = displayName.value.trim()
    const response = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    if (!response.ok) {
      const error = await response.json().catch(() => null)
      const message = error?.detail || error?.message
        || (response.status === 401
          ? 'Username, password, atau peran tidak sesuai.'
          : response.status === 409
            ? 'Username/NIM sudah digunakan.'
            : 'Tidak dapat memproses akun.')
      throw new Error(message)
    }
    currentUser.value = await response.json()
    await enterDashboard()
    if (role.value === 'mahasiswa' && authMode.value === 'login' && tokenEntry.value.trim()) {
      await joinByToken()
    }
  } catch (error) {
    loginError.value = error.message || 'Tidak dapat terhubung ke server.'
  } finally {
    authBusy.value = false
  }
}

async function enterDashboard() {
  loginError.value = ''
  if (currentUser.value.role === 'DOSEN') {
    page.value = 'admin'
    adminTab.value = 'monitor'
    await loadSessions()
    await loadMonitorData()
  } else {
    page.value = 'student'
    await loadStudentSessions()
  }
}

async function restoreLogin() {
  try {
    const response = await fetch('/api/auth/me')
    if (!response.ok) return
    currentUser.value = await response.json()
    await enterDashboard()
  } catch (error) {
    page.value = 'home'
  }
}

async function signOut() {
  try {
    await fetch('/api/auth/logout', { method: 'POST' })
  } finally {
    resetExamState()
    currentUser.value = null
    page.value = 'home'
    loginName.value = ''
    displayName.value = ''
    password.value = ''
    tokenEntry.value = ''
    tokenError.value = ''
    joinedSessions.value = []
  }
}

function errorMessage(response, fallback) {
  return response.json().then((error) => error?.detail || error?.message || fallback).catch(() => fallback)
}

async function loadStudentSessions() {
  try {
    const response = await fetch('/api/student/sessions')
    if (!response.ok) throw new Error(await errorMessage(response, 'Daftar ujian gagal dimuat.'))
    joinedSessions.value = await response.json()
  } catch (error) {
    tokenError.value = error.message
  }
}

function historyState(exam) {
  if (exam.violated) return 'locked'
  if (exam.submitted) return 'done'
  if (exam.status === 'ACTIVE') return 'live'
  return 'closed'
}

function historyLabel(exam) {
  return { locked: 'DIKUNCI', done: 'SELESAI', live: 'AKTIF', closed: 'DITUTUP' }[historyState(exam)]
}

async function resumeExam(exam) {
  if (historyState(exam) !== 'live') return
  await openStudentExam(exam)
}

async function joinByToken() {
  tokenError.value = ''
  const token = tokenEntry.value.trim()
  if (!/^\d{6}$/.test(token)) {
    tokenError.value = 'Token harus terdiri dari 6 angka.'
    return
  }
  try {
    if (!await requestExamFullscreen()) return
    const response = await fetch('/api/student/sessions/join', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ token }),
    })
    if (!response.ok) {
      const fallback = response.status === 404
        ? 'Token tidak ditemukan atau sesi sudah ditutup.'
        : 'Token tidak dapat digunakan.'
      throw new Error(await errorMessage(response, fallback))
    }
    const exam = await response.json()
    tokenEntry.value = ''
    tokenError.value = ''
    await loadStudentSessions()
    await openStudentExam(exam)
  } catch (error) {
    tokenError.value = error.message || 'Token tidak dapat digunakan.'
    if (fullscreenEnforced.value && page.value !== 'exam') await leaveExamFullscreen()
  }
}

async function tryWrongToken() {
  tokenError.value = ''
  try {
    const response = await fetch('/api/student/sessions/join', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ token: '000000' }),
    })
    if (response.ok) {
      const exam = await response.json()
      tokenEntry.value = ''
      await loadStudentSessions()
      await openStudentExam(exam)
      return
    }
    const fallback = response.status === 404
      ? 'Token tidak ditemukan atau sesi sudah ditutup.'
      : 'Token tidak dapat digunakan.'
    tokenError.value = await errorMessage(response, fallback)
  } catch (error) {
    tokenError.value = 'Tidak dapat terhubung ke server.'
  }
}

function resetExamState() {
  clearExamTimer()
  activeExam.value = null
  examQuestions.value = []
  examAnswers.value = {}
  currentQuestionIndex.value = 0
  flaggedQuestions.value = []
  submitted.value = false
  submitting.value = false
  examLocked.value = false
  examResult.value = null
  violationCount.value = 0
  violationModal.value = 0
  submitModal.value = false
  remainingSeconds.value = 0
  tokenError.value = ''
}

async function openStudentExam(exam) {
  tokenError.value = ''
  try {
    if (!await requestExamFullscreen()) return
    const response = await fetch(`/api/student/sessions/${exam.id}/questions`)
    if (!response.ok) throw new Error(await errorMessage(response, 'Soal ujian gagal dimuat.'))
    const loadedQuestions = await response.json()
    resetExamState()
    examQuestions.value = loadedQuestions
    activeExam.value = exam
    examAnswers.value = Object.fromEntries(
      loadedQuestions.filter((question) => question.selectedAnswer).map((question) => [question.id, question.selectedAnswer]),
    )
    page.value = 'exam'
    startExamTimer(Number(exam.expiresAtEpochMs))
  } catch (error) {
    tokenError.value = error.message || 'Soal ujian gagal dimuat.'
    if (fullscreenEnforced.value && page.value !== 'exam') await leaveExamFullscreen()
  }
}

function openSubmitModal() {
  if (!activeExam.value || submitted.value || submitting.value) return
  submitModal.value = true
}

async function confirmSubmit() {
  submitModal.value = false
  await submitExam(false)
}

async function submitExam(timeExpired = false) {
  if (!activeExam.value || submitted.value || submitting.value) return
  submitModal.value = false
  submitting.value = true
  tokenError.value = ''
  const answers = Object.entries(examAnswers.value).map(([questionId, answer]) => ({
    questionId: Number(questionId),
    answer,
  }))
  try {
    const response = await fetch(`/api/student/sessions/${activeExam.value.id}/submit`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ answers }),
    })
    if (!response.ok) throw new Error(await errorMessage(response, 'Jawaban gagal dikirim.'))
    const result = await response.json()
    examResult.value = { ...result, timeExpired: Boolean(result.timeExpired || timeExpired) }
    examLocked.value = false
    submitted.value = true
    clearExamTimer()
    await leaveExamFullscreen()
    loadStudentSessions()
  } catch (error) {
    tokenError.value = error.message || 'Jawaban gagal dikirim.'
  } finally {
    submitting.value = false
  }
}

function backToStudentHome() {
  if (!submitted.value) return
  resetExamState()
  page.value = 'student'
  loadStudentSessions()
}

function requestExamFullscreen() {
  if (document.fullscreenElement) {
    fullscreenEnforced.value = true
    return Promise.resolve(true)
  }
  if (!document.fullscreenEnabled || !document.documentElement.requestFullscreen) {
    tokenError.value = 'Browser ini tidak mendukung mode layar penuh yang diwajibkan untuk ujian.'
    return Promise.resolve(false)
  }
  return document.documentElement.requestFullscreen()
    .then(() => {
      fullscreenEnforced.value = true
      return true
    })
    .catch(() => {
      tokenError.value = 'Izinkan mode layar penuh untuk memulai ujian.'
      return false
    })
}

async function leaveExamFullscreen() {
  fullscreenEnforced.value = false
  if (document.fullscreenElement && document.exitFullscreen) {
    try {
      await document.exitFullscreen()
    } catch (error) {
      tokenError.value = 'Mode layar penuh tidak dapat ditutup secara otomatis.'
    }
  }
}

function startExamTimer(expiresAtEpochMs) {
  clearExamTimer()
  const expiresAt = Number.isFinite(expiresAtEpochMs) && expiresAtEpochMs > 0
    ? expiresAtEpochMs
    : Date.now() + (activeExam.value?.durationMinutes || 60) * 60_000
  const updateTimer = () => {
    remainingSeconds.value = Math.max(0, Math.ceil((expiresAt - Date.now()) / 1000))
    if (remainingSeconds.value === 0) {
      clearExamTimer()
      submitExam(true)
    }
  }
  examTimer = window.setInterval(updateTimer, 1000)
  updateTimer()
}

function clearExamTimer() {
  if (examTimer !== null) {
    window.clearInterval(examTimer)
    examTimer = null
  }
}

async function handleViolation(type) {
  if (page.value !== 'exam' || submitted.value || !activeExam.value || violationModal.value) return
  violationCount.value += 1
  if (violationCount.value >= MAX_VIOLATIONS) {
    await lockExam(type)
    return
  }
  violationModal.value = violationCount.value
}

async function acknowledgeViolation() {
  violationModal.value = 0
  if (submitted.value || page.value !== 'exam') return
  await requestExamFullscreen()
}

async function lockExam(type) {
  clearExamTimer()
  violationModal.value = 0
  submitting.value = true
  fullscreenEnforced.value = false
  let result = null
  try {
    const response = await fetch(`/api/student/sessions/${activeExam.value.id}/violations`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ type }),
      keepalive: true,
    })
    if (!response.ok) throw new Error(await errorMessage(response, 'Pelanggaran gagal dicatat oleh server.'))
    result = await response.json()
  } catch (error) {
    tokenError.value = error.message || 'Pelanggaran gagal dicatat. Hubungi dosen/pengawas.'
  } finally {
    submitting.value = false
    examLocked.value = true
    examResult.value = result ? { ...result, timeExpired: false } : null
    submitted.value = true
  }
  await leaveExamFullscreen()
  loadStudentSessions()
}

function handleVisibilityChange() {
  if (document.hidden) handleViolation('TAB_HIDDEN')
}

function handleFullscreenChange() {
  if (fullscreenEnforced.value && !document.fullscreenElement) {
    handleViolation('FULLSCREEN_EXIT')
  }
}

function selectQuestion(index) {
  if (index >= 0 && index < examQuestions.value.length) currentQuestionIndex.value = index
}

function toggleFlag() {
  const question = currentQuestion.value
  if (!question) return
  flaggedQuestions.value = flaggedQuestions.value.includes(question.id)
    ? flaggedQuestions.value.filter((id) => id !== question.id)
    : [...flaggedQuestions.value, question.id]
}

function selectAnswer(letter) {
  if (currentQuestion.value) {
    const questionId = currentQuestion.value.id
    examAnswers.value = { ...examAnswers.value, [questionId]: letter }
    saveExamAnswer(questionId, letter)
  }
}

async function saveExamAnswer(questionId, answer) {
  try {
    const response = await fetch(`/api/student/sessions/${activeExam.value.id}/answers/${questionId}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ answer }),
    })
    if (!response.ok) throw new Error(await errorMessage(response, 'Jawaban belum tersimpan di server.'))
    const result = await response.json()
    if (result.status === 'expired') {
      remainingSeconds.value = 0
      submitExam(true)
    }
  } catch (error) {
    if (!submitted.value) tokenError.value = error.message || 'Jawaban belum tersimpan di server.'
  }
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
  questionSaving.value = true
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
  } finally {
    questionSaving.value = false
  }
}

async function deleteQuestion(question) {
  if (!window.confirm(`Hapus soal "${question.title}"?`)) return false
  questionError.value = ''
  questionMessage.value = ''
  try {
    const response = await fetch(`/api/questions/${question.id}`, { method: 'DELETE' })
    if (!response.ok) throw new Error('Soal gagal dihapus.')
    questions.value = questions.value.filter((item) => item.id !== question.id)
    questionMessage.value = 'Soal berhasil dihapus.'
    return true
  } catch (error) {
    questionError.value = error.message || 'Soal gagal dihapus.'
    return false
  }
}

async function deleteEditingQuestion() {
  const question = questions.value.find((item) => item.id === questionEditingId.value)
  if (!question) return
  if (await deleteQuestion(question)) adminTab.value = 'questions'
}

async function loadSessions() {
  try {
    const response = await fetch('/api/sessions')
    if (!response.ok) throw new Error('Daftar sesi gagal dimuat.')
    sessions.value = await response.json()
    sessionToken.value = sessions.value[0]?.token ?? ''
  } catch (error) {
    questionError.value = error.message || 'Daftar sesi gagal dimuat.'
  }
}

function resetSessionForm() {
  sessionEditingId.value = null
  sessionTitle.value = ''
  sessionCourse.value = ''
  sessionQuestionIds.value = []
  sessionDurationMinutes.value = 60
}

async function saveSession() {
  questionError.value = ''
  questionMessage.value = ''
  sessionSaving.value = true
  try {
    if (sessionQuestionIds.value.length === 0) {
      throw new Error('Pilih minimal satu soal untuk sesi ujian.')
    }
    const editing = sessionEditingId.value !== null
    const response = await fetch(editing ? `/api/sessions/${sessionEditingId.value}` : '/api/sessions', {
      method: editing ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        title: sessionTitle.value,
        course: sessionCourse.value,
        questionIds: sessionQuestionIds.value.map(Number),
        durationMinutes: Number(sessionDurationMinutes.value),
      }),
    })
    if (!response.ok) {
      const error = await response.json().catch(() => null)
      throw new Error(error?.detail || error?.message || 'Sesi gagal disimpan.')
    }
    const savedSession = await response.json()
    const savedToken = savedSession.token
    resetSessionForm()
    await loadSessions()
    if (savedToken) sessionToken.value = savedToken
    questionMessage.value = editing ? 'Sesi berhasil diperbarui.' : 'Sesi dan token berhasil dibuat.'
  } catch (error) {
    questionError.value = error.message || 'Sesi gagal disimpan.'
  } finally {
    sessionSaving.value = false
  }
}

function editSession(session) {
  sessionEditingId.value = session.id
  sessionTitle.value = session.title
  sessionCourse.value = session.course
  sessionQuestionIds.value = (session.questionIds || [session.questionId]).map(Number)
  sessionDurationMinutes.value = session.durationMinutes || 60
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
    if (adminTab.value === 'monitor' || adminTab.value === 'results') loadMonitorData()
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
    if (monitorSessionId.value === sessionId) monitorSessionId.value = sessions.value[0]?.id ?? null
    if (sessions.value.length === 0) sessionToken.value = ''
    if (adminTab.value === 'monitor' || adminTab.value === 'results') loadMonitorData()
  } catch (error) {
    questionError.value = error.message || 'Sesi gagal dihapus.'
  }
}

async function loadSessionViolations(sessionId) {
  violationsForSessionId.value = sessionId
  violationsLoading.value = true
  questionError.value = ''
  try {
    const response = await fetch(`/api/sessions/${sessionId}/violations`)
    if (!response.ok) throw new Error(await errorMessage(response, 'Daftar pelanggaran gagal dimuat.'))
    sessionViolations.value = await response.json()
  } catch (error) {
    questionError.value = error.message || 'Daftar pelanggaran gagal dimuat.'
    sessionViolations.value = []
  } finally {
    violationsLoading.value = false
  }
}

function violationLabel(type) {
  return type === 'TAB_HIDDEN' ? 'Berpindah tab / minimize' : 'Keluar dari fullscreen'
}

async function copySessionToken() {
  try {
    await navigator.clipboard.writeText(sessionToken.value)
    questionError.value = ''
    questionMessage.value = 'Token disalin ke papan klip.'
  } catch (error) {
    questionMessage.value = ''
    questionError.value = 'Token tidak dapat disalin. Salin token secara manual.'
  }
}

async function loadMonitorData() {
  monitorError.value = ''
  if (sessions.value.length === 0) {
    monitorStudents.value = []
    monitorTotal.value = 0
    return
  }
  if (!monitorSessionId.value || !sessions.value.some((session) => session.id === monitorSessionId.value)) {
    monitorSessionId.value = sessions.value[0].id
  }
  monitorLoading.value = true
  try {
    const response = await fetch(`/api/sessions/${monitorSessionId.value}/participants`)
    if (!response.ok) throw new Error('unavailable')
    const data = await response.json()
    monitorStudents.value = Array.isArray(data.students) ? data.students : []
    monitorTotal.value = Number(data.totalQuestions) || sessions.value.find((session) => session.id === monitorSessionId.value)?.questionCount || 0
  } catch (error) {
    monitorStudents.value = []
    monitorTotal.value = 0
    monitorError.value = 'Data peserta belum tersedia dari server.'
  } finally {
    monitorLoading.value = false
  }
}

function participantStatus(student) {
  if (student.status === 'LOCKED') return { label: 'Terkunci', cls: 'pill-red' }
  if (student.status === 'SUBMITTED') return { label: 'Terkirim', cls: 'pill-green' }
  if (student.violations >= 2) return { label: 'Ditandai', cls: 'pill-amber' }
  return { label: 'Berlangsung', cls: 'pill-green' }
}

function violationPillClass(count) {
  if (count >= 3) return 'pill-red'
  if (count >= 2) return 'pill-amber'
  return 'pill-slate'
}

function progressPercent(student) {
  if (!monitorTotal.value) return 0
  return Math.min(100, Math.round((Number(student.answered) || 0) / monitorTotal.value * 100))
}

async function switchTab(tab) {
  adminTab.value = tab
  questionError.value = ''
  questionMessage.value = ''
  if (tab === 'questions') {
    await loadQuestions()
  } else if (tab === 'editor') {
    if (questions.value.length === 0) await loadQuestions()
  } else if (tab === 'sessions') {
    await loadQuestions()
    await loadSessions()
  } else {
    await loadSessions()
    await loadMonitorData()
  }
}

async function exportRekap(kind) {
  if (monitorStudents.value.length === 0) return
  const rows = monitorStudents.value.map((student) => ({
    Nama: student.name,
    NIM: student.nim,
    Terjawab: student.answered,
    'Jumlah Soal': monitorTotal.value,
    Pelanggaran: `${student.violations}/${MAX_VIOLATIONS}`,
    Status: participantStatus(student).label,
  }))
  const headers = Object.keys(rows[0])
  const slug = (monitorSession.value?.title || 'ujian').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '') || 'ujian'
  let blob
  if (kind === 'csv') {
    const escapeCell = (value) => `"${String(value).replace(/"/g, '""')}"`
    const csv = [headers, ...rows.map((row) => headers.map((header) => row[header]))]
      .map((line) => line.map(escapeCell).join(';'))
      .join('\r\n')
    blob = new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' })
  } else {
    const escapeHtml = (value) => String(value).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    const table = `<table><thead><tr>${headers.map((header) => `<th>${escapeHtml(header)}</th>`).join('')}</tr></thead>`
      + `<tbody>${rows.map((row) => `<tr>${headers.map((header) => `<td>${escapeHtml(row[header])}</td>`).join('')}</tr>`).join('')}</tbody></table>`
    blob = new Blob(['\ufeff<html><head><meta charset="utf-8"></head><body>' + table + '</body></html>'], { type: 'application/vnd.ms-excel' })
  }
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `rekap-${slug}.${kind === 'csv' ? 'csv' : 'xls'}`
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

onMounted(() => {
  document.addEventListener('visibilitychange', handleVisibilityChange)
  document.addEventListener('fullscreenchange', handleFullscreenChange)
  restoreLogin()
})

onUnmounted(() => {
  document.removeEventListener('visibilitychange', handleVisibilityChange)
  document.removeEventListener('fullscreenchange', handleFullscreenChange)
  clearExamTimer()
})
</script>

<template>
  <div class="app">
    <!-- ============ HOME ============ -->
    <div v-if="page === 'home'" class="home">
      <header class="home-nav">
        <a class="brand" href="" @click.prevent="page = 'home'">
          <img class="brand-mark" src="/logo-mark.png" alt="" />
          <span>SIMUJI</span>
        </a>
        <div class="home-nav-actions">
          <button class="btn btn-white" type="button" @click="openLogin('mahasiswa')">Masuk Mahasiswa</button>
          <button class="btn btn-nav-green" type="button" @click="openLogin('admin')">Masuk Dosen</button>
        </div>
      </header>

      <section class="home-hero">
        <div class="home-copy">
          <span class="overline overline-on-dark">PORTAL UJIAN KAMPUS</span>
          <h1>Ujian kampus,<br />satu portal.</h1>
          <p>Ikuti ujian berbasis komputer, atau kelola soal dan sesi ujian dalam satu tempat.</p>
        </div>
        <aside class="home-activity">
          <span class="activity-title">AKTIVITAS DI SIMUJI</span>
          <div><i>01</i><span>Ujian berbasis token</span></div>
          <div><i>02</i><span>Pengelolaan sesi</span></div>
          <div><i>03</i><span>Pemantauan peserta</span></div>
        </aside>
      </section>

      <section class="home-guide">
        <span class="overline">PANDUAN SINGKAT</span>
        <h2>Cara menggunakan SIMUJI</h2>
        <div class="guide-grid">
          <article><span class="guide-num">01</span><h3>Siapkan akses</h3><p>Mahasiswa masuk dengan NIM dan token ujian dari dosen.</p></article>
          <article><span class="guide-num">02</span><h3>Ikuti ujian</h3><p>Kerjakan soal sesuai waktu sesi. Jawaban tersimpan otomatis.</p></article>
          <article><span class="guide-num">03</span><h3>Kelola pelaksanaan</h3><p>Dosen menyiapkan soal, mengatur sesi, dan memantau peserta.</p></article>
        </div>
      </section>
      <footer class="home-footer"><span>SIMUJI</span><span>Portal Ujian Kampus</span></footer>
    </div>

    <!-- ============ LOGIN ============ -->
    <main v-else-if="page === 'login'" class="login-page">
      <section class="login-banner">
        <a class="brand brand-on-dark login-brand" href="#" @click.prevent="page = 'home'">
          <img class="brand-mark" src="/logo-mark.png" alt="" />
          <span>SIMUJI</span>
        </a>
        <div class="login-banner-copy">
          <span class="overline overline-on-dark">PORTAL UJIAN</span>
          <template v-if="role === 'admin'">
            <h1>Kelola ujian.<br />Pantau sesi.</h1>
            <p>Siapkan soal, atur sesi, dan pantau ujian dalam satu tempat.</p>
            <div class="banner-pills"><span>01 Bank soal</span><span>02 Sesi dan token</span><span>03 Pemantauan peserta</span></div>
          </template>
          <template v-else>
            <h1>Ujianmu.<br />Fokusmu.</h1>
            <p>Ruang yang tenang dan aman untuk ujian berbasis komputer.</p>
            <div class="banner-pills"><span>01 Akses aman</span><span>02 Sesi terpantau</span><span>03 Jawaban tersimpan otomatis</span></div>
          </template> 
        </div>
        <span class="banner-caption">{{ role === 'admin' ? 'SIMUJI / ADMIN DAN DOSEN' : '' }}</span>
      </section>

      <section class="login-side">
        <form class="login-card" @submit.prevent="login">
          <span class="overline">{{ role === 'admin' ? (authMode === 'register' ? '02 / PENDAFTARAN PENGELOLA' : '02 / AKSES PENGELOLA') : (authMode === 'register' ? '01 / PENDAFTARAN MAHASISWA' : '') }}</span>
          <h2 v-if="authMode === 'register'">Buat akun baru</h2>
          <h2 v-else-if="role === 'admin'">Masuk Admin / Dosen</h2>
          <h2 v-else>Masuk ke ujian</h2>
          <p class="login-card-sub">
            <template v-if="authMode === 'register'">Daftarkan akun untuk mulai menggunakan SIMUJI.</template>
            <template v-else-if="role === 'admin'">Gunakan akun dosen atau admin untuk masuk ke panel pengelolaan.</template>
            <template v-else>Masuk dan gunakan token enam karakter dari dosen.</template>
          </p>

          <label v-if="authMode === 'register'" class="field">
            <span>Nama lengkap</span>
            <input v-model="displayName" required autocomplete="name" placeholder="Masukkan nama lengkap" />
          </label>
          <label class="field">
            <span>{{ role === 'admin' ? 'Email kampus' : 'Nomor Induk Mahasiswa (NIM)' }}</span>
            <input
              v-model="loginName"
              required
              minlength="3"
              maxlength="120"
              :placeholder="role === 'admin' ? 'Masukkan email kampus' : 'Masukkan NIM'"
              autocomplete="username"
            />
          </label>
          <label class="field">
            <span>Kata sandi</span>
            <input
              v-model="password"
              type="password"
              required
              :minlength="authMode === 'register' ? 8 : undefined"
              maxlength="72"
              :placeholder="authMode === 'register' ? 'Minimal 8 karakter' : 'Masukkan kata sandi'"
              :autocomplete="authMode === 'register' ? 'new-password' : 'current-password'"
            />
          </label>
          <div v-if="loginError" class="form-error" role="alert">{{ loginError }}</div>
          <div v-if="tokenError" class="form-error" role="alert">{{ tokenError }}</div>
          <button class="btn btn-green btn-block login-submit" type="submit" :disabled="authBusy">
            {{ authBusy ? 'Mohon tunggu…' : authMode === 'register' ? 'Buat akun →' : role === 'admin' ? 'Masuk sebagai Admin / Dosen' : 'Masuk →' }}
          </button>
          <p class="login-toggle">
            <template v-if="authMode === 'register'">Sudah punya akun? <button type="button" @click="setAuthMode('login')">Masuk</button></template>
            <template v-else>Belum punya akun? <button type="button" @click="setAuthMode('register')">Daftar sekarang</button></template>
          </p>
        </form>
        <button class="btn btn-outline login-home" type="button" @click="page = 'home'">‹ Beranda</button>
      </section>
    </main>

    <!-- ============ PORTAL (student + admin) ============ -->
    <div v-else-if="page === 'student' || page === 'admin'" class="portal">
      <header class="portal-bar">
        <a class="brand" href="#" @click.prevent="page = 'home'">
          <img class="brand-mark" src="/logo-mark.png" alt="" />
          <span>SIMUJI</span>
        </a>
        <div class="portal-actions">
          <span v-if="page === 'student'" class="chip-current">Beranda</span>
          <button class="btn btn-outline btn-sm" type="button" @click="page = 'home'">‹ Beranda</button>
          <button class="btn-ghost" type="button" @click="signOut">Keluar</button>
        </div>
      </header>

      <nav v-if="page === 'admin'" class="tabbar" aria-label="Menu admin">
        <button type="button" :class="['tab-pill', { active: adminTab === 'monitor' }]" @click="switchTab('monitor')">Pantau</button>
        <button type="button" :class="['tab-pill', { active: adminTab === 'questions' || adminTab === 'editor' }]" @click="switchTab('questions')">Bank soal</button>
        <button type="button" :class="['tab-pill', { active: adminTab === 'sessions' }]" @click="switchTab('sessions')">Sesi &amp; token</button>
        <button type="button" :class="['tab-pill', { active: adminTab === 'results' }]" @click="switchTab('results')">Rekap</button>
      </nav>

      <!-- ===== Student dashboard ===== -->
      <main v-if="page === 'student'" class="student-page">
        <div class="page-head">
          <h1>Beranda ujian</h1>
          <p>Lihat ujian aktif dan riwayat ujianmu.</p>
        </div>

        <div class="student-grid">
          <section class="active-card">
            <template v-if="activeSession">
              <div class="active-meta">
                <span class="pill pill-live"><i></i> Ujian aktif</span>
                <span class="active-info">{{ activeSession.durationMinutes }} menit<template v-if="activeSession.questionCount"> · {{ activeSession.questionCount }} soal</template></span>
              </div>
              <h2>{{ activeSession.title }}</h2>
            </template>
            <template v-else>
              <h2>Masukkan token ujian</h2>
            </template>
            <form class="active-token-row" @submit.prevent="joinByToken">
              <input v-model="tokenEntry" class="active-token-input" inputmode="numeric" maxlength="6" placeholder="Masukkan token 6 digit" aria-label="Token ujian" autocomplete="off" />
              <button class="btn btn-white" type="submit">Mulai ujian →</button>
            </form>
            <p v-if="tokenError" class="form-error" role="alert">{{ tokenError }}</p>
          </section>

          <aside class="integrity-card">
            <span class="overline">INTEGRITAS UJIAN</span>
            <h3>Sebelum mulai</h3>
            <p>Tetap di tab ujian. Perpindahan tab atau aplikasi dan tindakan mengecilkan jendela dipantau.</p>
            <div class="amber-note"><b>!</b><span>Pada 3 pelanggaran, ujian dikunci dan dikirim.</span></div>
          </aside>
        </div>

        <h2 class="section-title">Riwayat ujian</h2>
        <div v-if="joinedSessions.length" class="history-grid">
          <button
            v-for="exam in joinedSessions"
            :key="exam.id"
            type="button"
            :class="['history-card', `history-${historyState(exam)}`]"
            @click="resumeExam(exam)"
          >
            <span class="overline">{{ historyLabel(exam) }}</span>
            <b>{{ exam.title }}</b>
            <small>{{ exam.course }} · {{ exam.durationMinutes }} menit</small>
          </button>
        </div>
        <p v-else class="empty-state">Belum ada ujian. Masukkan token dari dosen untuk bergabung.</p>
      </main>

      <!-- ===== Admin ===== -->
      <main v-else :class="['admin-page', { 'admin-narrow': adminTab !== 'monitor' }]">
        <div class="page-head">
          <span class="overline">{{ adminOverline }}</span>
          <h1>{{ adminTitle }}</h1>
          <p>{{ adminSubtitle }}</p>
        </div>

        <div v-if="questionError" class="notice notice-error" role="alert">{{ questionError }}</div>
        <div v-if="questionMessage" class="notice notice-success" role="status">{{ questionMessage }}</div>

        <!-- Pantau -->
        <template v-if="adminTab === 'monitor'">
          <div v-if="sessions.length > 1" class="monitor-filter">
            <label for="monitor-session">Sesi</label>
            <select id="monitor-session" v-model="monitorSessionId" @change="loadMonitorData">
              <option v-for="session in sessions" :key="session.id" :value="session.id">{{ session.title }}</option>
            </select>
          </div>
          <div class="stat-grid">
            <article class="stat-card tone-green"><span>AKTIF</span><b>{{ monitorStats.active }}</b></article>
            <article class="stat-card tone-green"><span>TERKIRIM</span><b>{{ monitorStats.submitted }}</b></article>
            <article class="stat-card tone-amber"><span>PERINGATAN</span><b>{{ monitorStats.warned }}</b></article>
            <article class="stat-card tone-red"><span>TERKUNCI</span><b>{{ monitorStats.locked }}</b></article>
          </div>
          <section class="panel monitor-panel">
            <div class="panel-head">
              <h2>Sesi mahasiswa</h2>   
            </div>
            <div class="monitor-cols table-head">
              <span>MAHASISWA / NIM</span><span>PROGRES</span><span>PELANGGARAN</span><span>STATUS / TINDAKAN</span>
            </div>
            <div v-if="monitorLoading" class="empty-state">Memuat data peserta…</div>
            <p v-else-if="monitorError" class="monitor-note">{{ monitorError }}</p>
            <p v-else-if="monitorStudents.length === 0" class="empty-state">Belum ada peserta untuk sesi ini.</p>
            <template v-else>
              <div v-for="student in monitorStudents" :key="`${student.nim}-${student.name}`" class="monitor-cols monitor-row">
                <div class="monitor-student"><b>{{ student.name }}</b><span>NIM {{ student.nim }}</span></div>
                <div class="monitor-progress"><span>{{ student.answered }} / {{ monitorTotal }} terjawab</span><div class="bar"><i :style="{ width: `${progressPercent(student)}%` }"></i></div></div>
                <div><span class="pill" :class="violationPillClass(student.violations)">{{ student.violations }} / 3</span></div>
                <div><span class="pill" :class="participantStatus(student).cls">{{ participantStatus(student).label }}</span></div>
              </div>
            </template>
          </section>
        </template>

        <!-- Bank soal -->
        <section v-else-if="adminTab === 'questions'" class="panel">
          <div class="panel-head">
            <div>
              <h2>{{ questions.length ? `Soal ${questions[0].course}` : 'Daftar soal' }}</h2>
              <p class="panel-sub">Pilih soal untuk melihat, mengubah, atau menghapusnya.</p>
            </div>
            <button class="btn btn-green btn-sm" type="button" @click="openQuestionEditor()">+ Tambah</button>
          </div>
          <div v-if="questionLoading" class="empty-state">Memuat bank soal…</div>
          <p v-else-if="questions.length === 0" class="empty-state">Belum ada soal. Klik “+ Tambah” untuk membuat soal pertama.</p>
          <div v-else class="question-rows">
            <article v-for="question in questions" :key="question.id" class="question-item">
              <div class="question-item-copy"><b>{{ question.title }}</b><span>Pilihan ganda</span></div>
              <button class="btn btn-outline btn-sm" type="button" @click="openQuestionEditor(question)">Lihat / ubah</button>
            </article>
          </div>
        </section>

        <!-- Editor soal -->
        <form v-else-if="adminTab === 'editor'" class="panel editor-panel" @submit.prevent="saveQuestion">
          <label class="field">
            <span>Judul soal</span>
            <input v-model="questionForm.title" required placeholder="Contoh: Konsep enkapsulasi" />
          </label>
          <label class="field">
            <span>Mata kuliah</span>
            <input v-model="questionForm.course" required placeholder="Contoh: IF204 · Pemrograman Berorientasi Objek" />
          </label>
          <label class="field">
            <span>Pertanyaan</span>
            <textarea v-model="questionForm.prompt" required rows="3" placeholder="Tuliskan pertanyaan"></textarea>
          </label>
          <div class="field">
            <span class="field-label">Jenis soal</span>
            <div class="chip-row">
              <span class="type-chip active">Pilihan ganda</span>
              <span class="type-chip muted">Isian singkat</span>
            </div>
          </div>
          <div class="field">
            <span class="field-label green-label">Pilihan ganda</span>
            <div class="option-grid">
              <label v-for="letter in letters" :key="letter" class="option-field">
                <span>{{ letter }}</span>
                <input v-model="questionForm[`option${letter}`]" required :placeholder="`Isi pilihan ${letter}`" />
              </label>
            </div>
          </div>
          <label class="field">
            <span>Kunci jawaban</span>
            <select v-model="questionForm.correctAnswer">
              <option v-for="letter in letters" :key="letter" :value="letter">{{ letter }} · {{ questionForm[`option${letter}`] || `Pilihan ${letter}` }}</option>
            </select>
          </label>
          <div class="form-actions">
            <button class="btn btn-green" type="submit" :disabled="questionSaving">{{ questionSaving ? 'Menyimpan…' : 'Simpan soal' }}</button>
            <button v-if="questionEditingId !== null" class="btn btn-danger-soft" type="button" @click="deleteEditingQuestion">Hapus soal</button>
            <button class="btn btn-outline" type="button" @click="switchTab('questions')">Batal</button>
          </div>
        </form>

        <!-- Sesi & token -->
        <template v-else-if="adminTab === 'sessions'">
          <div class="session-grid">
            <form class="panel session-form" @submit.prevent="saveSession">
              <h2>Jadwal ujian</h2>
              <label class="field">
                <span>Nama sesi</span>
                <input v-model="sessionTitle" required placeholder="Contoh: Ujian Tengah Semester" />
              </label>
              <label class="field">
                <span>Mata kuliah</span>
                <input v-model="sessionCourse" required placeholder="Contoh: Pemrograman Berorientasi Objek" />
              </label>
              <div class="field">
                <span class="field-label">Durasi dalam menit</span>
                <div class="chip-row">
                  <button type="button" :class="['type-chip', { active: Number(sessionDurationMinutes) === 45 }]" @click="sessionDurationMinutes = 45">45 menit</button>
                  <button type="button" :class="['type-chip', { active: Number(sessionDurationMinutes) === 60 }]" @click="sessionDurationMinutes = 60">60 menit</button>
                </div>
                <input v-model.number="sessionDurationMinutes" class="duration-input" type="number" min="1" max="300" required aria-label="Durasi ujian dalam menit" />
              </div>
              <fieldset class="question-picker">
                <legend class="field-label">Pilih soal ({{ sessionQuestionIds.length }} dipilih)</legend>
                <label v-for="question in questions" :key="question.id" class="pick-row">
                  <input v-model="sessionQuestionIds" type="checkbox" :value="question.id" />
                  <span><b>{{ question.title }}</b><small>{{ question.course }}</small></span>
                </label>
                <p v-if="questions.length === 0" class="field-hint">Tambahkan soal ke bank soal terlebih dahulu.</p>
              </fieldset>
              <div class="form-actions">
                <button class="btn btn-green btn-grow" type="submit" :disabled="sessionSaving">{{ sessionSaving ? 'Menyimpan…' : sessionEditingId ? 'Simpan perubahan' : 'Simpan jadwal' }}</button>
                <button v-if="sessionEditingId" class="btn btn-outline" type="button" @click="resetSessionForm">Batal edit</button>
              </div>
            </form>

            <aside class="panel token-panel">
              <h2>Token peserta</h2>
              <span class="token-label">Token aktif</span>
              <div class="token-row">
                <strong class="token-value">{{ sessionToken || '— — — — — —' }}</strong>
                <button v-if="sessionToken" class="btn btn-outline btn-sm" type="button" @click="copySessionToken">Salin token</button>
              </div>
              <p class="token-meta">{{ tokenSession ? `${tokenSession.title} · ${tokenSession.durationMinutes} menit` : 'Belum ada sesi terpilih' }}</p>
              <p class="token-note">Token berlaku untuk sesi berstatus aktif dan dibagikan kepada peserta ujian.</p>
              <button class="btn btn-green btn-block" type="button" :disabled="sessionSaving" @click="saveSession">{{ sessionSaving ? 'Menyimpan…' : sessionEditingId ? 'Simpan perubahan' : 'Rilis token' }}</button>
            </aside>
          </div>

          <section class="panel session-list">
            <div class="panel-head">
              <div>
                <h2>Sesi ujian</h2>
                <p class="panel-sub">{{ sessions.length }} sesi tersimpan.</p>
              </div>
              <button class="btn btn-outline btn-sm" type="button" @click="loadSessions">Muat ulang</button>
            </div>
            <p v-if="sessions.length === 0" class="empty-state">Belum ada sesi aktif.</p>
            <article v-for="session in sessions" :key="session.id" class="session-row">
              <div class="session-row-top">
                <div class="session-row-copy">
                  <b>{{ session.title }}</b>
                  <span>{{ session.course }} · {{ session.questionCount }} soal · {{ session.durationMinutes }} menit · Token {{ session.token }}</span>
                  <span class="session-row-titles">{{ session.questionTitle }}</span>
                </div>
                <div class="session-row-side">
                  <span class="pill" :class="session.status === 'ACTIVE' ? 'pill-green' : 'pill-slate'">{{ session.status === 'ACTIVE' ? 'Aktif' : 'Ditutup' }}</span>
                  <div class="session-actions">
                    <button class="link-action" type="button" @click="loadSessionViolations(session.id)">Pelanggaran ({{ session.violationCount }})</button>
                    <button class="link-action" type="button" @click="editSession(session)">Ubah</button>
                    <button class="link-action" type="button" @click="toggleSession(session)">{{ session.status === 'ACTIVE' ? 'Tutup' : 'Aktifkan' }}</button>
                    <button class="link-action danger" type="button" @click="deleteSession(session.id)">Hapus</button>
                  </div>
                </div>
              </div>
              <div v-if="violationsForSessionId === session.id" class="session-violations">
                <b>Catatan pelanggaran</b>
                <span v-if="violationsLoading">Memuat…</span>
                <span v-else-if="sessionViolations.length === 0">Belum ada pelanggaran.</span>
                <div v-else v-for="violation in sessionViolations" :key="violation.id" class="violation-row">
                  <strong>{{ violation.studentName }} ({{ violation.username }})</strong>
                  <span>{{ violationLabel(violation.type) }} · {{ new Date(violation.occurredAt).toLocaleString() }}</span>
                </div>
              </div>
            </article>
          </section>
        </template>

        <!-- Rekap -->
        <template v-else>
          <section class="panel">
            <span class="overline">HASIL PER PESERTA</span>
            <div v-if="monitorLoading" class="empty-state">Memuat rekap…</div>
            <p v-else-if="monitorError" class="monitor-note">{{ monitorError }}</p>
            <p v-else-if="monitorStudents.length === 0" class="empty-state">Belum ada peserta untuk sesi ini.</p>
            <div v-else class="rekap-rows">
              <article v-for="student in monitorStudents" :key="`${student.nim}-${student.name}`" class="rekap-row">
                <div><b>{{ student.name }}</b><span>NIM {{ student.nim }} · {{ participantStatus(student).label }}</span></div>
                <strong>{{ student.answered }}/{{ monitorTotal }}</strong>
              </article>
            </div>
          </section>
          <section class="panel">
            <h2>Ekspor rekap nilai</h2>
            <div class="export-row">
              <button class="btn btn-green" type="button" :disabled="monitorStudents.length === 0" @click="exportRekap('csv')">CSV ↓</button>
              <button class="btn btn-mint" type="button" :disabled="monitorStudents.length === 0" @click="exportRekap('xls')">Excel ↓</button>
            </div>
            <p class="panel-sub">Pilih CSV atau Excel untuk mengunduh rekap nilai.</p>
          </section>
        </template>
      </main>
    </div>

    <!-- ============ EXAM ============ -->
    <main v-else-if="page === 'exam'" class="exam-page">
      <!-- Result screen -->
      <section v-if="submitted" class="result-screen">
        <div :class="['result-card', { locked: examLocked }]">
          <span :class="['result-icon', examLocked ? 'danger' : 'success']">{{ examLocked ? '!' : '✓' }}</span>
          <span :class="['overline', { 'overline-danger': examLocked }]">{{ examLocked ? 'SESI TERKUNCI' : 'PENGIRIMAN SELESAI' }}</span>
          <h1>{{ examLocked ? 'Ujian dikunci dan dikirim' : 'Ujian telah dikirim' }}</h1>
          <p class="result-desc">{{ resultDescription }}</p>
          <div class="score-panel">
            <span class="score-label">NILAI AKHIR / 100</span>
            <strong class="score-value">{{ scoreDisplay }}</strong>
            <div class="score-stats">
              <div><span>Benar</span><b>{{ correctDisplay }}</b></div>
              <div><span>Terjawab</span><b>{{ resultAnswered }}</b></div>
              <div><span>Jumlah soal</span><b>{{ examQuestions.length }}</b></div>
            </div>
            <p v-if="!examLocked">Jawaban dikirim. Nilai dihitung dari bobot setiap soal.</p>
            <p>Bobot per soal: {{ weightLabel }} poin</p>
          </div>
          <button class="btn btn-green btn-block" type="button" @click="backToStudentHome">Kembali ke beranda</button>
        </div>
      </section>

      <!-- Exam room -->
      <template v-else>
        <header class="exam-top">
          <div class="exam-top-title">
            <span class="overline">SIMUJI / UJIAN BERLANGSUNG</span>
            <h1>{{ activeExam?.title }}</h1>
          </div>
          <div class="exam-top-actions">
            <div class="time-box"><span>SISA WAKTU</span><b>{{ formattedRemainingTime }}</b></div>
            <span class="pill pill-red-soft">Pelanggaran: {{ violationCount }}/3</span>
            <button class="btn btn-red" type="button" :disabled="submitting" @click="openSubmitModal">{{ submitting ? 'Mengirim…' : 'Akhiri ujian' }}</button>
          </div>
        </header>

        <div class="exam-body">
          <section class="question-card">
            <div v-if="tokenError" class="form-error" role="alert">{{ tokenError }}</div>
            <template v-if="currentQuestion">
              <div class="question-head">
                <span class="overline">SOAL {{ pad(currentQuestionIndex + 1) }} / {{ pad(examQuestions.length) }}</span>
                <span class="pill pill-green-soft">PILIH SATU</span>
              </div>
              <h2 class="question-title">{{ currentQuestion.prompt }}</h2>
              <div class="answer-list">
                <label v-for="letter in letters" :key="letter" :class="['answer-option', { checked: examAnswers[currentQuestion.id] === letter }]">
                  <input type="radio" :name="`question-${currentQuestion.id}`" :checked="examAnswers[currentQuestion.id] === letter" @change="selectAnswer(letter)" />
                  <span class="radio-ring"></span>
                  <span class="answer-letter">{{ letter }}</span>
                  <span class="answer-text">{{ currentQuestion[`option${letter}`] }}</span>
                </label>
              </div>
              <div class="autosave-note">Jawaban tersimpan otomatis saat dipilih.</div>
              <div class="sim-row">
                <button class="sim-chip" type="button" @click="handleViolation('TAB_HIDDEN')">Simulasi pindah tab / minimalkan</button>
                <button class="sim-chip" type="button" @click="submitExam(true)">Uji waktu habis</button>
              </div>
            </template>
            <p v-else class="empty-state">Soal ujian tidak tersedia.</p>
          </section>

          <aside class="exam-aside">
            <section class="nav-card">
              <div class="nav-head">
                <div>
                  <span class="overline">NAVIGASI</span>
                  <h3>Daftar soal</h3>
                </div>
                <span class="nav-range">{{ pad(1) }}–{{ pad(examQuestions.length) }}</span>
              </div>
              <p class="nav-hint">Pilih nomor untuk membuka soal.</p>
              <div class="legend-row">
                <span class="legend-chip answered">Terjawab</span>
                <span class="legend-chip flagged">Ditandai</span>
                <span class="legend-chip blank">Belum dijawab</span>
              </div>
              <div class="number-grid">
                <button
                  v-for="(question, index) in examQuestions"
                  :key="question.id"
                  type="button"
                  :class="['number-cell', { answered: examAnswers[question.id], flagged: flaggedQuestions.includes(question.id), current: currentQuestionIndex === index }]"
                  @click="selectQuestion(index)"
                >{{ pad(index + 1) }}</button>
              </div>
            </section>
            <div class="monitor-note-box">
              <b><i></i> Pemantauan aktif</b>
              <span>Jangan tutup tab ini sebelum mengirim ujian.</span>
            </div>
          </aside>
        </div>

        <footer class="exam-footer">
          <button class="btn btn-outline" type="button" :disabled="currentQuestionIndex === 0" @click="selectQuestion(currentQuestionIndex - 1)">‹ Sebelumnya</button>
          <button type="button" :class="['btn', 'btn-flag', { active: isCurrentFlagged }]" :disabled="!currentQuestion" @click="toggleFlag">⚑ Ragu-ragu</button>
          <button v-if="currentQuestionIndex < examQuestions.length - 1" class="btn btn-green" type="button" @click="selectQuestion(currentQuestionIndex + 1)">Berikutnya ›</button>
          <button v-else class="btn btn-green" type="button" :disabled="submitting" @click="openSubmitModal">Kirim jawaban ›</button>
        </footer>

        <!-- Violation modal -->
        <div v-if="violationModal" class="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="violation-modal-title">
          <div class="modal-card">
            <span class="modal-icon danger">!</span>
            <span class="overline overline-danger">INTEGRITAS UJIAN</span>
            <h2 id="violation-modal-title">Peringatan pelanggaran ujian!</h2>
            <p>Kamu meninggalkan tab ujian, mengecilkan jendela, atau berpindah aplikasi (pelanggaran ke-{{ violationModal }} dari 3). Pada pelanggaran ketiga, ujian akan dikunci dan dikirim otomatis.</p>
            <button class="btn btn-red btn-block" type="button" @click="acknowledgeViolation">Saya paham, lanjutkan</button>
          </div>
        </div>

        <!-- Submit modal -->
        <div v-if="submitModal" class="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="submit-modal-title">
          <div class="modal-card">
            <span class="modal-icon danger">!</span>
            <span class="overline overline-danger">KONFIRMASI PENGIRIMAN</span>
            <h2 id="submit-modal-title">Akhiri ujian ini?</h2>
            <p>
              Jawabanmu akan dikirim dan tidak bisa diubah setelah ujian diakhiri.<template v-if="unansweredCount > 0"> Masih ada {{ unansweredCount }} soal yang belum dijawab.</template>
            </p>
            <button class="btn btn-red btn-block" type="button" :disabled="submitting" @click="confirmSubmit">Kirim jawaban</button>
            <button class="btn btn-outline btn-block" type="button" :disabled="submitting" @click="submitModal = false">Kembali ke ujian</button>
          </div>
        </div>
      </template>
    </main>
  </div>
</template>
