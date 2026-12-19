<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  AlertCircle,
  Check,
  ChevronRight,
  LogIn,
  LogOut,
  Monitor,
  Moon,
  Pencil,
  Smartphone,
  Sun,
  User,
  UserPlus,
} from 'lucide-vue-next'
import AppButton from '../components/ui/AppButton.vue'
import AppChip from '../components/ui/AppChip.vue'
import AppDropdown from '../components/ui/AppDropdown.vue'
import AppSegmented from '../components/ui/AppSegmented.vue'
import {
  FACULTY_OPTIONS,
  INTEREST_CATALOG,
  LOOKING_FOR_OPTIONS,
} from '../constants/uiOptions'
import { useAuthStore } from '../stores/authStore'
import { useCommunityStore } from '../stores/communityStore'
import { useScheduleStore } from '../stores/scheduleStore'
import { useSpotsStore } from '../stores/spotsStore'
import { useThemeStore, type ThemePreference } from '../stores/themeStore'
import type { FacultyId, LookingForOption, StudentProfile } from '../types/community'

const router = useRouter()
const authStore = useAuthStore()
const communityStore = useCommunityStore()
const scheduleStore = useScheduleStore()
const spotsStore = useSpotsStore()
const themeStore = useThemeStore()

const themeOptions: { value: ThemePreference; label: string }[] = [
  { value: 'system', label: 'Sistem' },
  { value: 'light', label: 'Luminos' },
  { value: 'dark', label: 'Întunecat' },
]

const facultyDropdownOptions = FACULTY_OPTIONS.map((fac) => ({
  value: fac.id,
  label: `${fac.shortName} — ${fac.name}`,
}))

const yearDropdownOptions = [
  { value: 'Anul 1', label: 'Anul 1' },
  { value: 'Anul 2', label: 'Anul 2' },
  { value: 'Anul 3', label: 'Anul 3' },
  { value: 'Master', label: 'Master' },
]

const lookingForDropdownOptions = LOOKING_FOR_OPTIONS.map((opt) => ({
  value: opt,
  label: opt,
}))

const themeModel = computed<string>({
  get: () => themeStore.preference,
  set: (value) => {
    themeStore.setPreference(value as ThemePreference)
  },
})

const themeStatusLabel = computed(() => {
  if (themeStore.preference === 'system') {
    return themeStore.resolvedTheme === 'dark' ? 'Dispozitiv (Întunecat)' : 'Dispozitiv (Luminos)'
  }
  return themeStore.preference === 'dark' ? 'Întunecat' : 'Luminos'
})

const themeStatusIcon = computed(() => {
  if (themeStore.preference === 'system') return Monitor
  return themeStore.preference === 'dark' ? Moon : Sun
})

const isEditing = ref(false)

const profileForm = reactive({
  name: '',
  facultyId: 'fmi' as FacultyId,
  specialization: '',
  year: 'Anul 3',
  group: '',
  lookingFor: 'Proiecte & Hackathon' as LookingForOption,
  bio: '',
  interests: ['Coding'] as string[],
})

const profileSavedNotice = ref(false)
const profileError = ref('')
const isSavingProfile = ref(false)

function applyProfileToForm(profile: StudentProfile) {
  profileForm.name = profile.name
  profileForm.facultyId = profile.facultyId
  profileForm.specialization = profile.specialization
  profileForm.year = profile.year
  profileForm.group = profile.group
  profileForm.lookingFor = profile.lookingFor
  profileForm.bio = profile.bio
  profileForm.interests = [...profile.interests]
}

watch(
  () => communityStore.myProfile,
  (profile) => {
    if (!profile) return
    applyProfileToForm(profile)
  },
  { immediate: true },
)

const selectedFaculty = computed(
  () => FACULTY_OPTIONS.find((f) => f.id === profileForm.facultyId) ?? FACULTY_OPTIONS[0]!,
)

