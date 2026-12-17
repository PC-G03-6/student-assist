<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  Bookmark,
  Check,
  LogIn,
  LogOut,
  RotateCcw,
  Sparkles,
  User,
  UserPlus,
  Users,
} from 'lucide-vue-next'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppChip from '../components/ui/AppChip.vue'
import {
  FACULTY_OPTIONS,
  INTEREST_CATALOG,
  LOOKING_FOR_OPTIONS,
} from '../constants/uiOptions'
import { useAuthStore } from '../stores/authStore'
import { useCommunityStore } from '../stores/communityStore'
import { useScheduleStore } from '../stores/scheduleStore'
import { useSpotsStore } from '../stores/spotsStore'
import type { FacultyId, LookingForOption, StudentProfile } from '../types/community'

const router = useRouter()
const authStore = useAuthStore()
const communityStore = useCommunityStore()
const scheduleStore = useScheduleStore()
const spotsStore = useSpotsStore()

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

const availableFmiGroups = computed(() =>
  profileForm.facultyId === 'fmi' ? scheduleStore.groups : [],
)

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

    profileSavedNotice.value = true
    setTimeout(() => {
      profileSavedNotice.value = false
    }, 2500)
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
      err instanceof Error ? err.message : 'Nu s-au putut inchide toate sesiunile.'
  }
}

