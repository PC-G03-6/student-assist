<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Lock, LogIn, Mail, Sparkles, UserPlus } from 'lucide-vue-next'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppDropdown from '../components/ui/AppDropdown.vue'
import AppSegmented from '../components/ui/AppSegmented.vue'
import { FACULTY_OPTIONS } from '../constants/uiOptions'
import { useAuthStore } from '../stores/authStore'
import { useScheduleStore } from '../stores/scheduleStore'
import type { FacultyId } from '../types/community'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const scheduleStore = useScheduleStore()

const mode = ref<'login' | 'register'>(
  route.query.mode === 'register' ? 'register' : 'login',
)

watch(
  () => route.query.mode,
  (qMode) => {
    if (qMode === 'register' || qMode === 'login') {
      mode.value = qMode
    }
  },
)

const modeOptions = [
  { value: 'login', label: 'Autentificare' },
  { value: 'register', label: 'Creare cont' },
]

const facultyDropdownOptions = FACULTY_OPTIONS.map((fac) => ({
  value: fac.id,
  label: fac.shortName,
}))

const yearDropdownOptions = [
  { value: 'Anul 1', label: 'Anul 1' },
  { value: 'Anul 2', label: 'Anul 2' },
  { value: 'Anul 3', label: 'Anul 3' },
  { value: 'Master', label: 'Master' },
]

const loginForm = reactive({
  email: '',
  password: '',
})

const registerForm = reactive({
  name: '',
  email: '',
  password: '',
  facultyId: 'fmi' as FacultyId,
  specialization: 'Informatică Română',
  year: 'Anul 1',
  group: '211',
})

const selectedFaculty = computed(
  () => FACULTY_OPTIONS.find((f) => f.id === registerForm.facultyId) ?? FACULTY_OPTIONS[0]!,
)

const availableFmiGroups = computed(() =>
  registerForm.facultyId === 'fmi' ? scheduleStore.groups : [],
)

const errorMsg = ref('')

watch(mode, () => {
  errorMsg.value = ''
})

onMounted(() => {
  void scheduleStore.ensureLoaded()
})

function resolveSafeRedirect(): string {
  const raw = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  if (raw.startsWith('/') && !raw.startsWith('//') && raw !== '/auth') {
    return raw
  }
  return '/profile'
}

function fillDemoAccount() {
  loginForm.email = 'alex.popescu@stud.ubbcluj.ro'
  loginForm.password = 'student123'
  errorMsg.value = ''
}

function selectRegisterGroup(groupId: string, specializationId: string) {
  registerForm.group = groupId
  const spec = scheduleStore.specializations.find((s) => s.id === specializationId)
  if (spec) {
    registerForm.specialization = spec.name
    registerForm.year = spec.degree === 'master' ? 'Master' : `Anul ${spec.year}`
  }
}

async function submitLogin() {
  errorMsg.value = ''
  if (!loginForm.email.trim() || !loginForm.password) {
    errorMsg.value = 'Introdu adresa de email și parola.'
    return
  }
  try {
    await authStore.login({
      email: loginForm.email.trim(),
      password: loginForm.password,
    })
    await router.replace(resolveSafeRedirect())
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : 'Autentificare eșuată.'
  }
}

async function submitRegister() {
  errorMsg.value = ''
  if (!registerForm.name.trim()) {
    errorMsg.value = 'Introdu numele complet.'
    return
  }
  if (!registerForm.email.trim()) {
    errorMsg.value = 'Introdu adresa de email.'
    return
  }
  if (registerForm.password.length < 6) {
    errorMsg.value = 'Parola trebuie să aibă cel puțin 6 caractere.'
    return
  }
  try {
    await authStore.register({
      name: registerForm.name.trim(),
      email: registerForm.email.trim(),
      password: registerForm.password,
      facultyId: registerForm.facultyId,
      specialization: registerForm.specialization.trim() || 'Informatică',
      year: registerForm.year,
      group: registerForm.group.trim() || '211',
    })
    await router.replace(resolveSafeRedirect())
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : 'Nu s-a putut crea contul.'
  }
}
</script>