const availableFmiGroups = computed(() => {
  if (profileForm.facultyId !== 'fmi') return []
  const yearLabel = profileForm.year
  const byYear = scheduleStore.groups.filter((g) => {
    const spec = scheduleStore.specializations.find((s) => s.id === g.specializationId)
    if (!spec) return false
    const isMaster = spec.degree.toLowerCase().includes('master')
    if (yearLabel === 'Master') return isMaster
    return !isMaster && `Anul ${spec.year}` === yearLabel && g.year === spec.year
  })
  const pool = byYear.length > 0 ? byYear : scheduleStore.groups
  const query = profileForm.group.trim().toLowerCase()
  const matched = query
    ? pool.filter((g) => g.id.toLowerCase().includes(query) || g.name.toLowerCase().includes(query))
    : pool
  return (matched.length > 0 ? matched : pool).slice(0, 14)
})

const initials = computed(() => {
  const parts = profileForm.name
    .trim()
    .split(/\s+/)
    .filter(Boolean)
  if (parts.length === 0) return 'ST'
  if (parts.length === 1) return parts[0]!.slice(0, 2).toUpperCase()
  return `${parts[0]![0] ?? ''}${parts[parts.length - 1]![0] ?? ''}`.toUpperCase()
})

const compatibleStudentsCount = computed(
  () =>
    communityStore.myProfile?.compatiblePeersCount ??
    communityStore.students.filter(
      (s) => communityStore.getCommonInterests(s).length > 0,
    ).length,
)

const savedSpotsCount = computed(
  () => spotsStore.spots.filter((s) => s.saved).length,
)

const hasChanges = computed(() => {
  const p = communityStore.myProfile
  if (!p) return true
  const currentInterests = [...profileForm.interests].sort().join('|')
  const savedInterests = [...p.interests].sort().join('|')
  return (
    profileForm.name.trim() !== p.name.trim() ||
    profileForm.facultyId !== p.facultyId ||
    profileForm.specialization.trim() !== p.specialization.trim() ||
    profileForm.year !== p.year ||
    profileForm.group.trim() !== p.group.trim() ||
    profileForm.lookingFor !== p.lookingFor ||
    profileForm.bio.trim() !== p.bio.trim() ||
    currentInterests !== savedInterests
  )
})

const canShowHeaderAction = computed(
  () =>
    authStore.isAuthenticated &&
    !(communityStore.isLoading && !communityStore.isLoaded) &&
    !(communityStore.error && !communityStore.isLoaded),
)

function startEditing() {
  profileError.value = ''
  profileSavedNotice.value = false
  isEditing.value = true
}

function cancelEditing() {
  resetForm()
  isEditing.value = false
}

function toggleFormInterest(interest: string) {
  if (profileForm.interests.includes(interest)) {
    if (profileForm.interests.length <= 1) return
    profileForm.interests = profileForm.interests.filter((i) => i !== interest)
  } else {
    profileForm.interests = [...profileForm.interests, interest]
  }
}

function selectFacultyGroup(groupId: string, specializationId: string) {
  profileForm.group = groupId
  const spec = scheduleStore.specializations.find((s) => s.id === specializationId)
  if (spec) {
    profileForm.specialization = spec.name
    profileForm.year = spec.degree === 'master' ? 'Master' : `Anul ${spec.year}`
  }
}

function resetForm() {
  profileError.value = ''
  profileSavedNotice.value = false
  if (communityStore.myProfile) {
    applyProfileToForm(communityStore.myProfile)
  }
}

async function saveProfile() {
  isSavingProfile.value = true
  profileError.value = ''
  profileSavedNotice.value = false
  try {
    const cleanGroup = profileForm.group.trim() || '231'
    await communityStore.updateMyProfile({
      name: profileForm.name.trim() || 'Student UBB',
      facultyId: profileForm.facultyId,
      facultyLabel: selectedFaculty.value.shortName,
      specialization: profileForm.specialization.trim() || 'Informatica',
      year: profileForm.year,
      group: cleanGroup,
      lookingFor: profileForm.lookingFor,
      bio: profileForm.bio.trim(),
      interests: profileForm.interests,
    })

    // Sincronizam grupa pentru configurarea orarului
    await scheduleStore.preselectGroupForOnboarding(cleanGroup)

    isEditing.value = false
    profileSavedNotice.value = true
    setTimeout(() => {
      profileSavedNotice.value = false
    }, 3000)
  } catch (err) {
    profileError.value = err instanceof Error ? err.message : 'Nu s-a putut salva profilul.'
  } finally {
    isSavingProfile.value = false
  }
}

async function handleLogout() {
  await authStore.logout()
}

