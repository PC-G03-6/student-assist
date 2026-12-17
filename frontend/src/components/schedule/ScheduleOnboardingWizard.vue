<template>
  <div class="wizard-root">
    <div v-if="isEditMode" class="wizard-topbar">
      <button type="button" class="wizard-back-btn" @click="emit('cancel')" aria-label="Inapoi la orar">
        <ArrowLeft :size="20" />
      </button>
      <span class="wizard-topbar-title">Configurare orar</span>
    </div>

    <div class="wizard-container">
      <!-- Cautare rapida grupa -->
      <section class="wizard-block">
        <h2 class="wizard-heading">Caută numele grupei</h2>
        <div class="search-box">
          <Search :size="16" class="search-icon" />
          <input
            v-model="groupSearchQuery"
            type="text"
            class="search-input"
            placeholder="ex: 235"
            autocomplete="off"
            @input="onGroupSearchInput"
          />
          <button
            v-if="groupSearchQuery"
            type="button"
            class="search-clear"
            aria-label="Sterge cautarea"
            @click="groupSearchQuery = ''"
          >
            <X :size="14" />
          </button>
        </div>

        <div v-if="searchMatches.length > 0" class="search-suggestions">
          <button
            v-for="grp in searchMatches"
            :key="grp.id"
            type="button"
            class="suggestion-pill"
            :class="{ active: grp.id === selectedGroupId }"
            @click="applyQuickGroup(grp)"
          >
            <strong>{{ grp.name }}</strong>
            <span>{{ formatGroupMeta(grp) }}</span>
          </button>
        </div>
      </section>

      <!-- Selectoare in cascada: Specializare -> An -> Grupa -> Semigrupa -->
      <section class="wizard-block">
        <p class="wizard-subheading">sau alege de aici</p>

        <div class="cascade-card">
          <div class="cascade-row">
            <label class="cascade-label" for="wizard-spec">Specializare</label>
            <div class="cascade-select-wrap">
              <select
                id="wizard-spec"
                v-model="selectedProgramKey"
                class="cascade-select"
                :disabled="programOptions.length === 0"
                @change="onProgramChange"
              >
                <option v-if="programOptions.length === 0" value="">Se încarcă specializările...</option>
                <option
                  v-for="prog in programOptions"
                  :key="prog.key"
                  :value="prog.key"
                >
                  {{ prog.label }}
                </option>
              </select>
              <ChevronDown :size="16" class="select-chevron" />
            </div>
          </div>

          <div class="cascade-row">
            <label class="cascade-label" for="wizard-year">An</label>
            <div class="cascade-select-wrap">
              <select
                id="wizard-year"
                v-model.number="selectedYear"
                class="cascade-select"
                :disabled="availableYears.length === 0"
                @change="onYearChange"
              >
                <option v-if="availableYears.length === 0" :value="0">Selectează specializarea</option>
                <option v-for="yr in availableYears" :key="yr" :value="yr">
                  {{ selectedProgramDegreeLabel }} · Anul {{ yr }}
                </option>
              </select>
              <ChevronDown :size="16" class="select-chevron" />
            </div>
          </div>

          <div class="cascade-row">
            <label class="cascade-label" for="wizard-group">Grupă</label>
            <div class="cascade-select-wrap">
              <select
                id="wizard-group"
                v-model="selectedGroupId"
                class="cascade-select"
                :disabled="availableGroups.length === 0"
                @change="onGroupChange"
              >
                <option v-if="availableGroups.length === 0" value="">Fără grupe disponibile</option>
                <option v-for="grp in availableGroups" :key="grp.id" :value="grp.id">
                  {{ grp.name }}
                </option>
              </select>
              <ChevronDown :size="16" class="select-chevron" />
            </div>
          </div>

          <div class="cascade-row">
            <label class="cascade-label" for="wizard-subgroup">Semigrupă</label>
            <div class="cascade-select-wrap">
              <select
                id="wizard-subgroup"
                v-model="selectedSubgroup"
                class="cascade-select"
                :disabled="availableSubgroups.length === 0"
                @change="onSubgroupChange"
              >
                <option v-if="availableSubgroups.length === 0" value="">Toată grupa</option>
                <option v-for="sg in availableSubgroups" :key="sg" :value="sg">
                  {{ sg }}
                </option>
              </select>
              <ChevronDown :size="16" class="select-chevron" />
            </div>
          </div>
        </div>
      </section>

      <!-- Filtreaza materiile -->
      <section class="wizard-block">
        <div class="subjects-header">
          <h2 class="wizard-heading">Filtrează materiile</h2>
          <button
            v-if="subjectOptions.length > 0"
            type="button"
            class="reset-mandatory-btn"
            @click="applyMandatoryDefaults"
          >
            Doar obligatorii
          </button>
        </div>

        <p class="subjects-caption">
          Disciplinele obligatorii sunt preselectate automat. Opționalele sunt debifate implicit —
          le poți bifa după preferință. Pentru ajustarea orelor individuale folosește butonul
          <strong>Orar custom</strong> după salvare.
        </p>

        <div v-if="loadingSchedule" class="state-box">
          <span class="loader-dot" />
          <span>Se încarcă disciplinele pentru {{ selectedSubgroup || selectedGroupId }}...</span>
        </div>

        <div v-else-if="loadError" class="alert-box alert-danger">
          <AlertTriangle :size="16" />
          <span>{{ loadError }}</span>
        </div>

        <div v-else-if="subjectOptions.length === 0" class="state-box">
          <span>Nu există discipline disponibile pentru selecția curentă.</span>
        </div>

        <div v-else class="subjects-card">
          <label
            v-for="subj in subjectOptions"
            :key="subj.id"
            class="subject-row"
            :class="{ checked: isSubjectChecked(subj.id) }"
          >
            <div class="subject-info">
              <span class="subject-title">{{ subj.name }}</span>
              <span class="subject-meta">
                <span class="subject-tag" :class="subj.mandatory ? 'tag-mandatory' : 'tag-optional'">
                  {{ subj.mandatory ? 'Obligatorie' : 'Opțională' }}
                </span>
                <span class="subject-count">{{ subj.eventIds.length }} activități</span>
              </span>
            </div>
            <input
              type="checkbox"
              class="subject-checkbox"
              :checked="isSubjectChecked(subj.id)"
              @change="toggleSubject(subj.id)"
            />
          </label>
        </div>
      </section>

      <!-- Erori de suprapunere / validare -->
      <div v-if="conflicts.length > 0" class="alert-box alert-danger conflict-box">
        <AlertTriangle :size="18" class="shrink-0" />
        <div class="conflict-content">
          <strong>Suprapunere detectată ({{ conflicts.length }})</strong>
          <p class="conflict-sub">
            Debifează una dintre materiile aflate în conflict sau ajustează orele din „Orar custom” după selecție.
          </p>
          <ul class="conflict-list">
            <li v-for="(c, idx) in conflicts" :key="idx">{{ c.message }}</li>
          </ul>
        </div>
      </div>

      <div v-if="submitError && conflicts.length === 0" class="alert-box alert-danger">
        <AlertTriangle :size="16" class="shrink-0" />
        <span>{{ submitError }}</span>
      </div>

      <!-- Buton principal Alege -->
      <div class="wizard-actions">
        <AppButton
          variant="primary"
          size="md"
          class="choose-btn"
          :disabled="!canSubmit || saving"
          @click="handleConfirm"
        >
          {{ saving ? 'Se salvează...' : 'Alege' }}
        </AppButton>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { AlertTriangle, ArrowLeft, ChevronDown, Search, X } from 'lucide-vue-next'
