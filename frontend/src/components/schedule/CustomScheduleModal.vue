<template>
  <div
    v-if="modelValue"
    class="modal-backdrop"
    role="dialog"
    aria-modal="true"
    aria-label="Orar custom"
    @click.self="closeModal"
  >
    <div class="modal-sheet">
      <div class="modal-header">
        <div>
          <h2 class="modal-title">Orar custom</h2>
          <p class="modal-sub">
            Selectează ore specifice din orarul grupei sau adaugă / actualizează ore proprii.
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

      <div class="modal-tabs">
        <button
          type="button"
          class="tab-btn"
          :class="{ active: activeTab === 'official' }"
          @click="activeTab = 'official'"
        >
          Ore din orar ({{ draftEventIds.size }})
        </button>
        <button
          type="button"
          class="tab-btn"
          :class="{ active: activeTab === 'custom' }"
          @click="activeTab = 'custom'"
        >
          Ore proprii ({{ scheduleStore.customClasses.length }})
        </button>
      </div>

      <!-- TAB 1: Ore individuale din orarul oficial -->
      <div v-if="activeTab === 'official'" class="tab-panel">
        <div class="filter-bar">
          <div class="search-input-wrap">
            <Search :size="14" class="search-ico" />
            <input
              v-model="officialSearch"
              type="text"
              class="text-input search-field"
              placeholder="Caută disciplină, zi sau tip..."
            />
          </div>
        </div>

        <div v-if="!scheduleStore.activeSchedule" class="empty-inline">
          Nu există un orar de grupă încărcat.
        </div>

        <div v-else class="activities-scroll">
          <div
            v-for="group in filteredSubjectGroups"
            :key="group.subjectId"
            class="activity-group"
          >
            <div class="activity-group-header">
              <span class="activity-group-name">{{ group.subjectName }}</span>
              <span class="activity-group-count">
                {{ countSelectedInGroup(group.events) }}/{{ group.events.length }}
              </span>
            </div>

            <label
              v-for="ev in group.events"
              :key="ev.id"
              class="activity-row"
              :class="{ selected: draftEventIds.has(ev.id) }"
            >
              <input
                type="checkbox"
                class="activity-check"
                :checked="draftEventIds.has(ev.id)"
                @change="toggleOfficialEvent(ev.id)"
              />
              <div class="activity-details">
                <div class="activity-line-1">
                  <span class="type-pill">{{ ev.type }}</span>
                  <span class="time-pill">{{ ev.day }} • {{ ev.startTime }} - {{ ev.endTime }}</span>
                  <span v-if="ev.frequency !== 'all'" class="freq-pill">
                    {{ ev.frequency === 'week1' ? 'S1' : 'S2' }}
                  </span>
                </div>
                <div class="activity-line-2">
                  Sala {{ ev.room.name }} • Formație {{ ev.formation }}
                  <template v-if="ev.teacher.name"> • {{ ev.teacher.name }}</template>
                </div>
              </div>
            </label>
          </div>
        </div>

        <div v-if="officialConflicts.length > 0" class="conflict-alert" role="alert">
          <AlertTriangle :size="16" class="shrink-0" />
          <div>
            <strong>Suprapunere detectată ({{ officialConflicts.length }})</strong>
            <ul>
              <li v-for="(c, idx) in officialConflicts" :key="idx">{{ c.message }}</li>
            </ul>
          </div>
        </div>

        <p v-if="officialError && officialConflicts.length === 0" class="form-error" role="alert">
          {{ officialError }}
        </p>

        <div class="modal-actions">
          <AppButton variant="secondary" @click="closeModal">Anulează</AppButton>
          <AppButton
            variant="primary"
            :disabled="savingOfficial || officialConflicts.length > 0"
            @click="saveOfficialEvents"
          >
            {{ savingOfficial ? 'Se actualizează...' : 'Actualizează orarul' }}
          </AppButton>
        </div>
      </div>

      <!-- TAB 2: Ore proprii (Create / Update / Delete) -->
      <div v-else class="tab-panel">
        <div v-if="scheduleStore.customClasses.length > 0" class="existing-custom-list">
          <div class="existing-custom-title">Orele tale proprii</div>
          <div
            v-for="item in scheduleStore.customClasses"
            :key="item.id"
            class="existing-custom-row"
            :class="{ editing: editingId === item.id }"
          >
            <div class="existing-custom-info">
              <strong>{{ item.subject }}</strong>
              <span>{{ item.day }} • {{ item.time }} • {{ item.room }} ({{ item.typeLabel }})</span>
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

        <form class="custom-form" @submit.prevent="submitCustomForm">
          <div class="form-section-title">
            {{ editingId ? 'Actualizează ora proprie' : 'Adaugă oră proprie' }}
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
              <select id="cm-day" v-model="customForm.day" class="text-input">
                <option v-for="d in days" :key="d" :value="d">{{ d }}</option>
              </select>
            </div>
            <div class="form-field">
              <label class="field-label" for="cm-type">Tip</label>
              <select id="cm-type" v-model="customForm.type" class="text-input">
                <option value="course">Curs</option>
                <option value="seminar">Seminar</option>
                <option value="lab">Laborator</option>
              </select>
            </div>
          </div>

          <div class="form-row-2">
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
              <label class="field-label" for="cm-building">Clădire UBB</label>
              <select
                v-if="scheduleStore.buildings.length > 0"
                id="cm-building"
                v-model="customForm.building"
                class="text-input"
              >
                <option v-for="b in scheduleStore.buildings" :key="b.id" :value="b.name">
                  {{ b.name }}
                </option>
              </select>
              <input
                v-else
                id="cm-building"
                v-model="customForm.building"
                type="text"
                class="text-input"
                placeholder="ex: Clădirea FSEGA"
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

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="cm-freq">Frecvență</label>
              <select id="cm-freq" v-model="customForm.frequency" class="text-input">
                <option value="all">Săptămânal</option>
                <option value="week1">Săpt. 1</option>
                <option value="week2">Săpt. 2</option>
              </select>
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

          <p v-if="customPreviewConflicts.length > 0" class="form-error" role="alert">
            {{ customPreviewConflicts[0]!.message }}
          </p>
          <p v-else-if="customFormError" class="form-error" role="alert">
            {{ customFormError }}
          </p>

          <div class="modal-actions">
            <AppButton variant="secondary" @click="closeModal">Închide</AppButton>
            <AppButton
              variant="primary"
              type="submit"
              :disabled="customPreviewConflicts.length > 0"
            >
              {{ editingId ? 'Actualizează ora' : 'Adaugă ora' }}
            </AppButton>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { AlertTriangle, Pencil, Search, Trash2, X } from 'lucide-vue-next'