async function handleLogoutAll() {
  profileError.value = ''
  try {
    await authStore.logoutAll()
  } catch (err) {
    profileError.value =
      err instanceof Error ? err.message : 'Nu s-au putut închide toate sesiunile.'
  }
}

watch(
  () => authStore.isAuthenticated,
  (isAuth) => {
    if (isAuth) {
      communityStore.ensureLoaded()
      spotsStore.ensureLoaded().catch(() => {})
    } else {
      isEditing.value = false
    }
  },
)

onMounted(() => {
  if (authStore.isAuthenticated) {
    communityStore.fetchAll(true)
  }
  spotsStore.ensureLoaded().catch(() => {})
  scheduleStore.ensureLoaded().catch(() => {})
})
</script>

<template>
  <div class="page">
    <header class="page-header">
      <h1 class="main-title">{{ isEditing ? 'Editează profilul' : 'Profil' }}</h1>

      <template v-if="canShowHeaderAction">
        <AppButton
          v-if="!isEditing"
          variant="secondary"
          size="sm"
          @click="startEditing"
        >
          <Pencil :size="14" :stroke-width="2.2" />
          <span>Editează</span>
        </AppButton>
        <AppButton
          v-else
          variant="outline"
          size="sm"
          @click="cancelEditing"
        >
          Anulează
        </AppButton>
      </template>
    </header>

    <!-- Feedback -->
    <div v-if="profileSavedNotice" class="feedback-banner success" role="status">
      <Check :size="15" :stroke-width="2.5" />
      <span>Modificările au fost salvate.</span>
    </div>
    <div v-else-if="profileError" class="feedback-banner error" role="alert">
      <AlertCircle :size="15" :stroke-width="2.2" />
      <span>{{ profileError }}</span>
    </div>

    <!-- Stare neautentificat -->
    <div v-if="!authStore.isAuthenticated" class="sections-stack">
      <section class="surface-card guest-card">
        <div class="guest-icon-wrap">
          <User :size="24" :stroke-width="1.8" />
        </div>
        <h2 class="guest-title">Intră în contul tău</h2>
        <p class="guest-text">
          Conectează-te pentru a-ți gestiona profilul, a cunoaște colegi UBB și a salva locații din Cluj.
        </p>
        <div class="guest-actions">
          <AppButton
            variant="primary"
            @click="router.push({ path: '/auth', query: { mode: 'login', redirect: '/profile' } })"
          >
            <LogIn :size="15" :stroke-width="2.2" />
            <span>Autentifică-te</span>
          </AppButton>
          <AppButton
            variant="secondary"
            @click="router.push({ path: '/auth', query: { mode: 'register', redirect: '/profile' } })"
          >
            <UserPlus :size="15" :stroke-width="2.2" />
            <span>Creează cont</span>
          </AppButton>
        </div>
      </section>

      <section class="section-block">
        <h3 class="section-label">Aspect</h3>
        <div class="grouped-card appearance-card">
          <div class="appearance-header">
            <span class="detail-key">Temă</span>
            <span class="appearance-status">
              <component :is="themeStatusIcon" :size="14" :stroke-width="2" />
              <span>{{ themeStatusLabel }}</span>
            </span>
          </div>
          <AppSegmented v-model="themeModel" :options="themeOptions" full-width />
        </div>
      </section>
    </div>

    <!-- Stare de încărcare -->
    <section v-else-if="communityStore.isLoading && !communityStore.isLoaded" class="surface-card state-card">
      <User :size="24" :stroke-width="1.75" class="muted-icon" />
      <p class="state-title">Se încarcă profilul...</p>
      <p class="state-text">Preluăm datele contului tău.</p>
    </section>

    <!-- Stare de eroare -->
    <section v-else-if="communityStore.error && !communityStore.isLoaded" class="surface-card state-card">
      <AlertCircle :size="24" :stroke-width="1.75" class="muted-icon" />
      <p class="state-title">Nu am putut încărca profilul</p>
      <p class="state-text">{{ communityStore.error }}</p>
      <AppButton variant="primary" size="sm" @click="communityStore.fetchAll(true)">
        Reîncearcă
      </AppButton>
    </section>

    <!-- MOD VIZUALIZARE -->
    <div v-else-if="!isEditing" class="sections-stack">
      <!-- 1. Hero identitate + statistici -->
      <section class="surface-card hero-card">
        <div class="identity-row">
          <div class="avatar-circle" aria-hidden="true">{{ initials }}</div>
          <div class="identity-info">
            <h2 class="identity-name">{{ profileForm.name || 'Student UBB' }}</h2>
            <p v-if="authStore.user?.email" class="identity-email">{{ authStore.user.email }}</p>
            <p class="identity-meta">
              {{ selectedFaculty.shortName }} · {{ profileForm.specialization || 'Specializare nespecificată' }}
            </p>
          </div>
        </div>

        <div class="metrics-strip">
          <button type="button" class="metric-cell" @click="router.push('/connect')">
            <strong class="metric-value">{{ compatibleStudentsCount }}</strong>
            <span class="metric-label">Compatibili</span>
          </button>
          <button type="button" class="metric-cell" @click="router.push('/connect')">
            <strong class="metric-value">{{ communityStore.connectedStudents.length }}</strong>
            <span class="metric-label">Conexiuni</span>
          </button>
          <button type="button" class="metric-cell" @click="router.push('/spots')">
            <strong class="metric-value">{{ savedSpotsCount }}</strong>
            <span class="metric-label">Salvate</span>
          </button>
        </div>
      </section>

      <!-- 2. Academic -->
      <section class="section-block">
        <h3 class="section-label">Academic</h3>
        <div class="grouped-card">
          <div class="detail-row">
            <span class="detail-key">Facultate</span>
            <span class="detail-value">{{ selectedFaculty.shortName }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-key">Specializare</span>
            <span class="detail-value">{{ profileForm.specialization || 'Nespecificată' }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-key">An și grupă</span>
            <span class="detail-value">
              {{ profileForm.year }} · Grupa {{ profileForm.group || '—' }}
            </span>
          </div>
        </div>
      </section>

      <!-- 3. Despre și interese -->
      <section class="section-block">
        <h3 class="section-label">Despre și interese</h3>
        <div class="grouped-card">
          <div class="bio-block">
            <p v-if="profileForm.bio.trim()" class="bio-text">{{ profileForm.bio }}</p>
            <p v-else class="bio-empty">Nicio descriere adăugată.</p>
          </div>
          <div class="detail-row">
            <span class="detail-key">Caut în principal</span>
            <span class="detail-value">{{ profileForm.lookingFor }}</span>
          </div>
          <div class="interests-block">
            <div class="interests-wrap">
              <span v-for="interest in profileForm.interests" :key="interest" class="interest-tag">
                {{ interest }}
              </span>
            </div>
          </div>
        </div>
      </section>

      <!-- 4. Aspect -->
      <section class="section-block">
        <h3 class="section-label">Aspect</h3>
        <div class="grouped-card appearance-card">
          <div class="appearance-header">
            <span class="detail-key">Temă</span>
            <span class="appearance-status">
              <component :is="themeStatusIcon" :size="14" :stroke-width="2" />
              <span>{{ themeStatusLabel }}</span>
            </span>
          </div>
          <AppSegmented v-model="themeModel" :options="themeOptions" full-width />
        </div>
      </section>

      <!-- 5. Cont și sesiune -->
      <section class="section-block">
        <h3 class="section-label">Cont și sesiune</h3>
        <div class="grouped-card">
          <button type="button" class="action-row" @click="handleLogout">
            <LogOut :size="17" :stroke-width="2" class="action-icon" />
            <span class="action-title">Ieși din cont</span>
            <ChevronRight :size="16" :stroke-width="2" class="action-chevron" />
          </button>
          <button type="button" class="action-row destructive" @click="handleLogoutAll">
            <Smartphone :size="17" :stroke-width="2" class="action-icon" />
            <span class="action-title">Deconectează toate dispozitivele</span>
            <ChevronRight :size="16" :stroke-width="2" class="action-chevron" />
          </button>
        </div>
      </section>
    </div>

    <!-- MOD EDITARE -->
    <form v-else class="edit-stack" @submit.prevent="saveProfile">
      <!-- 1. Identitate -->
      <section class="section-block">
        <h3 class="section-label">Identitate</h3>
        <div class="grouped-card form-card">
          <div class="form-field">
            <label class="field-label" for="prof-name">Nume afișat</label>
            <input
              id="prof-name"
              v-model="profileForm.name"
              type="text"
              class="text-input"
              placeholder="ex: Alex Popescu"
            />
          </div>

          <div class="form-field">
            <label class="field-label" for="prof-bio">Despre mine</label>
            <textarea
              id="prof-bio"
              v-model="profileForm.bio"
              rows="3"
              class="text-input textarea-input"
              placeholder="Spune colegilor ce studiezi sau ce activități preferi..."
            />
          </div>
        </div>
      </section>

      <!-- 2. Date academice -->
      <section class="section-block">
        <h3 class="section-label">Date academice</h3>
        <div class="grouped-card form-card">
          <div class="form-field">
            <label class="field-label" for="prof-fac">Facultate</label>
            <AppDropdown
              id="prof-fac"
              v-model="profileForm.facultyId"
              :options="facultyDropdownOptions"
            />
          </div>

          <div class="field-row-2">
            <div class="form-field">
              <label class="field-label" for="prof-year">An</label>
              <AppDropdown
                id="prof-year"
                v-model="profileForm.year"
                :options="yearDropdownOptions"
              />
            </div>
            <div class="form-field">
              <label class="field-label" for="prof-group">Grupă</label>
              <input
                id="prof-group"
                v-model="profileForm.group"
                type="text"
                class="text-input"
                placeholder="ex: 231"
              />
            </div>
          </div>

          <div v-if="availableFmiGroups.length" class="quick-groups-wrap">
            <span class="quick-groups-label">Grupe rapide</span>
            <div class="quick-groups-scroll">
              <button
                v-for="grp in availableFmiGroups"
                :key="grp.id"
                type="button"
                class="quick-group-pill"
                :class="{ active: profileForm.group === grp.id }"
                @click="selectFacultyGroup(grp.id, grp.specializationId)"
              >
                {{ grp.id }}
              </button>
            </div>
          </div>

          <div class="form-field">
            <label class="field-label" for="prof-spec">Specializare</label>
            <input
              id="prof-spec"
              v-model="profileForm.specialization"
              type="text"
              class="text-input"
              placeholder="ex: Informatică Română"
            />
          </div>
        </div>
      </section>

      <!-- 3. Comunitate și interese -->
      <section class="section-block">
        <h3 class="section-label">Comunitate și interese</h3>
        <div class="grouped-card form-card">
          <div class="form-field">
            <label class="field-label" for="prof-look">Caut în principal</label>
            <AppDropdown
              id="prof-look"
              v-model="profileForm.lookingFor"
              :options="lookingForDropdownOptions"
            />
          </div>

          <div class="form-field">
            <div class="field-label-row">
              <span class="field-label">Interese</span>
              <span class="field-counter">{{ profileForm.interests.length }} selectate</span>
            </div>
            <div class="chips-wrap">
              <AppChip
                v-for="interest in INTEREST_CATALOG"
                :key="interest"
                :active="profileForm.interests.includes(interest)"
                size="sm"
                @click="toggleFormInterest(interest)"
              >
                {{ interest }}
              </AppChip>
            </div>
          </div>
        </div>
      </section>

      <div class="edit-actions">
        <AppButton variant="secondary" @click="cancelEditing">
          Anulează
        </AppButton>
        <AppButton variant="primary" type="submit" :disabled="isSavingProfile || !hasChanges">
          {{ isSavingProfile ? 'Se salvează...' : 'Salvează modificările' }}
        </AppButton>
      </div>
    </form>
  </div>
</template>

<style scoped>
.page {
  max-width: 580px;
  margin: 0 auto;
  padding: 20px 16px;
  padding-bottom: calc(104px + var(--safe-bottom));
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.main-title {
  font-size: 1.4rem;
  font-weight: 800;
  letter-spacing: -0.025em;
  color: var(--color-text-main);
  line-height: 1.2;
}

/* Status banners */
.feedback-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  border-radius: var(--radius-md);
  font-size: 0.82rem;
  font-weight: 600;
  margin-bottom: 14px;
  border: 1px solid transparent;
}

.feedback-banner.success {
  background: var(--badge-curs-bg);
  color: var(--badge-curs-text);
  border-color: var(--badge-curs-border);
}

.feedback-banner.error {
  background: var(--badge-lab-bg);
  color: var(--badge-lab-text);
  border-color: var(--badge-lab-border);
}

/* Shared surface cards */
.surface-card,
.grouped-card {
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-subtle);
  overflow: hidden;
}

/* Guest / Loading / Error states */
.guest-card,
.state-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 10px;
  padding: 32px 20px;
}

