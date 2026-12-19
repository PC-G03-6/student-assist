<template>
  <Teleport to="body">
    <div
      v-if="modelValue"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Orar custom"
      @click.self="closeModal"
    >
      <div class="modal-sheet">
        <!-- Zona fixa sus: handle + titlu + tab-uri -->
        <div class="modal-top">
          <div class="sheet-handle" aria-hidden="true" />
          <div class="modal-header">
            <div class="modal-heading">
              <h2 class="modal-title">Orar custom</h2>
              <p class="modal-sub">
                Alege ore specifice din orarul grupei sau gestionează ore proprii.
              </p>
            </div>
            <button
              type="button"
              class="modal-close-btn"
              aria-label="Închide"
              @click="closeModal"
            >
              <X :size="18" />
            </button>
          </div>

          <div class="modal-tabs" role="tablist" aria-label="Secțiuni orar custom">
            <button
              type="button"
              role="tab"
              class="tab-btn"
              :class="{ active: activeTab === 'official' }"
              :aria-selected="activeTab === 'official'"
              @click="activeTab = 'official'"
            >
              Ore din orar ({{ draftEventIds.size }})
            </button>
            <button
              type="button"
              role="tab"
              class="tab-btn"
              :class="{ active: activeTab === 'custom' }"
              :aria-selected="activeTab === 'custom'"
              @click="activeTab = 'custom'"
            >
              Ore proprii ({{ scheduleStore.customClasses.length }})
            </button>
          </div>
        </div>

        <!-- Zona cu scroll unic -->
        <div class="modal-body">
          <!-- TAB 1: Ore individuale din orarul oficial -->
          <div v-if="activeTab === 'official'" class="tab-panel">
            <div class="search-input-wrap">
              <Search :size="15" :stroke-width="2.2" class="search-ico" />
              <input
                v-model="officialSearch"
                type="text"
                class="text-input search-field"
                placeholder="Caută disciplină, sală, profesor..."
              />
              <button
                v-if="officialSearch"
                type="button"
                class="search-clear-btn"
                aria-label="Șterge căutarea"
                @click="officialSearch = ''"
              >
                <X :size="14" />
              </button>
            </div>

            <div class="official-filters-row">
              <div class="day-filter-pills" role="group" aria-label="Filtrare după zi">
                <button
                  v-for="opt in officialDayFilters"
                  :key="opt.value"
                  type="button"
                  class="filter-pill"
                  :class="{ active: officialDayFilter === opt.value }"
                  @click="officialDayFilter = opt.value"
                >
                  {{ opt.label }}
                </button>
              </div>

              <button
                type="button"
                class="filter-pill selected-toggle"
                :class="{ active: onlySelectedOfficial }"
                :aria-pressed="onlySelectedOfficial"
                @click="onlySelectedOfficial = !onlySelectedOfficial"
              >
                Doar selectate
              </button>
            </div>

            <div v-if="!scheduleStore.activeSchedule" class="empty-inline">
              Nu există un orar de grupă încărcat.
            </div>

            <div v-else-if="filteredSubjectGroups.length === 0" class="empty-inline">
              <p class="empty-inline-title">Nicio activitate găsită</p>
              <p class="empty-inline-sub">Încearcă alt termen sau resetează filtrele active.</p>
              <button
                v-if="hasOfficialFilters"
                type="button"
                class="inline-reset-btn"
                @click="resetOfficialFilters"
              >
                Resetează filtrele
              </button>
            </div>

            <div v-else class="activities-list">
              <div
                v-for="group in filteredSubjectGroups"
                :key="group.subjectId"
                class="activity-group"
              >
                <div class="activity-group-header">
                  <span class="activity-group-name">{{ group.subjectName }}</span>
                  <div class="activity-group-meta">
                    <span class="activity-group-count">
                      {{ countSelectedInGroup(group.events) }}/{{ group.events.length }}
                    </span>
                    <button
                      type="button"
                      class="group-toggle-btn"
                      @click="toggleGroupSelection(group.events)"
                    >
                      {{ areAllSelectedInGroup(group.events) ? 'Nimic' : 'Toate' }}
                    </button>
                  </div>
                </div>

                <label
                  v-for="ev in group.events"
                  :key="ev.id"
                  class="activity-row"
                  :class="{
                    selected: draftEventIds.has(ev.id),
                    'has-conflict': conflictingOfficialIds.has(ev.id),
                  }"
                >
                  <input
                    type="checkbox"
                    class="sr-only"
                    :checked="draftEventIds.has(ev.id)"
                    @change="toggleOfficialEvent(ev.id)"
                  />
                  <span
                    class="custom-checkbox"
                    :class="{ checked: draftEventIds.has(ev.id) }"
                    aria-hidden="true"
                  >
                    <Check v-if="draftEventIds.has(ev.id)" :size="12" :stroke-width="3" />
                  </span>

                  <div class="activity-details">
                    <div class="activity-line-1">
                      <span class="type-badge" :class="`type-${mapEventType(ev.type)}`">
                        {{ ev.type }}
                      </span>
                      <span class="time-pill">
                        {{ formatDayLabel(ev.day) }} · {{ ev.startTime }} - {{ ev.endTime }}
                      </span>
                      <span v-if="ev.frequency !== 'all'" class="freq-pill">
                        {{ ev.frequency === 'week1' ? 'S1' : 'S2' }}
                      </span>
                      <span v-if="conflictingOfficialIds.has(ev.id)" class="conflict-tag">
                        Suprapunere
                      </span>
                    </div>
                    <div class="activity-line-2">
                      Sala {{ ev.room.name }} · Formație {{ ev.formation }}
                      <template v-if="ev.teacher.name"> · {{ ev.teacher.name }}</template>
                    </div>
                  </div>
                </label>
              </div>
            </div>
          </div>

          <!-- TAB 2: Ore proprii (Create / Update / Delete) -->
          <div v-else class="tab-panel">
            <div v-if="scheduleStore.customClasses.length > 0" class="existing-custom-list">
              <div class="existing-custom-header">
                <span class="existing-custom-title">Orele tale proprii</span>
                <span class="existing-custom-count">{{ scheduleStore.customClasses.length }}</span>
              </div>

              <div
                v-for="item in scheduleStore.customClasses"
                :key="item.id"
                class="existing-custom-row"
                :class="[`accent-${item.type}`, { editing: editingId === item.id }]"
              >
                <div class="existing-custom-info">
                  <div class="custom-row-top">
                    <strong class="custom-row-subject">{{ item.subject }}</strong>
                    <span v-if="editingId === item.id" class="editing-pill">Se editează</span>
                  </div>
                  <div class="custom-row-meta">
                    <span class="type-badge compact" :class="`type-${item.type}`">
                      {{ item.typeLabel }}
                    </span>
                    <span v-if="item.frequency !== 'all'" class="freq-pill">
                      {{ item.frequency === 'week1' ? 'S1' : 'S2' }}
                    </span>
                    <span class="custom-row-time">
                      {{ formatDayLabel(item.day) }} · {{ item.time }}
                    </span>
                  </div>
                  <div class="custom-row-sub">
                    {{ item.room }}<template v-if="item.building"> · {{ item.building }}</template>
                  </div>
                </div>

                <div class="existing-custom-actions">
                  <button
                    type="button"
                    class="icon-btn"
                    title="Editează ora"
                    aria-label="Editează ora"
                    @click="startEditingCustom(item)"
                  >
                    <Pencil :size="14" />
                  </button>
                  <button
                    type="button"
                    class="icon-btn danger"
                    title="Șterge ora"
                    aria-label="Șterge ora"
                    @click="handleDeleteCustom(item.id)"
                  >
                    <Trash2 :size="14" />
                  </button>
                </div>
              </div>
            </div>

            <form id="custom-class-form" class="custom-form" @submit.prevent="submitCustomForm">
              <div class="form-section-title">
                <span>{{ editingId ? 'Editează ora proprie' : 'Adaugă oră proprie' }}</span>
                <button
                  v-if="editingId"
                  type="button"
                  class="cancel-edit-link"
                  @click="resetCustomForm"
                >
                  Anulează editarea
                </button>
              </div>

              <div class="form-field">
                <label class="field-label" for="cm-subject">Materie / Activitate *</label>
                <input
                  id="cm-subject"
                  v-model="customForm.subject"
                  type="text"
                  class="text-input"
                  placeholder="ex: Pregătire Hackathon / Meditație"
                />
              </div>

              <div class="form-row-2">
                <div class="form-field">
                  <label class="field-label" for="cm-day">Ziua</label>
                  <AppDropdown id="cm-day" v-model="customForm.day" :options="dayOptions" />
                </div>
                <div class="form-field">
                  <label class="field-label" for="cm-type">Tip</label>
                  <AppDropdown id="cm-type" v-model="customForm.type" :options="typeOptions" />
                </div>
              </div>

              <!-- Sloturi rapide UBB -->
              <div class="form-field">
                <div class="field-label-row">
                  <span class="field-label">Intervale rapide</span>
                  <span class="field-hint">
                    {{ formatDayLabel(customForm.day) }} ·
                    {{ customForm.frequency === 'all' ? 'Săptămânal' : customForm.frequency === 'week1' ? 'Săpt. 1' : 'Săpt. 2' }}
                  </span>
                </div>
                <div class="quick-slots-grid" role="group" aria-label="Sloturi orare rapide">
                  <button
                    v-for="slot in quickSlotStates"
                    :key="slot.label"
                    type="button"
                    class="slot-chip"
                    :class="{ active: slot.isSelected, busy: slot.isBusy }"
                    :title="slot.isBusy ? 'Interval ocupat în orar' : `Setează ${slot.start} - ${slot.end}`"
                    @click="selectQuickSlot(slot.start, slot.end)"
                  >
                    {{ slot.label }}
                  </button>
                </div>
              </div>

              <div class="form-row-2 keep-2-cols">
                <div class="form-field">
                  <label class="field-label" for="cm-start">Ora start</label>
                  <input id="cm-start" v-model="customForm.startTime" type="time" class="text-input" />
                </div>
                <div class="form-field">
                  <label class="field-label" for="cm-end">Ora final</label>
                  <input id="cm-end" v-model="customForm.endTime" type="time" class="text-input" />
                </div>
              </div>

              <div class="form-row-2">
                <div class="form-field">
                  <label class="field-label" for="cm-building">Clădire / Locație</label>
                  <AppDropdown
                    v-if="scheduleStore.buildings.length > 0"
                    id="cm-building"
                    v-model="customForm.building"
                    :options="buildingOptions"
                  />
                  <input
                    v-else
                    id="cm-building"
                    v-model="customForm.building"
                    type="text"
                    class="text-input"
                    placeholder="ex: Clădirea FSEGA / Online"
                  />
                </div>
                <div class="form-field">
                  <label class="field-label" for="cm-room">Sală *</label>
                  <input
                    id="cm-room"
                    v-model="customForm.room"
                    type="text"
                    class="text-input"
                    placeholder="ex: L320"
                  />
                </div>
              </div>

              <div
                v-if="scheduleStore.buildings.length > 0 && customForm.building === CUSTOM_BUILDING_VALUE"
                class="form-field"
              >
                <label class="field-label" for="cm-building-custom">Nume locație / Online</label>
                <input
                  id="cm-building-custom"
                  v-model="customBuildingName"
                  type="text"
                  class="text-input"
                  placeholder="ex: Online, Cămin Hașdeu..."
                />
              </div>

              <div class="form-row-2">
                <div class="form-field">
                  <label class="field-label" for="cm-freq">Frecvență</label>
                  <AppDropdown id="cm-freq" v-model="customForm.frequency" :options="frequencyOptions" />
                </div>
                <div class="form-field">
                  <label class="field-label" for="cm-teacher">Profesor (opțional)</label>
                  <input
                    id="cm-teacher"
                    v-model="customForm.teacher"
                    type="text"
                    class="text-input"
                    placeholder="ex: Conf. Popescu"
                  />
                </div>
              </div>
            </form>
          </div>
        </div>

        <!-- Zona fixa jos: conflicte / erori + actiuni -->
        <div class="modal-footer">
          <template v-if="activeTab === 'official'">
            <div v-if="officialConflicts.length > 0" class="conflict-alert" role="alert">
              <AlertTriangle :size="15" class="shrink-0" />
              <div class="conflict-copy">
                <strong>Suprapunere detectată ({{ officialConflicts.length }})</strong>
                <ul>
                  <li v-for="(c, idx) in officialConflicts" :key="idx">{{ c.message }}</li>
                </ul>
              </div>
            </div>

            <p v-else-if="officialError" class="form-error" role="alert">
              {{ officialError }}
            </p>

            <div class="footer-bar">
              <div class="footer-summary">
                <span class="footer-count">
                  {{ draftEventIds.size }} {{ draftEventIds.size === 1 ? 'oră selectată' : 'ore selectate' }}
                </span>
                <button
                  v-if="hasOfficialChanges"
                  type="button"
                  class="footer-reset-link"
                  @click="resetOfficialDraft"
                >
                  Resetează
                </button>
              </div>

              <div class="modal-actions">
                <AppButton variant="secondary" @click="closeModal">Anulează</AppButton>
                <AppButton
                  variant="primary"
                  :disabled="
                    savingOfficial ||
                    officialConflicts.length > 0 ||
                    !hasOfficialChanges ||
                    draftEventIds.size === 0
                  "
                  @click="saveOfficialEvents"
                >
                  {{ savingOfficial ? 'Se actualizează...' : 'Actualizează orarul' }}
                </AppButton>
              </div>
            </div>
          </template>

          <template v-else>
            <div v-if="customPreviewConflicts.length > 0" class="conflict-alert" role="alert">
              <AlertTriangle :size="15" class="shrink-0" />
              <div class="conflict-copy">
                <strong>Interval în conflict</strong>
                <p>{{ customPreviewConflicts[0]!.message }}</p>
              </div>
            </div>

            <p v-else-if="isTimeRangeInvalid" class="form-error" role="alert">
              Ora de final trebuie să fie după ora de start.
            </p>

            <p v-else-if="customFormError" class="form-error" role="alert">
              {{ customFormError }}
            </p>

            <div class="modal-actions align-end">
              <AppButton variant="secondary" @click="closeModal">Închide</AppButton>
              <AppButton
                variant="primary"
                type="submit"
                form="custom-class-form"
                :disabled="customPreviewConflicts.length > 0 || isTimeRangeInvalid"
              >
                {{ editingId ? 'Actualizează ora' : 'Adaugă ora' }}
              </AppButton>
            </div>
          </template>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, onUnmounted, reactive, ref, watch } from 'vue'