import AppButton from '../ui/AppButton.vue'
import { useScheduleStore } from '../../stores/scheduleStore'
import type {
  GroupDto,
  ScheduleResponseDto,
  ScheduleSubjectDto,
  SpecializationDto,
} from '../../types/schedule'
import {
  detectScheduleConflicts,
  groupEventsBySubject,
  scheduleDtoToTimeSlot,
  type TimeSlotEvent,
} from '../../utils/scheduleConflicts'

const props = withDefaults(
  defineProps<{
    isEditMode?: boolean
  }>(),
  {
    isEditMode: false,
  },
)

const emit = defineEmits<{
  completed: []
  cancel: []
}>()

const store = useScheduleStore()

interface ProgramOption {
  key: string
  label: string
  degreeLabel: string
  specializations: SpecializationDto[]
}

const groupSearchQuery = ref('')
const selectedProgramKey = ref('')
const selectedYear = ref<number>(0)
const selectedGroupId = ref('')
const selectedSubgroup = ref('')

const candidateSchedule = ref<ScheduleResponseDto | null>(null)
const selectedSubjectIds = ref<Set<string>>(new Set())

const loadingSchedule = ref(false)
const loadError = ref('')
const saving = ref(false)
const submitError = ref('')

function buildProgramKey(spec: SpecializationDto): string {
  return `${spec.field.trim().toLowerCase()}|${spec.language.trim().toLowerCase()}|${spec.degree.trim().toLowerCase()}`
}