.guest-icon-wrap {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  color: var(--color-text-main);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 2px;
}

.guest-title,
.state-title {
  font-size: 1.04rem;
  font-weight: 700;
  color: var(--color-text-main);
  letter-spacing: -0.015em;
}

.guest-text,
.state-text {
  font-size: 0.84rem;
  color: var(--color-text-muted);
  max-width: 320px;
  line-height: 1.45;
}

.guest-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 8px;
}

.muted-icon {
  color: var(--color-text-tertiary);
}

/* Sections layout */
.sections-stack,
.edit-stack {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.section-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.section-label {
  font-size: 0.72rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.06em;
  color: var(--color-text-muted);
  padding: 0 4px;
}

/* Hero card */
.hero-card {
  padding: 0;
}

.identity-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 18px 16px;
}

.avatar-circle {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: var(--color-primary);
  color: var(--color-text-inverse);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 1.08rem;
  font-weight: 700;
  letter-spacing: -0.02em;
  flex-shrink: 0;
}

.identity-info {
  min-width: 0;
  flex: 1;
}

.identity-name {
  font-size: 1.12rem;
  font-weight: 700;
  color: var(--color-text-main);
  letter-spacing: -0.02em;
  line-height: 1.25;
}

.identity-email {
  font-size: 0.8rem;
  color: var(--color-text-muted);
  margin-top: 1px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.identity-meta {
  font-size: 0.78rem;
  color: var(--color-text-secondary);
  margin-top: 3px;
  font-weight: 500;
}

.metrics-strip {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  border-top: 1px solid var(--color-border-subtle);
}

.metric-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  padding: 13px 8px;
  border: none;
  background: transparent;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.metric-cell + .metric-cell {
  border-left: 1px solid var(--color-border-subtle);
}

.metric-cell:active {
  background: var(--color-surface-hover);
}

@media (hover: hover) {
  .metric-cell:hover {
    background: var(--color-bg);
  }
}

.metric-value {
  font-size: 1.08rem;
  font-weight: 700;
  color: var(--color-text-main);
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.metric-label {
  font-size: 0.72rem;
  font-weight: 500;
  color: var(--color-text-muted);
}

/* Overview grouped rows */
.detail-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 46px;
  padding: 12px 16px;
  font-size: 0.86rem;
}

.detail-row + .detail-row,
.bio-block + .detail-row,
.detail-row + .interests-block {
  border-top: 1px solid var(--color-border-subtle);
}

.detail-key {
  color: var(--color-text-muted);
  font-weight: 500;
  flex-shrink: 0;
}

.detail-value {
  color: var(--color-text-main);
  font-weight: 600;
  text-align: right;
  min-width: 0;
}

.bio-block {
  padding: 14px 16px;
}

.bio-text {
  font-size: 0.88rem;
  color: var(--color-text-secondary);
  line-height: 1.5;
}

.bio-empty {
  font-size: 0.85rem;
  color: var(--color-text-tertiary);
}

.interests-block {
  padding: 12px 16px 14px;
}

.interests-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.interest-tag {
  display: inline-flex;
  align-items: center;
  padding: 5px 11px;
  border-radius: var(--radius-full);
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  font-size: 0.78rem;
  font-weight: 500;
  color: var(--color-text-secondary);
}

/* Appearance card */
.appearance-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px 16px;
}