import { AlertTriangle, Check, Pencil, Search, Trash2, X } from 'lucide-vue-next'
import AppButton from '../ui/AppButton.vue'
import AppDropdown from '../ui/AppDropdown.vue'
import { useScheduleStore } from '../../stores/scheduleStore'
import type {
  CustomClassEvent,
  EventType,
  Frequency,
  ScheduleEventDto,
} from '../../types/schedule'
import {
  detectScheduleConflicts,
  findConflictsForCandidate,
  groupEventsBySubject,
  normalizeWeekday,
  parseTimeRangeMinutes,
  scheduleDtoToTimeSlot,
  type TimeSlotEvent,
} from '../../utils/scheduleConflicts'

const CUSTOM_BUILDING_VALUE = '__custom__'

const UBB_TIME_SLOTS = [
  { start: '08:00', end: '10:00', label: '08–10' },
  { start: '10:00', end: '12:00', label: '10–12' },
  { start: '12:00', end: '14:00', label: '12–14' },
  { start: '14:00', end: '16:00', label: '14–16' },
  { start: '16:00', end: '18:00', label: '16–18' },
  { start: '18:00', end: '20:00', label: '18–20' },
] as const

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    defaultDay?: string
    initialTab?: 'official' | 'custom'
    editingCustomClass?: CustomClassEvent | null
  }>(),
  {
    defaultDay: 'Luni',
    initialTab: 'official',
    editingCustomClass: null,
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  saved: [day?: string]
}>()