import AppButton from '../ui/AppButton.vue'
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
  parseTimeRangeMinutes,
  scheduleDtoToTimeSlot,
  type TimeSlotEvent,
} from '../../utils/scheduleConflicts'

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

const typeLabels: Record<EventType, string> = {
  course: 'Curs',
  seminar: 'Seminar',
  lab: 'Laborator',
}

const activeTab = ref<'official' | 'custom'>('official')
const officialSearch = ref('')
const draftEventIds = ref<Set<string>>(new Set())
const savingOfficial = ref(false)
const officialError = ref('')

const editingId = ref<string | null>(null)
const customFormError = ref('')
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

function resetCustomForm() {
  editingId.value = null
  customFormError.value = ''
  customForm.subject = ''
  customForm.day = props.defaultDay || 'Luni'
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
  customForm.startTime = parts[0] || '10:00'
  customForm.endTime = parts[1] || '12:00'
  customForm.type = item.type
  customForm.frequency = item.frequency
  customForm.building = item.building
  customForm.room = item.room
  customForm.teacher = item.teacher
  activeTab.value = 'custom'
}

watch(
  () => props.modelValue,
  (isOpen) => {
    if (!isOpen) return
    officialError.value = ''
    officialSearch.value = ''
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

const filteredSubjectGroups = computed(() => {
  const q = officialSearch.value.trim().toLowerCase()
  if (!q) return subjectGroups.value
  return subjectGroups.value
    .map((group) => {
      if (group.subjectName.toLowerCase().includes(q)) {
        return group
      }
      const matchingEvents = group.events.filter(
        (ev) =>
          ev.day.toLowerCase().includes(q) ||
          ev.type.toLowerCase().includes(q) ||
          ev.formation.toLowerCase().includes(q),
      )
      return matchingEvents.length > 0 ? { ...group, events: matchingEvents } : null
    })
    .filter((g): g is NonNullable<typeof g> => g !== null)
})

function countSelectedInGroup(events: ScheduleEventDto[]): number {
  return events.filter((e) => draftEventIds.value.has(e.id)).length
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

const customPreviewConflicts = computed(() => {
  if (!props.modelValue || activeTab.value !== 'custom') return []
  const timeRange = `${customForm.startTime} - ${customForm.endTime}`
  if (!parseTimeRangeMinutes(timeRange)) return []
  return findConflictsForCandidate(
    {
      id: editingId.value ?? 'preview-custom',
      subject: customForm.subject.trim() || 'Oră custom',
      typeLabel: typeLabels[customForm.type],
      type: customForm.type,
      day: customForm.day,
      time: timeRange,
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

  const payload = {
    day: customForm.day,
    time: `${customForm.startTime} - ${customForm.endTime}`,
    type: customForm.type,
    typeLabel: typeLabels[customForm.type],
    subject: customForm.subject.trim(),
    room: customForm.room.trim(),
    building: customForm.building,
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
.modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1200;
  background: rgba(15, 23, 42, 0.45);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
}

.modal-sheet {
  width: 100%;
  max-width: 560px;
  max-height: 90vh;
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  padding: 18px;
  box-shadow: var(--shadow-floating);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.modal-title {
  margin: 0;
  font-size: 1.12rem;
  font-weight: 800;
  color: var(--color-text-main);
}

.modal-sub {
  margin: 4px 0 0;
  font-size: 0.8rem;
  color: var(--color-text-muted);
}

.modal-close-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: var(--radius-full);
  border: none;
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
  cursor: pointer;
}

.modal-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
  padding: 4px;
  border-radius: var(--radius-md);
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
}

.tab-btn {
  border: none;
  border-radius: var(--radius-sm);
  padding: 8px 10px;
  font-family: inherit;
  font-size: 0.82rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  background: transparent;
  cursor: pointer;
  transition: all 0.15s ease;
}

.tab-btn.active {
  background: var(--color-surface);
  color: var(--color-text-main);
  box-shadow: var(--shadow-subtle);
}

.tab-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.search-input-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.search-ico {
  position: absolute;
  left: 10px;
  color: var(--color-text-tertiary);
}

.search-field {
  padding-left: 30px;
}

.activities-scroll {
  max-height: 340px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-right: 4px;
}

.activity-group {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.activity-group-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 12px;
  background: var(--color-surface-hover);
  border-bottom: 1px solid var(--color-border);
}

.activity-group-name {
  font-size: 0.84rem;
  font-weight: 700;
  color: var(--color-text-main);
}

.activity-group-count {
  font-size: 0.75rem;
  font-weight: 600;
  color: var(--color-text-tertiary);
}

.activity-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 8px 12px;
  border-bottom: 1px solid var(--color-border);
  cursor: pointer;
  transition: background-color 0.12s ease;
}

.activity-row:last-child {
  border-bottom: none;
}

.activity-row:hover {
  background: var(--color-surface-hover);
}

.activity-row.selected {
  background: var(--color-bg);
}

.activity-check {
  margin-top: 3px;
  width: 16px;
  height: 16px;
  accent-color: var(--color-primary);
}

.activity-details {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.activity-line-1 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 0.82rem;
}

.type-pill {
  font-weight: 700;
  color: var(--badge-social-text);
}

.time-pill {
  color: var(--color-text-main);
  font-weight: 500;
}

.freq-pill {
  font-size: 0.72rem;
  padding: 1px 6px;
  border-radius: var(--radius-full);
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
}

.activity-line-2 {
  font-size: 0.74rem;
  color: var(--color-text-tertiary);
}

.conflict-alert {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--badge-lab-bg);
  border: 1px solid var(--badge-lab-border);
  color: var(--badge-lab-text);
  font-size: 0.78rem;
}

.conflict-alert ul {
  margin: 4px 0 0;
  padding-left: 16px;
}

.existing-custom-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px;
  border-radius: var(--radius-md);
  background: var(--color-bg);
  border: 1px solid var(--color-border);
}

.existing-custom-title {
  font-size: 0.74rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--color-text-tertiary);
}

.existing-custom-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 9px;
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
}

.existing-custom-row.editing {
  border-color: var(--color-accent);
}

.existing-custom-info {
  display: flex;
  flex-direction: column;
  font-size: 0.78rem;
  color: var(--color-text-main);
}

.existing-custom-info span {
  font-size: 0.72rem;
  color: var(--color-text-tertiary);
}

.existing-custom-actions {
  display: flex;
  gap: 4px;
}

.icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: var(--radius-xs);
  border: 1px solid var(--color-border);
  background: transparent;
  color: var(--color-text-secondary);
  cursor: pointer;
}

.icon-btn:hover {
  background: var(--color-surface-hover);
  color: var(--color-text-main);
}

.icon-btn.danger:hover {
  color: var(--badge-lab-text);
}

.custom-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.form-section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 0.86rem;
  font-weight: 700;
  color: var(--color-text-main);
}

.cancel-edit-link {
  border: none;
  background: transparent;
  color: var(--color-accent);
  font-size: 0.76rem;
  font-weight: 600;
  cursor: pointer;
}

.form-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.field-label {
  font-size: 0.76rem;
  font-weight: 600;
  color: var(--color-text-secondary);
}

.text-input {
  width: 100%;
  box-sizing: border-box;
  min-height: 38px;
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-main);
  font-family: inherit;
  font-size: 0.84rem;
}

.form-error {
  margin: 0;
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--badge-lab-text);
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}

.empty-inline {
  padding: 20px;
  text-align: center;
  color: var(--color-text-tertiary);
  font-size: 0.84rem;
}

.shrink-0 {
  flex-shrink: 0;
  margin-top: 2px;
}
</style>