.appearance-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-size: 0.86rem;
}

.appearance-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-text-main);
  font-weight: 600;
}

/* Account action rows */
.action-row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 48px;
  padding: 12px 16px;
  border: none;
  background: transparent;
  cursor: pointer;
  text-align: left;
  font-size: 0.88rem;
  font-weight: 500;
  color: var(--color-text-main);
  transition: background-color 0.15s ease;
}

.action-row + .action-row {
  border-top: 1px solid var(--color-border-subtle);
}

.action-row:active {
  background: var(--color-surface-hover);
}

@media (hover: hover) {
  .action-row:hover {
    background: var(--color-bg);
  }
}

.action-icon {
  color: var(--color-text-secondary);
  flex-shrink: 0;
}

.action-title {
  flex: 1;
  min-width: 0;
}

.action-chevron {
  color: var(--color-text-tertiary);
  flex-shrink: 0;
}

.action-row.destructive {
  color: var(--badge-lab-text);
}

.action-row.destructive .action-icon {
  color: var(--badge-lab-text);
}

/* Edit mode form cards */
.form-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 16px;
}

.field-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.form-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field-label-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.field-label {
  font-size: 0.78rem;
  font-weight: 600;
  color: var(--color-text-secondary);
}

.field-counter {
  font-size: 0.74rem;
  font-weight: 500;
  color: var(--color-text-muted);
  font-variant-numeric: tabular-nums;
}