function formatDegree(degree: string): string {
  const lower = degree.toLowerCase()
  if (lower.includes('licen')) return 'Licență'
  if (lower.includes('master')) return 'Master'
  return degree
}

const programOptions = computed<ProgramOption[]>(() => {
  const map = new Map<string, ProgramOption>()
  for (const spec of store.specializations) {
    const key = buildProgramKey(spec)
    const existing = map.get(key)
    if (existing) {
      existing.specializations.push(spec)
    } else {
      map.set(key, {
        key,
        label: spec.name,
        degreeLabel: formatDegree(spec.degree),
        specializations: [spec],
      })
    }
  }
  return Array.from(map.values()).sort((a, b) => a.label.localeCompare(b.label, 'ro'))
})

const currentProgram = computed(() =>
  programOptions.value.find((p) => p.key === selectedProgramKey.value) ?? null,
)

const selectedProgramDegreeLabel = computed(() => currentProgram.value?.degreeLabel ?? 'An')

const availableYears = computed<number[]>(() => {
  if (!currentProgram.value) return []
  const years = Array.from(new Set(currentProgram.value.specializations.map((s) => s.year)))
  return years.sort((a, b) => a - b)
})

const activeSpecialization = computed<SpecializationDto | null>(() => {
  if (!currentProgram.value) return null
  return (
    currentProgram.value.specializations.find((s) => s.year === selectedYear.value) ??
    currentProgram.value.specializations[0] ??
    null
  )
})

const availableGroups = computed<GroupDto[]>(() => {
  const spec = activeSpecialization.value
  if (!spec) return []
  return store.groups
    .filter((g) => g.specializationId === spec.id && g.year === selectedYear.value)
    .slice()
    .sort((a, b) => a.name.localeCompare(b.name, 'ro', { numeric: true }))
})

const activeGroup = computed<GroupDto | null>(
  () => availableGroups.value.find((g) => g.id === selectedGroupId.value) ?? null,
)

const availableSubgroups = computed<string[]>(() => {
  const grp = activeGroup.value
  if (!grp) return []
  if (grp.subgroups.length > 0) return grp.subgroups
  return [`${grp.id}/1`, `${grp.id}/2`]
})

const searchMatches = computed<GroupDto[]>(() => {
  const q = groupSearchQuery.value.trim().toLowerCase()
  if (!q) return []
  return store.groups
    .filter((g) => g.name.toLowerCase().includes(q) || g.id.toLowerCase().includes(q))
    .slice(0, 6)
})

const subjectOptions = computed<ScheduleSubjectDto[]>(() => {
  const sched = candidateSchedule.value
  if (!sched) return []
  if (Array.isArray(sched.subjects) && sched.subjects.length > 0) {
    return sched.subjects
  }
  return groupEventsBySubject(sched.events).map((g) => ({
    id: g.subjectId,
    name: g.subjectName,
    mandatory: false,
    eventIds: g.events.map((e) => e.id),
  }))
})

const selectedEventIds = computed<string[]>(() => {
  const ids = new Set<string>()
  for (const subj of subjectOptions.value) {
    if (selectedSubjectIds.value.has(subj.id)) {
      for (const id of subj.eventIds) {
        ids.add(id)
      }
    }
  }
  return Array.from(ids)
})

const conflicts = computed(() => {
  const sched = candidateSchedule.value
  if (!sched) return []
  const pickedSet = new Set(selectedEventIds.value)
  const officialSlots: TimeSlotEvent[] = sched.events
    .filter((e) => pickedSet.has(e.id))
    .map(scheduleDtoToTimeSlot)

  const customSlots: TimeSlotEvent[] = store.customClasses.map((c) => ({
    id: c.id,
    subject: c.subject,
    typeLabel: c.typeLabel,
    type: c.type,
    day: c.day,
    dayIndex: c.dayIndex,
    time: c.time,
    frequency: c.frequency,
  }))

  return detectScheduleConflicts([...officialSlots, ...customSlots])
})

const canSubmit = computed(
  () =>
    !loadingSchedule.value &&
    !!activeSpecialization.value &&
    !!selectedGroupId.value &&
    selectedSubjectIds.value.size > 0 &&
    conflicts.value.length === 0,
)