<template>
  <div class="page">
    <header class="page-header">
      <h1 class="main-title">Cont Student Assist</h1>
      <p class="subtitle">
        Autentifică-te pentru a accesa comunitatea de studenți și recomandările
      </p>
    </header>

    <div class="mode-switch">
      <AppSegmented v-model="mode" :options="modeOptions" full-width />
    </div>

    <!-- LOGIN -->
    <AppCard v-if="mode === 'login'" accent="primary" class="auth-card">
      <form class="auth-form" @submit.prevent="submitLogin">
        <div class="form-field">
          <label class="field-label" for="login-email">Email universitar</label>
          <div class="input-with-icon">
            <Mail :size="15" :stroke-width="2" class="muted-icon" />
            <input
              id="login-email"
              v-model="loginForm.email"
              type="email"
              autocomplete="email"
              class="bare-input"
              placeholder="alex.popescu@stud.ubbcluj.ro"
            />
          </div>
        </div>

        <div class="form-field">
          <label class="field-label" for="login-pass">Parolă</label>
          <div class="input-with-icon">
            <Lock :size="15" :stroke-width="2" class="muted-icon" />
            <input
              id="login-pass"
              v-model="loginForm.password"
              type="password"
              autocomplete="current-password"
              class="bare-input"
              placeholder="Minim 6 caractere"
            />
          </div>
        </div>

        <p v-if="errorMsg" class="form-error">{{ errorMsg }}</p>

        <AppButton variant="primary" type="submit" block :disabled="authStore.isLoading">
          <LogIn :size="15" :stroke-width="2.2" />
          <span>{{ authStore.isLoading ? 'Se autentifică...' : 'Autentifică-te' }}</span>
        </AppButton>
      </form>

      <div class="demo-hint">
        <div class="demo-hint-text">
          <Sparkles :size="14" :stroke-width="2.2" class="demo-icon" />
          <span>Cont demo: <strong>alex.popescu@stud.ubbcluj.ro</strong> / <code>student123</code></span>
        </div>
        <button type="button" class="demo-fill-btn" @click="fillDemoAccount">
          Completează demo
        </button>
      </div>
    </AppCard>

    <!-- REGISTER -->
    <AppCard v-else accent="social" class="auth-card">
      <form class="auth-form" @submit.prevent="submitRegister">
        <div class="form-field">
          <label class="field-label" for="reg-name">Nume complet *</label>
          <input
            id="reg-name"
            v-model="registerForm.name"
            type="text"
            autocomplete="name"
            class="text-input"
            placeholder="ex: Maria Ionescu"
          />
        </div>

        <div class="form-field">
          <label class="field-label" for="reg-email">Email *</label>
          <input
            id="reg-email"
            v-model="registerForm.email"
            type="email"
            autocomplete="email"
            class="text-input"
            placeholder="ex: maria.ionescu@stud.ubbcluj.ro"
          />
        </div>

        <div class="form-field">
          <label class="field-label" for="reg-pass">Parolă (minim 6 caractere) *</label>
          <input
            id="reg-pass"
            v-model="registerForm.password"
            type="password"
            autocomplete="new-password"
            class="text-input"
            placeholder="Minim 6 caractere"
          />
        </div>

        <div class="form-row-2">
          <div class="form-field">
            <label class="field-label" for="reg-fac">Facultate</label>
            <AppDropdown
              id="reg-fac"
              v-model="registerForm.facultyId"
              :options="facultyDropdownOptions"
            />
          </div>

          <div class="form-field">
            <label class="field-label" for="reg-year">An & Grupă</label>
            <div class="inline-pair">
              <AppDropdown
                v-model="registerForm.year"
                :options="yearDropdownOptions"
                aria-label="An"
              />
              <input
                id="reg-year"
                v-model="registerForm.group"
                type="text"
                class="text-input"
                placeholder="Grupă"
              />
            </div>
          </div>
        </div>

        <div v-if="availableFmiGroups.length" class="quick-groups">
          <span class="quick-groups-label">Grupe {{ selectedFaculty.shortName }}:</span>
          <button
            v-for="grp in availableFmiGroups"
            :key="grp.id"
            type="button"
            class="quick-group-pill"
            :class="{ active: registerForm.group === grp.id }"
            @click="selectRegisterGroup(grp.id, grp.specializationId)"
          >
            {{ grp.id }}
          </button>
        </div>

        <div class="form-field">
          <label class="field-label" for="reg-spec">Specializare</label>
          <input
            id="reg-spec"
            v-model="registerForm.specialization"
            type="text"
            class="text-input"
            placeholder="ex: Informatică Română"
          />
        </div>

        <p v-if="errorMsg" class="form-error">{{ errorMsg }}</p>

        <AppButton variant="primary" type="submit" block :disabled="authStore.isLoading">
          <UserPlus :size="15" :stroke-width="2.2" />
          <span>{{ authStore.isLoading ? 'Se creează contul...' : 'Creează cont' }}</span>
        </AppButton>
      </form>
    </AppCard>
  </div>