const scheduleStore = useScheduleStore()
const days = ['Luni', 'Marti', 'Miercuri', 'Joi', 'Vineri']

const dayOptions = [
  { value: 'Luni', label: 'Luni' },
  { value: 'Marti', label: 'Marți' },
  { value: 'Miercuri', label: 'Miercuri' },
  { value: 'Joi', label: 'Joi' },
  { value: 'Vineri', label: 'Vineri' },
]

const officialDayFilters = [
  { value: 'all', label: 'Toate' },
  { value: '1', label: 'Luni' },
  { value: '2', label: 'Marți' },
  { value: '3', label: 'Miercuri' },
  { value: '4', label: 'Joi' },
  { value: '5', label: 'Vineri' },
]

const typeOptions: { value: EventType; label: string }[] = [
  { value: 'course', label: 'Curs' },
  { value: 'seminar', label: 'Seminar' },
  { value: 'lab', label: 'Laborator' },
]

const frequencyOptions: { value: Frequency; label: string }[] = [
  { value: 'all', label: 'Săptămânal' },
  { value: 'week1', label: 'Săpt. 1' },
  { value: 'week2', label: 'Săpt. 2' },
]

const buildingOptions = computed(() => [
  ...scheduleStore.buildings.map((b) => ({ value: b.name, label: b.name })),
  { value: CUSTOM_BUILDING_VALUE, label: 'Altă locație / Online' },
])