.text-input {
  width: 100%;
  min-height: 42px;
  padding: 9px 12px;
  border: 1px solid var(--color-border-dark);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.88rem;
  color: var(--color-text-main);
  background: var(--color-surface);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.text-input:focus {
  outline: none;
  border-color: var(--color-border-dark);
  box-shadow: 0 0 0 2px var(--color-selected-bg);
}

.textarea-input {
  resize: vertical;
  line-height: 1.45;
}

/* Single-row horizontal quick groups */
.quick-groups-wrap {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.quick-groups-label {
  font-size: 0.74rem;
  font-weight: 500;
  color: var(--color-text-muted);
}

.quick-groups-scroll {
  display: flex;
  gap: 6px;
  margin: 0 -16px;
  padding: 2px 16px;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  scroll-padding-inline: 16px;
  scrollbar-width: none;
}

.quick-groups-scroll::-webkit-scrollbar {
  display: none;
}

.quick-group-pill {
  flex-shrink: 0;
  border: 1px solid var(--color-border);
  background: var(--color-bg);
  color: var(--color-text-secondary);
  border-radius: var(--radius-full);
  min-height: 34px;
  padding: 5px 12px;
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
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

.chips-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.edit-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 2px;
}

/* Responsive */
@media (max-width: 600px) {
  .text-input {
    min-height: 44px;
    font-size: 16px;
  }
}

@media (max-width: 520px) {
  .field-row-2 {
    grid-template-columns: 1fr;
  }

  .edit-actions {
    display: grid;
    grid-template-columns: 1fr 1.4fr;
    gap: 8px;
  }

  .edit-actions :deep(.app-btn) {
    width: 100%;
  }
}

@media (max-width: 480px) {
  .guest-actions {
    width: 100%;
    flex-direction: column;
  }

  .guest-actions :deep(.app-btn) {
    width: 100%;
  }

  .detail-row {
    gap: 12px;
    font-size: 0.84rem;
  }
}

@media (min-width: 900px) {
  .page {
    max-width: 760px;
    padding: 32px 32px 56px;
  }

  .page-header {
    margin-bottom: 22px;
  }

  .main-title {
    font-size: 1.6rem;
  }

  .sections-stack {
    display: flex;
    flex-direction: column;
    gap: 22px;
  }

  .edit-stack {
    max-width: none;
    gap: 22px;
  }

  .hero-card {
    display: flex;
    align-items: stretch;
    justify-content: space-between;
  }

  .identity-row {
    flex: 1;
    min-width: 0;
    padding: 20px 22px;
    gap: 16px;
  }

  .avatar-circle {
    width: 62px;
    height: 62px;
    font-size: 1.15rem;
  }

  .identity-name {
    font-size: 1.18rem;
  }

  .metrics-strip {
    flex-shrink: 0;
    border-top: none;
    border-left: 1px solid var(--color-border-subtle);
  }

  .metric-cell {
    min-width: 96px;
    padding: 16px 14px;
  }

  .detail-row {
    padding: 13px 20px;
    min-height: 48px;
  }

  .bio-block {
    padding: 16px 20px;
  }

  .interests-block {
    padding: 14px 20px 16px;
  }

  .action-row {
    padding: 13px 20px;
    min-height: 50px;
  }

  .appearance-card {
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    padding: 14px 20px;
  }

  .appearance-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 3px;
  }

  .appearance-card :deep(.segmented.is-full-width) {
    width: 276px;
    flex-shrink: 0;
  }

  .form-card {
    padding: 20px;
    gap: 16px;
  }

  .quick-groups-scroll {
    margin: 0;
    padding: 0;
    flex-wrap: wrap;
    overflow-x: visible;
  }
}
</style>