</template>

<style scoped>
.page {
  max-width: 580px;
  margin: 0 auto;
  padding: 18px 16px;
  padding-bottom: calc(104px + var(--safe-bottom));
}

.page-header {
  margin-bottom: 14px;
}

.main-title {
  font-size: 1.35rem;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--color-text-main);
  line-height: 1.2;
}

.subtitle {
  font-size: 0.8rem;
  color: var(--color-text-muted);
  margin-top: 2px;
  font-weight: 500;
}

.mode-switch {
  margin-bottom: 14px;
}

.auth-card {
  padding: 18px;
}

.auth-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.inline-pair {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
}

.form-field {
  display: flex;
  flex-direction: column;
}

.field-label {
  display: block;
  font-size: 0.76rem;
  font-weight: 700;
  color: var(--color-text-secondary);
  margin-bottom: 5px;
}

.input-with-icon {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 40px;
  padding: 6px 10px;
  border: 1px solid var(--color-border-dark);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
}

.bare-input {
  flex: 1;
  border: none;
  background: none;
  outline: none;
  font-family: inherit;
  font-size: 0.85rem;
  color: var(--color-text-main);
  min-width: 0;
}

.text-input {
  width: 100%;
  min-height: 38px;
  padding: 8px 10px;
  border: 1px solid var(--color-border-dark);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.84rem;
  color: var(--color-text-main);
  background: var(--color-surface);
}

.quick-groups {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.quick-groups-label {
  font-size: 0.73rem;
  color: var(--color-text-muted);
  font-weight: 600;
}

.quick-group-pill {
  border: 1px solid var(--color-border);
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
  border-radius: var(--radius-full);
  min-height: 34px;
  padding: 5px 12px;
  font-size: 0.78rem;
  font-weight: 700;
  cursor: pointer;
  transition: transform 0.12s ease, background-color 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.quick-group-pill:active {
  transform: scale(0.95);
}

.quick-group-pill.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-text-inverse);
}

.form-error {
  font-size: 0.78rem;
  font-weight: 700;
  color: var(--badge-lab-text);
}

.demo-hint {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--color-border-subtle);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.demo-hint-text {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 0.74rem;
  color: var(--color-text-muted);
}

.demo-icon {
  color: var(--badge-social-text);
  flex-shrink: 0;
}

.demo-fill-btn {
  border: 1px solid var(--color-border);
  background: var(--color-surface-hover);
  color: var(--color-text-main);
  border-radius: var(--radius-full);
  min-height: 36px;
  padding: 6px 14px;
  font-size: 0.78rem;
  font-weight: 700;
  cursor: pointer;
  transition: transform 0.12s ease;
}

.demo-fill-btn:active {
  transform: scale(0.96);
}

.muted-icon {
  color: var(--color-text-tertiary);
  flex-shrink: 0;
}

@media (max-width: 600px) {
  .input-with-icon {
    min-height: 44px;
  }

  .bare-input,
  .text-input {
    font-size: 16px;
  }

  .text-input {
    min-height: 42px;
  }
}

@media (max-width: 480px) {
  .form-row-2 {
    grid-template-columns: 1fr;
  }

  .demo-hint {
    flex-direction: column;
    align-items: stretch;
  }

  .demo-fill-btn {
    width: 100%;
    text-align: center;
  }
}

@media (min-width: 900px) {
  .page {
    max-width: 460px;
    min-height: 100dvh;
    display: flex;
    flex-direction: column;
    justify-content: center;
    padding: 32px 20px;
  }
}
</style>