const typeLabels: Record<EventType, string> = {
  course: 'Curs',
  seminar: 'Seminar',
  lab: 'Laborator',
}

function normalizeAscii(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

function mapEventType(rawType: string): EventType {
  const normalized = normalizeAscii(rawType)
  if (normalized.includes('seminar')) return 'seminar'
  if (normalized.includes('lab')) return 'lab'
  return 'course'
}

function formatDayLabel(day: string): string {
  const idx = normalizeWeekday(day)
  if (idx === 2) return 'Marți'
  return day
}

function padTime(value: string): string {
  const trimmed = value.trim()
  const match = trimmed.match(/^(\d{1,2}):(\d{2})$/)
  if (!match) return '10:00'
  return `${match[1]!.padStart(2, '0')}:${match[2]!}`
}

const activeTab = ref<'official' | 'custom'>('official')
const officialSearch = ref('')
const officialDayFilter = ref('all')
const onlySelectedOfficial = ref(false)
const draftEventIds = ref<Set<string>>(new Set())
const savingOfficial = ref(false)
const officialError = ref('')

const editingId = ref<string | null>(null)
const customFormError = ref('')
const customBuildingName = ref('')
const customForm = reactive({
  subject: '',
  day: 'Luni',
  startTime: '10:00',
  endTime: '12:00',
  type: 'lab' as EventType,
  frequency: 'all' as Frequency,
  building: 'Cladirea FSEGA',
  room: '',
  teacher: '',
})

function handleKeyDown(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  if (document.querySelector('.dropdown-menu')) return
  closeModal()
}

function attachKeyListener() {
  document.addEventListener('keydown', handleKeyDown)
}

function detachKeyListener() {
  document.removeEventListener('keydown', handleKeyDown)
}

onUnmounted(() => {
  detachKeyListener()
})

function resetOfficialFilters() {
  officialSearch.value = ''
  officialDayFilter.value = 'all'
  onlySelectedOfficial.value = false
}

function resetOfficialDraft() {
  officialError.value = ''
  draftEventIds.value = new Set(scheduleStore.selectedEventIds)
}

function resetCustomForm() {
  editingId.value = null
  customFormError.value = ''
  customBuildingName.value = ''
  customForm.subject = ''
  customForm.day = days.includes(props.defaultDay) ? props.defaultDay : 'Luni'
  customForm.startTime = '10:00'
  customForm.endTime = '12:00'
  customForm.type = 'lab'
  customForm.frequency = 'all'
  customForm.building = scheduleStore.buildings[0]?.name ?? 'Cladirea FSEGA'
  customForm.room = ''
  customForm.teacher = ''
}

function startEditingCustom(item: CustomClassEvent) {
  editingId.value = item.id
  customFormError.value = ''
  customForm.subject = item.subject
  customForm.day = item.day
  const parts = item.time.split('-').map((p) => p.trim())
  customForm.startTime = padTime(parts[0] || '10:00')
  customForm.endTime = padTime(parts[1] || '12:00')
  customForm.type = item.type
  customForm.frequency = item.frequency
  const knownBuilding = scheduleStore.buildings.some((b) => b.name === item.building)
  if (scheduleStore.buildings.length > 0 && !knownBuilding) {
    customForm.building = CUSTOM_BUILDING_VALUE
    customBuildingName.value = item.building
  } else {
    customForm.building = item.building
    customBuildingName.value = ''
  }
  customForm.room = item.room
  customForm.teacher = item.teacher
  activeTab.value = 'custom'
}

watch(
  () => props.modelValue,
  (isOpen) => {
    if (!isOpen) {
      detachKeyListener()
      return
    }
    attachKeyListener()
    officialError.value = ''
    resetOfficialFilters()
    draftEventIds.value = new Set(scheduleStore.selectedEventIds)

    if (props.editingCustomClass) {
      startEditingCustom(props.editingCustomClass)
    } else {
      resetCustomForm()
      activeTab.value = props.initialTab
    }
  },
)

const subjectGroups = computed(() => {
  const events = scheduleStore.activeSchedule?.events ?? []
  return groupEventsBySubject(events)
})

const hasOfficialFilters = computed(
  () =>
    officialSearch.value.trim().length > 0 ||
    officialDayFilter.value !== 'all' ||
    onlySelectedOfficial.value,
)

const filteredSubjectGroups = computed(() => {
  const q = normalizeAscii(officialSearch.value)
  const dayFilterNum = officialDayFilter.value === 'all' ? 0 : Number(officialDayFilter.value)

  return subjectGroups.value
    .map((group) => {
      const subjectMatches = q.length > 0 && normalizeAscii(group.subjectName).includes(q)
      const matchingEvents = group.events.filter((ev) => {
        if (onlySelectedOfficial.value && !draftEventIds.value.has(ev.id)) {
          return false
        }
        if (dayFilterNum !== 0) {
          const evDayNum =
            ev.dayIndex && ev.dayIndex >= 1 && ev.dayIndex <= 7
              ? ev.dayIndex
              : normalizeWeekday(ev.day)
          if (evDayNum !== dayFilterNum) {
            return false
          }
        }
        if (!q || subjectMatches) return true
        return (
          normalizeAscii(ev.day).includes(q) ||
          normalizeAscii(ev.type).includes(q) ||
          normalizeAscii(ev.formation).includes(q) ||
          normalizeAscii(ev.room.name).includes(q) ||
          normalizeAscii(ev.teacher.name).includes(q)
        )
      })
      return matchingEvents.length > 0 ? { ...group, events: matchingEvents } : null
    })
    .filter((g): g is NonNullable<typeof g> => g !== null)
})

const hasOfficialChanges = computed(() => {
  const saved = new Set(scheduleStore.selectedEventIds)
  if (draftEventIds.value.size !== saved.size) return true
  for (const id of draftEventIds.value) {
    if (!saved.has(id)) return true
  }
  return false
})

function countSelectedInGroup(events: ScheduleEventDto[]): number {
  return events.filter((e) => draftEventIds.value.has(e.id)).length
}

function areAllSelectedInGroup(events: ScheduleEventDto[]): boolean {
  return events.length > 0 && events.every((e) => draftEventIds.value.has(e.id))
}

function toggleGroupSelection(events: ScheduleEventDto[]) {
  officialError.value = ''
  const next = new Set(draftEventIds.value)
  if (areAllSelectedInGroup(events)) {
    for (const ev of events) {
      next.delete(ev.id)
    }
  } else {
    for (const ev of events) {
      next.add(ev.id)
    }
  }
  draftEventIds.value = next
}

function toggleOfficialEvent(eventId: string) {
  officialError.value = ''
  const next = new Set(draftEventIds.value)
  if (next.has(eventId)) {
    next.delete(eventId)
  } else {
    next.add(eventId)
  }
  draftEventIds.value = next
}

const officialConflicts = computed(() => {
  const sched = scheduleStore.activeSchedule
  if (!sched) return []
  const pickedEvents: TimeSlotEvent[] = sched.events
    .filter((e) => draftEventIds.value.has(e.id))
    .map(scheduleDtoToTimeSlot)

  const customSlots: TimeSlotEvent[] = scheduleStore.customClasses.map((c) => ({
    id: c.id,
    subject: c.subject,
    typeLabel: c.typeLabel,
    type: c.type,
    day: c.day,
    dayIndex: c.dayIndex,
    time: c.time,
    frequency: c.frequency,
  }))

  return detectScheduleConflicts([...pickedEvents, ...customSlots])
})

const conflictingOfficialIds = computed(() => {
  const ids = new Set<string>()
  for (const c of officialConflicts.value) {
    ids.add(c.firstEventId)
    ids.add(c.secondEventId)
  }
  return ids
})

const quickSlotStates = computed(() =>
  UBB_TIME_SLOTS.map((slot) => {
    const conflicts = findConflictsForCandidate(
      {
        id: editingId.value ?? 'preview-slot',
        subject: 'Slot',
        typeLabel: typeLabels[customForm.type],
        type: customForm.type,
        day: customForm.day,
        time: `${slot.start} - ${slot.end}`,
        frequency: customForm.frequency,
      },
      scheduleStore.allClasses,
    )
    return {
      ...slot,
      isSelected: customForm.startTime === slot.start && customForm.endTime === slot.end,
      isBusy: conflicts.length > 0,
    }
  }),
)

function selectQuickSlot(start: string, end: string) {
  customForm.startTime = start
  customForm.endTime = end
  customFormError.value = ''
}

const isTimeRangeInvalid = computed(
  () => parseTimeRangeMinutes(`${customForm.startTime} - ${customForm.endTime}`) === null,
)

const customPreviewConflicts = computed(() => {
  if (!props.modelValue || activeTab.value !== 'custom') return []
  if (isTimeRangeInvalid.value) return []
  return findConflictsForCandidate(
    {
      id: editingId.value ?? 'preview-custom',
      subject: customForm.subject.trim() || 'Oră custom',
      typeLabel: typeLabels[customForm.type],
      type: customForm.type,
      day: customForm.day,
      time: `${customForm.startTime} - ${customForm.endTime}`,
      frequency: customForm.frequency,
    },
    scheduleStore.allClasses,
  )
})

function closeModal() {
  emit('update:modelValue', false)
}

async function saveOfficialEvents() {
  officialError.value = ''
  if (!scheduleStore.activeSchedule) return
  if (draftEventIds.value.size === 0 && scheduleStore.customClasses.length === 0) {
    officialError.value = 'Păstrează cel puțin o oră în orar.'
    return
  }
  if (officialConflicts.value.length > 0) {
    officialError.value = officialConflicts.value[0]!.message
    return
  }

  savingOfficial.value = true
  try {
    await scheduleStore.saveScheduleSelection({
      specializationId:
        scheduleStore.selectedSpecializationId || scheduleStore.activeSchedule.specialization.id,
      groupId: scheduleStore.activeSchedule.group.id,
      subgroup: scheduleStore.selectedSubgroup,
      selectedEventIds: Array.from(draftEventIds.value),
      candidateSchedule: scheduleStore.activeSchedule,
    })
    emit('saved')
    closeModal()
  } catch (err) {
    officialError.value =
      err instanceof Error ? err.message : 'Nu s-a putut actualiza selecția de ore.'
  } finally {
    savingOfficial.value = false
  }
}

function submitCustomForm() {
  customFormError.value = ''
  if (!customForm.subject.trim()) {
    customFormError.value = 'Introdu numele materiei.'
    return
  }
  if (!customForm.room.trim()) {
    customFormError.value = 'Introdu sala (ex: L320, 2/I).'
    return
  }
  if (isTimeRangeInvalid.value) {
    customFormError.value = 'Ora de final trebuie să fie după ora de start.'
    return
  }

  const resolvedBuilding =
    scheduleStore.buildings.length > 0 && customForm.building === CUSTOM_BUILDING_VALUE
      ? customBuildingName.value.trim() || 'Online'
      : customForm.building.trim() || 'Online'

  const payload = {
    day: customForm.day,
    time: `${customForm.startTime} - ${customForm.endTime}`,
    type: customForm.type,
    typeLabel: typeLabels[customForm.type],
    subject: customForm.subject.trim(),
    room: customForm.room.trim(),
    building: resolvedBuilding,
    teacher: customForm.teacher.trim() || 'Activitate custom student',
    frequency: customForm.frequency,
  }

  const result = editingId.value
    ? scheduleStore.updateCustomClass(editingId.value, payload)
    : scheduleStore.addCustomClass(payload)

  if (!result.ok) {
    customFormError.value = result.error
    return
  }

  const chosenDay = customForm.day
  resetCustomForm()
  emit('saved', chosenDay)
  closeModal()
}

function handleDeleteCustom(id: string) {
  scheduleStore.removeCustomClass(id)
  if (editingId.value === id) {
    resetCustomForm()
  }
}
</script>

<style scoped>
.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

.modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1200;
  background: var(--backdrop-bg);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
}