watch(
  () => authStore.isAuthenticated,
  (isAuth) => {
    if (isAuth) {
      communityStore.ensureLoaded()
      spotsStore.ensureLoaded().catch(() => {})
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
    <header class="page-header header-row">
      <div>
        <h1 class="main-title">Profilul meu</h1>
        <p class="subtitle">
          {{
            authStore.isAuthenticated
              ? authStore.user?.email || 'Datele tale de student, facultatea si interesele'
              : 'Autentifica-te pentru profil, comunitate si recomandari'
          }}
        </p>
      </div>
      <div v-if="authStore.isAuthenticated" class="header-logout-actions">
        <AppButton
          variant="outline"
          class="compact-btn"
          @click="handleLogout"
        >
          <LogOut :size="14" :stroke-width="2.2" />
          <span>Iesi din cont</span>
        </AppButton>
        <button
          type="button"
          class="logout-all-link"
          @click="handleLogoutAll"
        >
          Deconecteaza toate dispozitivele
        </button>
      </div>
    </header>

    <!-- Stare neautentificat -->
    <AppCard v-if="!authStore.isAuthenticated" accent="primary" class="guest-card">
      <div class="guest-icon-wrap">
        <User :size="28" :stroke-width="1.8" />
      </div>
      <h2 class="guest-title">Nu esti autentificat</h2>
      <p class="guest-text">
        Conecteaza-te sau creeaza un cont nou pentru a-ti edita profilul, a cunoaste alti studenti UBB
        si a recomanda locatii noi in Cluj.
      </p>
      <div class="guest-actions">
        <AppButton
          variant="primary"
          @click="router.push({ path: '/auth', query: { mode: 'login', redirect: '/profile' } })"
        >
          <LogIn :size="15" :stroke-width="2.2" />
          <span>Autentifica-te</span>
        </AppButton>
        <AppButton
          variant="outline"
          @click="router.push({ path: '/auth', query: { mode: 'register', redirect: '/profile' } })"
        >
          <UserPlus :size="15" :stroke-width="2.2" />
          <span>Creeaza cont nou</span>
        </AppButton>
      </div>
    </AppCard>

    <AppCard v-else-if="communityStore.isLoading && !communityStore.isLoaded" class="empty-state">
      <User :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Se incarca profilul...</p>
      <p class="empty-text">Preluam datele tale din backend.</p>
    </AppCard>

    <AppCard v-else-if="communityStore.error && !communityStore.isLoaded" class="empty-state">
      <User :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Nu am putut incarca profilul</p>
      <p class="empty-text">{{ communityStore.error }}</p>
      <AppButton variant="primary" class="compact-btn" @click="communityStore.fetchAll(true)">
        Reincearca
      </AppButton>
    </AppCard>

    <template v-else>
      <!-- Card sumar identitate student -->
      <AppCard accent="social" class="summary-card">
        <div class="identity-row">
          <div class="avatar-circle">{{ initials }}</div>
          <div class="identity-info">
            <h2 class="identity-name">{{ profileForm.name || 'Student UBB' }}</h2>
            <p class="identity-sub">
              {{ selectedFaculty.shortName }} • {{ profileForm.specialization || 'Specializare' }} •
              {{ profileForm.year }} (Gr. {{ profileForm.group || '-' }})
            </p>
            <div class="identity-badge-row">
              <AppBadge variant="social">{{ profileForm.lookingFor }}</AppBadge>
            </div>
          </div>
        </div>

        <div class="stats-grid">
          <div class="stat-box">
            <Sparkles :size="15" :stroke-width="2.2" class="stat-icon social" />
            <div>
              <strong class="stat-val">{{ compatibleStudentsCount }}</strong>
              <span class="stat-lbl">Colegi compatibili</span>
            </div>
          </div>
          <div class="stat-box">
            <Users :size="15" :stroke-width="2.2" class="stat-icon course" />
            <div>
              <strong class="stat-val">{{ communityStore.connectedStudents.length }}</strong>
              <span class="stat-lbl">Conexiuni</span>
            </div>
          </div>
          <div class="stat-box">
            <Bookmark :size="15" :stroke-width="2.2" class="stat-icon spot" />
            <div>
              <strong class="stat-val">{{ savedSpotsCount }}</strong>
              <span class="stat-lbl">Locatii salvate</span>
            </div>
          </div>
        </div>
      </AppCard>

      <!-- Formular editare profil -->
      <AppCard class="profile-form-card">
        <form class="profile-form" @submit.prevent="saveProfile">
          <div class="form-field">
            <label class="field-label" for="prof-name">Nume afisat</label>
            <input
              id="prof-name"
              v-model="profileForm.name"
              type="text"
              class="text-input"
              placeholder="ex: Alex Popescu"
            />
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="prof-fac">Facultate</label>
              <select id="prof-fac" v-model="profileForm.facultyId" class="text-input">
                <option v-for="fac in FACULTY_OPTIONS" :key="fac.id" :value="fac.id">
                  {{ fac.shortName }}
                </option>
              </select>
            </div>
            <div class="form-field">
              <label class="field-label" for="prof-year">An & Grupa</label>
              <div class="inline-pair">
                <select v-model="profileForm.year" class="text-input" aria-label="An">
                  <option value="Anul 1">Anul 1</option>
                  <option value="Anul 2">Anul 2</option>
                  <option value="Anul 3">Anul 3</option>
                  <option value="Master">Master</option>
                </select>
                <input
                  id="prof-year"
                  v-model="profileForm.group"
                  type="text"
                  class="text-input"
                  placeholder="Grupa"
                />
              </div>
            </div>
          </div>

          <div v-if="availableFmiGroups.length" class="quick-groups">
            <span class="quick-groups-label">Grupe rapide {{ selectedFaculty.shortName }}:</span>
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

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="prof-spec">Specializare</label>
              <input
                id="prof-spec"
                v-model="profileForm.specialization"
                type="text"
                class="text-input"
                placeholder="ex: Informatica Romana"
              />
            </div>
            <div class="form-field">
              <label class="field-label" for="prof-look">Caut in principal</label>
              <select id="prof-look" v-model="profileForm.lookingFor" class="text-input">
                <option v-for="opt in LOOKING_FOR_OPTIONS" :key="opt" :value="opt">
                  {{ opt }}
                </option>
              </select>
            </div>
          </div>

          <div class="form-field">
            <label class="field-label" for="prof-bio">Despre mine</label>
            <textarea
              id="prof-bio"
              v-model="profileForm.bio"
              rows="3"
              class="text-input textarea-input"
              placeholder="Spune colegilor ce studiezi, unde stai sau ce activitati preferi..."
            />
          </div>

          <div class="form-field">
            <span class="field-label">Interesele mele (selecteaza cel putin 1)</span>
            <div class="modal-tags">
              <AppChip
                v-for="interest in INTEREST_CATALOG"
                :key="interest"
                :active="profileForm.interests.includes(interest)"
                class="mini-chip"
                @click="toggleFormInterest(interest)"
              >
                {{ interest }}
              </AppChip>
            </div>
          </div>

          <div class="profile-save-row">
            <div class="status-feedback">
              <span v-if="profileError" class="inline-error">{{ profileError }}</span>
              <span v-else-if="profileSavedNotice" class="saved-notice">
                <Check :size="14" :stroke-width="2.5" />
                <span>Profil salvat in baza de date!</span>
              </span>
            </div>

            <div class="form-buttons">
              <AppButton variant="secondary" class="compact-btn" @click="resetForm">
                <RotateCcw :size="14" :stroke-width="2.2" />
                <span>Reseteaza</span>
              </AppButton>
              <AppButton variant="primary" type="submit" :disabled="isSavingProfile">
                {{ isSavingProfile ? 'Se salveaza...' : 'Salveaza profilul' }}
              </AppButton>
            </div>
          </div>
        </form>
      </AppCard>
    </template>
  </div>
</template>

<style scoped>
.page {
  max-width: 580px;
  margin: 0 auto;
  padding: 18px 16px;
  padding-bottom: 104px;
}

.page-header {
  margin-bottom: 14px;
}

.header-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.header-logout-actions {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.logout-all-link {
  border: none;
  background: none;
  padding: 2px 0;
  font-family: inherit;
  font-size: 0.72rem;
  font-weight: 600;
  color: var(--color-text-muted);
  cursor: pointer;
  text-decoration: underline;
}

.logout-all-link:hover {
  color: var(--badge-lab-text);
}

.guest-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 10px;
  padding: 28px 20px;
}

.guest-icon-wrap {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  color: var(--color-primary);
  display: flex;
  align-items: center;
  justify-content: center;
}

.guest-title {
  font-size: 1.05rem;
  font-weight: 800;
  color: var(--color-text-main);
}

.guest-text {
  font-size: 0.82rem;
  color: var(--color-text-muted);
  max-width: 340px;
  line-height: 1.45;
}

.guest-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 6px;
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

.summary-card {
  margin-bottom: 14px;
  padding: 16px;
}

.identity-row {
  display: flex;
  align-items: center;
  gap: 14px;
}

.avatar-circle {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: var(--badge-social-bg);
  color: var(--badge-social-text);
  border: 1px solid var(--badge-social-border);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 1.05rem;
  font-weight: 800;
  flex-shrink: 0;
}

.identity-info {
  min-width: 0;
}

.identity-name {
  font-size: 1.05rem;
  font-weight: 800;
  color: var(--color-text-main);
  line-height: 1.2;
}

.identity-sub {
  font-size: 0.77rem;
  color: var(--color-text-muted);
  margin-top: 2px;
}

.identity-badge-row {
  margin-top: 6px;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--color-border-subtle);
}

.stat-box {
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--color-bg);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  padding: 8px 10px;
}

.stat-icon {
  flex-shrink: 0;
}

.stat-icon.social {
  color: var(--badge-social-text);
}

.stat-icon.course {
  color: var(--badge-curs-text);
}

.stat-icon.spot {
  color: var(--badge-spot-text);
}

.stat-val {
  display: block;
  font-size: 0.92rem;
  font-weight: 800;
  color: var(--color-text-main);
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.stat-lbl {
  display: block;
  font-size: 0.67rem;
  color: var(--color-text-muted);
  font-weight: 600;
}

.profile-form-card {
  padding: 16px;
}

.profile-form {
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

.textarea-input {
  resize: vertical;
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
  padding: 3px 10px;
  font-size: 0.72rem;
  font-weight: 700;
  cursor: pointer;
}

.quick-group-pill.active {
  background: var(--color-selected-bg);
  border-color: var(--color-selected-border);
  color: var(--color-text-main);
}

.modal-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.mini-chip {
  min-height: 32px;
  padding: 5px 12px;
  font-size: 0.76rem;
}

.profile-save-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 6px;
  padding-top: 12px;
  border-top: 1px solid var(--color-border-subtle);
}

.status-feedback {
  min-height: 20px;
}

.form-buttons {
  display: flex;
  align-items: center;
  gap: 8px;
}

.compact-btn {
  min-height: 38px;
  padding: 6px 14px;
  font-size: 0.8rem;
}

.saved-notice {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 0.78rem;
  font-weight: 700;
  color: var(--badge-curs-text);
}

.inline-error {
  font-size: 0.78rem;
  font-weight: 700;
  color: var(--badge-lab-text);
}

.muted-icon {
  color: var(--color-text-tertiary);
  flex-shrink: 0;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 8px;
  padding: 28px 20px;
}

.empty-title {
  font-size: 0.95rem;
  font-weight: 700;
  color: var(--color-text-main);
}

.empty-text {
  font-size: 0.8rem;
  color: var(--color-text-muted);
  max-width: 260px;
}
</style>