function formatGroupMeta(grp: GroupDto): string {
  const spec = store.specializations.find((s) => s.id === grp.specializationId)
  return spec ? `${spec.id} · An ${grp.year}` : `An ${grp.year}`
}

function isSubjectChecked(subjectId: string): boolean {
  return selectedSubjectIds.value.has(subjectId)
}

function toggleSubject(subjectId: string) {
  submitError.value = ''
  const next = new Set(selectedSubjectIds.value)
  if (next.has(subjectId)) {
    next.delete(subjectId)
  } else {
    next.add(subjectId)
  }
  selectedSubjectIds.value = next
}

function applyMandatoryDefaults() {
  submitError.value = ''
  const mandatoryIds = subjectOptions.value.filter((s) => s.mandatory).map((s) => s.id)
  if (mandatoryIds.length > 0) {
    selectedSubjectIds.value = new Set(mandatoryIds)
  } else {
    selectedSubjectIds.value = new Set()
  }
}

function initializeSubjectCheckboxes(preserveIfSameGroup: boolean) {
  const sameSelection =
    preserveIfSameGroup &&
    store.isConfigured &&
    store.selectedGroupId === selectedGroupId.value &&
    store.selectedSubgroup === selectedSubgroup.value &&
    store.selectedEventIds.length > 0

  if (sameSelection) {
    const savedEventSet = new Set(store.selectedEventIds)
    const matchedSubjects = subjectOptions.value
      .filter((subj) => subj.eventIds.some((id) => savedEventSet.has(id)))
      .map((subj) => subj.id)
    if (matchedSubjects.length > 0) {
      selectedSubjectIds.value = new Set(matchedSubjects)
      return
    }
  }

  applyMandatoryDefaults()
}

async function loadCandidateForSelection(preserveIfSameGroup = false) {
  if (!selectedGroupId.value) {
    candidateSchedule.value = null
    selectedSubjectIds.value = new Set()
    return
  }

  loadingSchedule.value = true
  loadError.value = ''
  submitError.value = ''

  try {
    const data = await store.loadCandidateSchedule(selectedGroupId.value, selectedSubgroup.value)
    candidateSchedule.value = data
    initializeSubjectCheckboxes(preserveIfSameGroup)
  } catch (err) {
    candidateSchedule.value = null
    selectedSubjectIds.value = new Set()
    loadError.value =
      err instanceof Error ? err.message : 'Nu s-au putut încărca disciplinele pentru această grupă.'
  } finally {
    loadingSchedule.value = false
  }
}

function syncYearAndGroupFromProgram() {
  const years = availableYears.value
  if (!years.includes(selectedYear.value)) {
    selectedYear.value = years[0] ?? 0
  }
  syncGroupFromYear()
}

function syncGroupFromYear() {
  const groups = availableGroups.value
  if (!groups.some((g) => g.id === selectedGroupId.value)) {
    selectedGroupId.value = groups[0]?.id ?? ''
  }
  syncSubgroupFromGroup()
}

function syncSubgroupFromGroup() {
  const sgs = availableSubgroups.value
  if (!sgs.includes(selectedSubgroup.value)) {
    selectedSubgroup.value = sgs[0] ?? ''
  }
}

async function onProgramChange() {
  syncYearAndGroupFromProgram()
  await loadCandidateForSelection(false)
}

async function onYearChange() {
  syncGroupFromYear()
  await loadCandidateForSelection(false)
}

async function onGroupChange() {
  syncSubgroupFromGroup()
  await loadCandidateForSelection(false)
}

async function onSubgroupChange() {
  await loadCandidateForSelection(false)
}

async function applyQuickGroup(grp: GroupDto) {
  const spec = store.specializations.find((s) => s.id === grp.specializationId)
  if (spec) {
    selectedProgramKey.value = buildProgramKey(spec)
    selectedYear.value = grp.year
  }
  selectedGroupId.value = grp.id
  syncSubgroupFromGroup()
  await loadCandidateForSelection(false)
}

function onGroupSearchInput() {
  const q = groupSearchQuery.value.trim().toLowerCase()
  if (!q) return
  const exact = store.groups.find(
    (g) => g.id.toLowerCase() === q || g.name.toLowerCase() === q,
  )
  if (exact && exact.id !== selectedGroupId.value) {
    void applyQuickGroup(exact)
  }
}