.modal-sheet {
  width: 100%;
  max-width: 640px;
  max-height: 88vh;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  padding: 0;
  box-shadow: var(--shadow-floating);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.modal-top {
  padding: 18px 20px 14px;
  border-bottom: 1px solid var(--color-border-subtle);
  display: flex;
  flex-direction: column;
  gap: 14px;
  flex-shrink: 0;
}

.sheet-handle {
  display: none;
  width: 36px;
  height: 4px;
  border-radius: var(--radius-full);
  background: var(--color-border-dark);
  margin: 0 auto 2px;
  flex-shrink: 0;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.modal-heading {
  min-width: 0;
}

.modal-title {
  margin: 0;
  font-size: 1.12rem;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--color-text-main);
}

.modal-sub {
  margin: 3px 0 0;
  font-size: 0.8rem;
  color: var(--color-text-muted);
}

.modal-close-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: var(--radius-full);
  border: none;
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
  cursor: pointer;
  flex-shrink: 0;
  transition: transform 0.12s ease, background-color 0.15s ease, color 0.15s ease;
}

.modal-close-btn:active {
  transform: scale(0.92);
}

@media (hover: hover) {
  .modal-close-btn:hover {
    color: var(--color-text-main);
    background: var(--color-border);
  }
}

.modal-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 3px;
  padding: 3px;
  border-radius: var(--radius-md);
  background: var(--color-track-bg);
  border: 1px solid var(--color-border);
}

.tab-btn {
  border: none;
  min-height: 38px;
  border-radius: calc(var(--radius-md) - 3px);
  padding: 8px 10px;
  font-family: inherit;
  font-size: 0.82rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  background: transparent;
  cursor: pointer;
  transition: transform 0.14s ease, background-color 0.15s ease, color 0.15s ease;
}

.tab-btn:active {
  transform: scale(0.97);
}

.tab-btn.active {
  background: var(--color-surface);
  color: var(--color-text-main);
  font-weight: 700;
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.1);
}

.modal-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  padding: 14px 20px;
}

.tab-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* Search & filter controls (Tab 1) */
.search-input-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.search-ico {
  position: absolute;
  left: 11px;
  color: var(--color-text-tertiary);
  pointer-events: none;
}

.search-field {
  padding-left: 34px;
  padding-right: 34px;
  border-radius: var(--radius-full);
}

.search-clear-btn {
  position: absolute;
  right: 6px;
  width: 28px;
  height: 28px;
  border: none;
  border-radius: var(--radius-full);
  background: transparent;
  color: var(--color-text-muted);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

@media (hover: hover) {
  .search-clear-btn:hover {
    background: var(--color-surface-hover);
    color: var(--color-text-main);
  }
}

.official-filters-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.day-filter-pills {
  display: flex;
  gap: 6px;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: none;
  padding: 1px 0;
}

.day-filter-pills::-webkit-scrollbar {
  display: none;
}

.filter-pill {
  flex-shrink: 0;
  min-height: 30px;
  padding: 4px 10px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border);
  background: var(--color-bg);
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.74rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: transform 0.12s ease, background-color 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.filter-pill:active {
  transform: scale(0.96);
}

@media (hover: hover) {
  .filter-pill:hover:not(.active) {
    border-color: var(--color-border-dark);
    color: var(--color-text-main);
  }
}

.filter-pill.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-text-inverse);
}