async function handleConfirm() {
  submitError.value = ''
  if (!activeSpecialization.value || !selectedGroupId.value) {
    submitError.value = 'Selectează specializarea, anul, grupa și semigrupa.'
    return
  }
  if (selectedSubjectIds.value.size === 0) {
    submitError.value = 'Selectează cel puțin o disciplină pentru orar.'
    return
  }
  if (conflicts.value.length > 0) {
    submitError.value = conflicts.value[0]!.message
    return
  }

  saving.value = true
  try {
    await store.saveScheduleSelection({
      specializationId: activeSpecialization.value.id,
      groupId: selectedGroupId.value,
      subgroup: selectedSubgroup.value,
      selectedEventIds: selectedEventIds.value,
      candidateSchedule: candidateSchedule.value ?? undefined,
    })
    emit('completed')
  } catch (err) {
    submitError.value =
      err instanceof Error ? err.message : 'Nu s-a putut salva selecția orarului.'
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  await store.ensureLoaded()

  // Initializare ierarhica din preferinta curenta sau primul program disponibil
  const initialSpec =
    store.specializations.find((s) => s.id === store.selectedSpecializationId) ??
    store.specializations[0]

  if (initialSpec) {
    selectedProgramKey.value = buildProgramKey(initialSpec)
    selectedYear.value = initialSpec.year
  } else if (programOptions.value[0]) {
    selectedProgramKey.value = programOptions.value[0].key
    selectedYear.value = availableYears.value[0] ?? 0
  }

  const initialGroup = store.groups.find((g) => g.id === store.selectedGroupId)
  if (initialGroup) {
    const grpSpec = store.specializations.find((s) => s.id === initialGroup.specializationId)
    if (grpSpec) {
      selectedProgramKey.value = buildProgramKey(grpSpec)
      selectedYear.value = initialGroup.year
    }
    selectedGroupId.value = initialGroup.id
  } else {
    syncGroupFromYear()
  }

  if (
    store.selectedSubgroup &&
    availableSubgroups.value.includes(store.selectedSubgroup)
  ) {
    selectedSubgroup.value = store.selectedSubgroup
  } else {
    syncSubgroupFromGroup()
  }

  if (selectedGroupId.value) {
    await loadCandidateForSelection(props.isEditMode)
  }
})
</script>

<style scoped>
.wizard-root {
  min-height: 100%;
  padding: 1.25rem 0.25rem 2.5rem;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.wizard-topbar {
  width: 100%;
  max-width: 520px;
  display: flex;
  align-items: center;
  gap: 0.75rem;
  margin-bottom: 0.75rem;
}

.wizard-back-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2.25rem;
  height: 2.25rem;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-main);
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.wizard-back-btn:hover {
  background: var(--color-surface-hover);
}

.wizard-topbar-title {
  font-size: 0.92rem;
  font-weight: 600;
  color: var(--color-text-secondary);
}

.wizard-container {
  width: 100%;
  max-width: 520px;
  display: flex;
  flex-direction: column;
  gap: 1.35rem;
}

.wizard-block {
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}

.wizard-heading {
  margin: 0;
  text-align: center;
  font-size: 1.28rem;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--color-text-main);
}

.wizard-subheading {
  margin: 0;
  text-align: center;
  font-size: 0.94rem;
  font-weight: 500;
  color: var(--color-text-secondary);
}

.search-box {
  position: relative;
  display: flex;
  align-items: center;
}

.search-icon {
  position: absolute;
  left: 0.9rem;
  color: var(--color-text-tertiary);
  pointer-events: none;
}

.search-input {
  width: 100%;
  padding: 0.75rem 2.3rem 0.75rem 2.4rem;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-main);
  font-family: inherit;
  font-size: 0.96rem;
  font-weight: 600;
  text-align: center;
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.search-input:focus {
  border-color: var(--color-accent);
  box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.16);
}

.search-clear {
  position: absolute;
  right: 0.75rem;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.5rem;
  height: 1.5rem;
  border: none;
  border-radius: var(--radius-full);
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
  cursor: pointer;
}

.search-suggestions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 0.45rem;
}

.suggestion-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  padding: 0.35rem 0.7rem;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-main);
  font-size: 0.78rem;
  cursor: pointer;
  transition: all 0.15s ease;
}

.suggestion-pill span {
  color: var(--color-text-tertiary);
}

.suggestion-pill.active,
.suggestion-pill:hover {
  border-color: var(--color-accent);
  background: var(--badge-social-bg);
}