.selected-toggle.active {
  background: var(--color-selected-bg);
  border-color: var(--color-selected-border);
  color: var(--color-text-main);
}

/* Official activity groups */
.activities-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.activity-group {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  overflow: hidden;
  background: var(--color-surface);
}

.activity-group-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  background: var(--color-bg);
  border-bottom: 1px solid var(--color-border-subtle);
}

.activity-group-name {
  font-size: 0.83rem;
  font-weight: 700;
  color: var(--color-text-main);
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.activity-group-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.activity-group-count {
  font-size: 0.72rem;
  font-weight: 600;
  color: var(--color-text-muted);
  font-variant-numeric: tabular-nums;
}

.group-toggle-btn {
  border: none;
  background: transparent;
  padding: 2px 6px;
  border-radius: var(--radius-xs);
  font-family: inherit;
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--color-text-secondary);
  cursor: pointer;
  transition: background-color 0.14s ease, color 0.14s ease;
}

@media (hover: hover) {
  .group-toggle-btn:hover {
    background: var(--color-surface-hover);
    color: var(--color-text-main);
  }
}

.activity-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border-subtle);
  cursor: pointer;
  transition: background-color 0.12s ease;
}

.activity-row:last-child {
  border-bottom: none;
}

@media (hover: hover) {
  .activity-row:hover {
    background: var(--color-surface-hover);
  }
}

.activity-row.selected {
  background: var(--color-bg);
}

.activity-row.has-conflict {
  background: var(--badge-lab-bg);
  border-bottom-color: var(--badge-lab-border);
}

.custom-checkbox {
  width: 18px;
  height: 18px;
  margin-top: 2px;
  border-radius: 5px;
  border: 1.5px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-inverse);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: background-color 0.14s ease, border-color 0.14s ease;
}

.custom-checkbox.checked {
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.activity-details {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  flex: 1;
}

.activity-line-1 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 0.8rem;
}

.type-badge {
  display: inline-flex;
  align-items: center;
  padding: 2px 7px;
  border-radius: var(--radius-xs);
  font-size: 0.7rem;
  font-weight: 700;
  border: 1px solid transparent;
}

.type-badge.compact {
  padding: 1px 6px;
  font-size: 0.68rem;
}

.type-badge.type-course {
  background: var(--badge-curs-bg);
  color: var(--badge-curs-text);
  border-color: var(--badge-curs-border);
}

.type-badge.type-seminar {
  background: var(--badge-seminar-bg);
  color: var(--badge-seminar-text);
  border-color: var(--badge-seminar-border);
}

.type-badge.type-lab {
  background: var(--badge-lab-bg);
  color: var(--badge-lab-text);
  border-color: var(--badge-lab-border);
}

.time-pill {
  color: var(--color-text-main);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.freq-pill {
  font-size: 0.68rem;
  font-weight: 700;
  padding: 1px 6px;
  border-radius: var(--radius-full);
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  color: var(--color-text-secondary);
}

.conflict-tag {
  font-size: 0.68rem;
  font-weight: 700;
  padding: 1px 6px;
  border-radius: var(--radius-full);
  background: var(--color-surface);
  border: 1px solid var(--badge-lab-border);
  color: var(--badge-lab-text);
}

.activity-line-2 {
  font-size: 0.74rem;
  color: var(--color-text-muted);
}

/* Tab 2: Existing custom classes */
.existing-custom-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  border-radius: var(--radius-md);
  background: var(--color-bg);
  border: 1px solid var(--color-border);
}

.existing-custom-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.existing-custom-title {
  font-size: 0.72rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: var(--color-text-muted);
}

.existing-custom-count {
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--color-text-tertiary);
  font-variant-numeric: tabular-nums;
}

.existing-custom-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
}

.existing-custom-row.accent-course {
  border-left: 3px solid var(--accent-course);
}

.existing-custom-row.accent-seminar {
  border-left: 3px solid var(--accent-seminar);
}

.existing-custom-row.accent-lab {
  border-left: 3px solid var(--accent-lab);
}

.existing-custom-row.editing {
  background: var(--color-surface-hover);
  border-top-color: var(--color-border-dark);
  border-right-color: var(--color-border-dark);
  border-bottom-color: var(--color-border-dark);
}

.existing-custom-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  flex: 1;
}

.custom-row-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.custom-row-subject {
  font-size: 0.86rem;
  font-weight: 700;
  color: var(--color-text-main);
  line-height: 1.25;
}

.editing-pill {
  font-size: 0.66rem;
  font-weight: 700;
  padding: 1px 7px;
  border-radius: var(--radius-full);
  background: var(--color-selected-bg);
  color: var(--color-text-main);
}

.custom-row-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.custom-row-time {
  font-size: 0.74rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  font-variant-numeric: tabular-nums;
}

.custom-row-sub {
  font-size: 0.73rem;
  color: var(--color-text-muted);
}

.existing-custom-actions {
  display: flex;
  gap: 4px;
  flex-shrink: 0;
}

.icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  cursor: pointer;
  transition: transform 0.12s ease, background-color 0.15s ease, color 0.15s ease;
}

.icon-btn:active {
  transform: scale(0.92);
}

@media (hover: hover) {
  .icon-btn:hover {
    background: var(--color-surface-hover);
    color: var(--color-text-main);
  }

  .icon-btn.danger:hover {
    background: var(--badge-lab-bg);
    border-color: var(--badge-lab-border);
    color: var(--badge-lab-text);
  }
}

/* Custom class form */
.custom-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 0.88rem;
  font-weight: 700;
  color: var(--color-text-main);
  padding-top: 2px;
}

.cancel-edit-link {
  border: none;
  background: transparent;
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.76rem;
  font-weight: 600;
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 2px;
}

.form-field {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.field-label-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.field-label {
  font-size: 0.76rem;
  font-weight: 600;
  color: var(--color-text-secondary);
}

.field-hint {
  font-size: 0.72rem;
  color: var(--color-text-muted);
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.quick-slots-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 6px;
}

.slot-chip {
  min-height: 34px;
  padding: 5px 4px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  background: var(--color-bg);
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.74rem;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  transition: transform 0.12s ease, background-color 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.slot-chip:active {
  transform: scale(0.95);
}

@media (hover: hover) {
  .slot-chip:hover:not(.active) {
    border-color: var(--color-border-dark);
    color: var(--color-text-main);
  }
}

.slot-chip.busy:not(.active) {
  border-style: dashed;
  opacity: 0.62;
}

.slot-chip.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-text-inverse);
  opacity: 1;
}

.text-input {
  width: 100%;
  box-sizing: border-box;
  min-height: 40px;
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-main);
  font-family: inherit;
  font-size: 0.84rem;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.text-input:focus {
  outline: none;
  border-color: var(--color-border-dark);
  box-shadow: 0 0 0 2px var(--color-selected-bg);
}

/* Footer fixed zone */
.modal-footer {
  padding: 12px 20px 16px;
  border-top: 1px solid var(--color-border-subtle);
  background: var(--color-surface);
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex-shrink: 0;
}

.conflict-alert {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 9px 12px;
  border-radius: var(--radius-sm);
  background: var(--badge-lab-bg);
  border: 1px solid var(--badge-lab-border);
  color: var(--badge-lab-text);
  font-size: 0.77rem;
  line-height: 1.4;
}

.conflict-copy {
  min-width: 0;
  flex: 1;
}

.conflict-copy p {
  margin: 2px 0 0;
}

.conflict-alert ul {
  margin: 3px 0 0;
  padding-left: 16px;
}

.form-error {
  margin: 0;
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--badge-lab-text);
}

.footer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.footer-summary {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.footer-count {
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.footer-reset-link {
  border: none;
  background: transparent;
  padding: 0;
  font-family: inherit;
  font-size: 0.78rem;
  font-weight: 700;
  color: var(--color-text-muted);
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 2px;
}

@media (hover: hover) {
  .footer-reset-link:hover {
    color: var(--color-text-main);
  }
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.modal-actions.align-end {
  width: 100%;
}

.empty-inline {
  padding: 28px 16px;
  text-align: center;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.empty-inline-title {
  margin: 0;
  font-size: 0.9rem;
  font-weight: 700;
  color: var(--color-text-main);
}

.empty-inline-sub {
  margin: 0;
  font-size: 0.78rem;
  color: var(--color-text-muted);
}

.inline-reset-btn {
  margin-top: 6px;
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-main);
  border-radius: var(--radius-full);
  padding: 6px 14px;
  font-family: inherit;
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
}

.shrink-0 {
  flex-shrink: 0;
  margin-top: 2px;
}

@media (max-width: 600px) {
  .modal-backdrop {
    align-items: flex-end;
    padding: 0;
  }

  .sheet-handle {
    display: block;
  }

  .modal-sheet {
    max-width: 100%;
    max-height: 92dvh;
    border-radius: 22px 22px 0 0;
  }

  .modal-top {
    padding: 10px 16px 12px;
    gap: 12px;
  }

  .modal-body {
    padding: 12px 16px;
  }

  .modal-footer {
    padding: 10px 16px calc(14px + var(--safe-bottom));
  }

  .quick-slots-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .text-input {
    min-height: 42px;
    font-size: 16px;
  }

  .footer-bar {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }

  .footer-summary {
    justify-content: space-between;
  }

  .modal-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
  }

  .modal-actions :deep(.app-btn) {
    width: 100%;
  }
}

@media (max-width: 440px) {
  .form-row-2:not(.keep-2-cols) {
    grid-template-columns: 1fr;
  }
}
</style>