.cascade-card,
.subjects-card {
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  overflow: hidden;
  box-shadow: var(--shadow-subtle);
}

.cascade-row {
  display: flex;
  flex-direction: column;
  gap: 0.15rem;
  padding: 0.65rem 1rem;
  border-bottom: 1px solid var(--color-border);
}

.cascade-row:last-child {
  border-bottom: none;
}

.cascade-label {
  font-size: 0.72rem;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--color-text-tertiary);
}

.cascade-select-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.cascade-select {
  width: 100%;
  appearance: none;
  border: none;
  background: transparent;
  padding: 0.25rem 1.75rem 0.25rem 0;
  font-family: inherit;
  font-size: 0.94rem;
  font-weight: 500;
  color: var(--color-text-main);
  cursor: pointer;
  outline: none;
}

.cascade-select:disabled {
  color: var(--color-text-tertiary);
  cursor: not-allowed;
}

.select-chevron {
  position: absolute;
  right: 0.15rem;
  color: var(--color-text-tertiary);
  pointer-events: none;
}

.subjects-header {
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
}

.reset-mandatory-btn {
  position: absolute;
  right: 0;
  border: none;
  background: transparent;
  color: var(--color-accent);
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
  padding: 0.25rem 0.4rem;
}

.reset-mandatory-btn:hover {
  text-decoration: underline;
}

.subjects-caption {
  margin: 0;
  text-align: center;
  font-size: 0.8rem;
  line-height: 1.45;
  color: var(--color-text-secondary);
}

.subjects-card {
  max-height: 360px;
  overflow-y: auto;
}

.subject-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.85rem;
  padding: 0.78rem 1rem;
  border-bottom: 1px solid var(--color-border);
  cursor: pointer;
  transition: background-color 0.12s ease;
}

.subject-row:last-child {
  border-bottom: none;
}

.subject-row:hover {
  background: var(--color-surface-hover);
}

.subject-row.checked {
  background: var(--color-bg);
}

.subject-info {
  display: flex;
  flex-direction: column;
  gap: 0.22rem;
  min-width: 0;
}

.subject-title {
  font-size: 0.9rem;
  font-weight: 500;
  color: var(--color-text-main);
  line-height: 1.3;
}

.subject-meta {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  font-size: 0.72rem;
}

.subject-tag {
  padding: 0.1rem 0.45rem;
  border-radius: var(--radius-full);
  font-weight: 600;
}

.tag-mandatory {
  background: var(--badge-social-bg);
  color: var(--badge-social-text);
}

.tag-optional {
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
}

.subject-count {
  color: var(--color-text-tertiary);
}

.subject-checkbox {
  width: 1.15rem;
  height: 1.15rem;
  flex-shrink: 0;
  accent-color: var(--color-primary);
  cursor: pointer;
}

.state-box {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.6rem;
  padding: 1.25rem;
  border-radius: var(--radius-md);
  border: 1px dashed var(--color-border-dark);
  color: var(--color-text-secondary);
  font-size: 0.86rem;
}

.loader-dot {
  width: 0.6rem;
  height: 0.6rem;
  border-radius: var(--radius-full);
  background: var(--color-accent);
  animation: pulseDot 1s infinite ease-in-out;
}

@keyframes pulseDot {
  0%, 100% { opacity: 0.35; transform: scale(0.85); }
  50% { opacity: 1; transform: scale(1.1); }
}

.alert-box {
  display: flex;
  align-items: flex-start;
  gap: 0.6rem;
  padding: 0.85rem 1rem;
  border-radius: var(--radius-md);
  font-size: 0.84rem;
}

.alert-danger {
  background: var(--badge-lab-bg);
  border: 1px solid var(--badge-lab-border);
  color: var(--badge-lab-text);
}

.conflict-content {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
}

.conflict-sub {
  margin: 0;
  font-size: 0.78rem;
}

.conflict-list {
  margin: 0.15rem 0 0;
  padding-left: 1.1rem;
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  font-size: 0.78rem;
}

.wizard-actions {
  display: flex;
  justify-content: center;
  padding-top: 0.35rem;
}

.choose-btn {
  min-width: 150px;
  border-radius: var(--radius-full);
  padding-left: 2rem;
  padding-right: 2rem;
  font-weight: 600;
}

.shrink-0 {
  flex-shrink: 0;
  margin-top: 2px;
}
</style>
