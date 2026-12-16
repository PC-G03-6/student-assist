<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Bus,
  Clock,
  Coffee,
  GraduationCap,
  MapPin,
  Navigation,
  Plus,
  RefreshCw,
  Trash2,
  User,
  X,
} from 'lucide-vue-next'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppChip from '../components/ui/AppChip.vue'
import AppSegmented from '../components/ui/AppSegmented.vue'
import { type EventType, type Frequency } from '../data/demoData'
import { MOCK_FACULTIES, MOCK_FACULTY_POIS } from '../data/mockAppData'
import {
  SCHEDULE_ORIGINS,
  useScheduleStore,
  type OriginKey,
} from '../stores/scheduleStore'

const router = useRouter()
const scheduleStore = useScheduleStore()

const days = ['Luni', 'Marti', 'Miercuri', 'Joi', 'Vineri']

const getInitialDay = (): string => {
  const weekday = new Date().getDay()
  return days[weekday >= 1 && weekday <= 5 ? weekday - 1 : 0] ?? 'Luni'
}

const selectedDay = ref(getInitialDay())
const selectedWeek = ref('all')

const weekOptions = [
  { value: 'all', label: 'Toate' },
  { value: 'week1', label: 'S1' },
  { value: 'week2', label: 'S2' },
]

const frequencyLabels: Record<Frequency, string> = {
  all: 'Saptamanal',
  week1: 'Sapt. 1',
  week2: 'Sapt. 2',
}

const typeLabels: Record<EventType, string> = {
  course: 'Curs',
  seminar: 'Seminar',
  lab: 'Laborator',
}

const originKeys = Object.keys(SCHEDULE_ORIGINS) as OriginKey[]

const buildingOptions = computed(() =>
  MOCK_FACULTY_POIS.filter((p) => p.category === 'building'),
)

const visibleClasses = computed(() =>
  scheduleStore.allClasses.filter(
    (c) =>
      c.day === selectedDay.value &&
      (selectedWeek.value === 'all' ||
        c.frequency === 'all' ||
        c.frequency === selectedWeek.value),
  ),
)

const summaryText = computed(() => {
  const n = visibleClasses.value.length
  if (n === 0) return 'nicio activitate'
  return n === 1 ? '1 activitate' : `${n} activitati`
})

const nextRec = computed(() => scheduleStore.nextClassRecommendation)

const departureCountdownLabel = computed(() => {
  const rec = nextRec.value
  if (!rec) return ''
  if (!rec.isToday) {
    return `${rec.dayLabel} la ${rec.classEvent.time.split('-')[0]?.trim() ?? ''}`
  }
  if (rec.minutesUntilDeparture <= 0) {
    return 'Porneste acum'
  }
  if (rec.minutesUntilDeparture < 60) {
    return `Peste ${rec.minutesUntilDeparture} min`
  }
  const h = Math.floor(rec.minutesUntilDeparture / 60)
  const m = rec.minutesUntilDeparture % 60
  return m > 0 ? `Peste ${h}h ${m}m` : `Peste ${h}h`
})

// Modala schimbare facultate / grupa
const showGroupModal = ref(false)
const facultyUpdateNotice = ref('')

function handleImportFacultyUpdate() {
  const added = scheduleStore.importMockFacultyUpdate()
  if (added > 0) {
    facultyUpdateNotice.value = `Orar actualizat: +${added} ore noi adaugate din fluxul facultatii.`
  } else {
    facultyUpdateNotice.value = 'Orarul este deja sincronizat cu ultima actualizare a facultatii.'
  }
}

// Modala adaugare ora custom
const showAddClassModal = ref(false)
const formError = ref('')
const newClassForm = reactive({
  subject: '',
  day: selectedDay.value,
  startTime: '10:00',
  endTime: '12:00',
  type: 'lab' as EventType,
  frequency: 'all' as Frequency,
  building: 'Cladirea FSEGA',
  room: '',
  teacher: '',
})

function openAddClassModal() {
  formError.value = ''
  newClassForm.day = selectedDay.value
  showAddClassModal.value = true
}

function submitCustomClass() {
  if (!newClassForm.subject.trim()) {
    formError.value = 'Introdu numele materiei.'
    return
  }
  if (!newClassForm.room.trim()) {
    formError.value = 'Introdu sala (ex: L320, 2/I).'
    return
  }
  const timeRange = `${newClassForm.startTime} - ${newClassForm.endTime}`
  scheduleStore.addCustomClass({
    day: newClassForm.day,
    time: timeRange,
    type: newClassForm.type,
    typeLabel: typeLabels[newClassForm.type],
    subject: newClassForm.subject.trim(),
    room: newClassForm.room.trim(),
    building: newClassForm.building,
    teacher: newClassForm.teacher.trim() || 'Activitate custom student',
    frequency: newClassForm.frequency,
  })
  selectedDay.value = newClassForm.day
  newClassForm.subject = ''
  newClassForm.room = ''
  newClassForm.teacher = ''
  formError.value = ''
  showAddClassModal.value = false
}

function goToBuildingOnMap(buildingNameOrCode: string) {
  const matched = MOCK_FACULTY_POIS.find(
    (p) =>
      p.category === 'building' &&
      (p.name.toLowerCase() === buildingNameOrCode.toLowerCase() ||
        p.buildingCode?.toLowerCase() === buildingNameOrCode.toLowerCase()),
  )
  router.push({
    path: '/transit',
    query: {
      building: matched?.buildingCode || buildingNameOrCode,
    },
  })
}

function toggleClockMode() {
  scheduleStore.setClockMode(scheduleStore.clockMode === 'demo' ? 'auto' : 'demo')
}
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div class="header-top">
        <div>
          <h1 class="main-title">Orar • {{ scheduleStore.currentGroup.label }}</h1>
          <p class="subtitle">
            {{ scheduleStore.currentFaculty.shortName }} •
            {{ scheduleStore.currentGroup.specialization }}
          </p>
        </div>
        <AppSegmented v-model="selectedWeek" :options="weekOptions" />
      </div>

      <div class="header-actions">
        <AppButton variant="secondary" class="compact-btn" @click="showGroupModal = true">
          <GraduationCap :size="15" :stroke-width="2.2" />
          <span>Schimba grupa</span>
        </AppButton>
        <AppButton variant="outline" class="compact-btn" @click="openAddClassModal">
          <Plus :size="15" :stroke-width="2.4" />
          <span>Ora custom</span>
        </AppButton>
      </div>
    </header>

    <!-- Card asistent: Urmatorul curs / Cand sa pornesti -->
    <AppCard v-if="nextRec" accent="bus" class="next-class-card">
      <div class="next-top-row">
        <div class="next-label-group">
          <AppBadge
            :variant="nextRec.urgency === 'now' ? 'live' : 'bus'"
            :dot="nextRec.urgency === 'now'"
          >
            {{ nextRec.isToday ? 'Urmatorul curs azi' : `Urmatorul curs • ${nextRec.dayLabel}` }}
          </AppBadge>
          <span class="next-countdown">{{ departureCountdownLabel }}</span>
        </div>

        <button
          type="button"
          class="clock-toggle-btn"
          title="Schimba ora de referinta (Demo Marti 11:15 vs Ora curenta)"
          @click="toggleClockMode"
        >
          <Clock :size="12" :stroke-width="2.2" />
          <span>{{ nextRec.referenceClockLabel }}</span>
        </button>
      </div>

      <h2 class="next-subject">{{ nextRec.classEvent.subject }}</h2>
      <p class="next-meta">
        <strong>{{ nextRec.classEvent.time }}</strong> •
        {{ nextRec.classEvent.room }}, {{ nextRec.classEvent.building }}
      </p>

      <div class="departure-box">
        <div class="departure-main">
          <Bus :size="16" :stroke-width="2.2" class="departure-icon" />
          <div>
            <p class="departure-title">
              Porneste la <strong>{{ nextRec.leaveAtTime }}</strong> din {{ nextRec.originLabel }}
            </p>
            <p class="departure-sub">
              <template v-if="nextRec.walkOnly">
                Pe jos (~{{ nextRec.estimatedTransitMinutes }} min) + {{ nextRec.bufferMinutes }} min marja
              </template>
              <template v-else>
                Linia <strong>{{ nextRec.recommendedLine }}</strong> (~{{ nextRec.estimatedTransitMinutes }} min) + {{ nextRec.bufferMinutes }} min marja
              </template>
            </p>
          </div>
        </div>
      </div>

      <div class="next-footer-controls">
        <div class="origin-pills" role="group" aria-label="Punct de plecare">
          <button
            v-for="key in originKeys"
            :key="key"
            type="button"
            class="origin-pill"
            :class="{ active: scheduleStore.originKey === key }"
            @click="scheduleStore.setOriginKey(key)"
          >
            {{ SCHEDULE_ORIGINS[key].label }}
          </button>
        </div>

        <AppButton
          variant="primary"
          class="route-cta-btn"
          @click="goToBuildingOnMap(nextRec.buildingPoi?.buildingCode || nextRec.classEvent.building)"
        >
          <Navigation :size="14" :stroke-width="2.3" />
          <span>Vezi ruta pe harta</span>
        </AppButton>
      </div>
    </AppCard>

    <div class="chip-row">
      <AppChip
        v-for="day in days"
        :key="day"
        :active="selectedDay === day"
        @click="selectedDay = day"
      >
        {{ day }}
      </AppChip>
    </div>

    <div class="day-summary">
      <span class="summary-day">{{ selectedDay }}</span>
      <span class="summary-count">{{ summaryText }}</span>
    </div>

    <div v-if="visibleClasses.length" class="classes-list">
      <AppCard
        v-for="item in visibleClasses"
        :key="item.id"
        hoverable
        :accent="item.type"
        class="class-card"
      >
        <div class="card-top-row">
          <div class="time-container">
            <Clock :size="15" :stroke-width="2.25" class="muted-icon" />
            <span class="time-text">{{ item.time }}</span>
          </div>
          <div class="badges-group">
            <AppBadge :variant="item.type" dot>{{ item.typeLabel }}</AppBadge>
            <AppBadge variant="neutral">{{ frequencyLabels[item.frequency] }}</AppBadge>
            <AppBadge v-if="item.isCustom" variant="social">Custom</AppBadge>
            <button
              v-if="item.isCustom"
              type="button"
              class="delete-custom-btn"
              title="Sterge ora custom"
              aria-label="Sterge ora custom"
              @click="scheduleStore.removeCustomClass(item.id)"
            >
              <Trash2 :size="14" :stroke-width="2.2" />
            </button>
          </div>
        </div>

        <h3 class="subject-name">{{ item.subject }}</h3>

        <div class="card-footer-meta">
          <div class="meta-row-between">
            <div class="meta-row">
              <MapPin :size="14" :stroke-width="2" class="muted-icon" />
              <span><strong>{{ item.room }}</strong> • {{ item.building }}</span>
            </div>
            <button
              type="button"
              class="inline-route-link"
              @click="goToBuildingOnMap(item.building)"
            >
              <Navigation :size="12" :stroke-width="2.3" />
              <span>Ruta</span>
            </button>
          </div>
          <div class="meta-row">
            <User :size="14" :stroke-width="2" class="muted-icon" />
            <span>{{ item.teacher }}</span>
          </div>
        </div>
      </AppCard>
    </div>

    <!-- Stare goala -->
    <AppCard v-else class="empty-state">
      <Coffee :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Nicio activitate</p>
      <p class="empty-text">Nu ai ore programate in aceasta zi pentru saptamana selectata.</p>
    </AppCard>

    <!-- Modala schimbare facultate & grupa -->
    <div
      v-if="showGroupModal"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Selecteaza facultatea si grupa"
      @click.self="showGroupModal = false"
    >
      <div class="modal-sheet">
        <div class="modal-header">
          <div>
            <h2 class="modal-title">Facultate & Grupa</h2>
            <p class="modal-sub">Orarul si punctele de interes se actualizeaza automat.</p>
          </div>
          <button
            type="button"
            class="modal-close-btn"
            aria-label="Inchide"
            @click="showGroupModal = false"
          >
            <X :size="18" />
          </button>
        </div>

        <div class="modal-section">
          <label class="field-label">Facultate UBB</label>
          <div class="modal-chips">
            <AppChip
              v-for="fac in MOCK_FACULTIES"
              :key="fac.id"
              :active="scheduleStore.selectedFacultyId === fac.id"
              @click="scheduleStore.setFaculty(fac.id)"
            >
              {{ fac.shortName }}
            </AppChip>
          </div>
          <p class="faculty-full-name">{{ scheduleStore.currentFaculty.name }}</p>
        </div>

        <div class="modal-section">
          <label class="field-label">Grupa</label>
          <div class="modal-chips">
            <AppChip
              v-for="grp in scheduleStore.currentFaculty.groups"
              :key="grp.id"
              :active="scheduleStore.selectedGroupId === grp.id"
              @click="scheduleStore.setGroup(grp.id)"
            >
              {{ grp.label }}
            </AppChip>
          </div>
          <p class="faculty-full-name">{{ scheduleStore.currentGroup.specialization }}</p>
        </div>

        <div class="modal-section import-box">
          <div class="import-text">
            <strong>Actualizare oficiala (mock)</strong>
            <span>Simuleaza publicarea unui nou set de cursuri de catre secretariat.</span>
          </div>
          <AppButton variant="outline" class="compact-btn" @click="handleImportFacultyUpdate">
            <RefreshCw :size="14" :stroke-width="2.2" />
            <span>Sincronizeaza orar</span>
          </AppButton>
          <p v-if="facultyUpdateNotice" class="import-notice">{{ facultyUpdateNotice }}</p>
        </div>

        <div class="modal-actions">
          <AppButton variant="primary" @click="showGroupModal = false">Gata</AppButton>
        </div>
      </div>
    </div>

    <!-- Modala adaugare ora custom -->
    <div
      v-if="showAddClassModal"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Adauga ora custom in orar"
      @click.self="showAddClassModal = false"
    >
      <div class="modal-sheet">
        <div class="modal-header">
          <div>
            <h2 class="modal-title">Adauga ora custom</h2>
            <p class="modal-sub">Apare in orarul tau si se salveaza local in browser.</p>
          </div>
          <button
            type="button"
            class="modal-close-btn"
            aria-label="Inchide"
            @click="showAddClassModal = false"
          >
            <X :size="18" />
          </button>
        </div>

        <form class="custom-form" @submit.prevent="submitCustomClass">
          <div class="form-field">
            <label class="field-label" for="custom-subject">Materie / Activitate *</label>
            <input
              id="custom-subject"
              v-model="newClassForm.subject"
              type="text"
              class="text-input"
              placeholder="ex: Pregatire Hackathon / Curs optional"
            />
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="custom-day">Ziua</label>
              <select id="custom-day" v-model="newClassForm.day" class="text-input">
                <option v-for="d in days" :key="d" :value="d">{{ d }}</option>
              </select>
            </div>
            <div class="form-field">
              <label class="field-label" for="custom-type">Tip</label>
              <select id="custom-type" v-model="newClassForm.type" class="text-input">
                <option value="course">Curs</option>
                <option value="seminar">Seminar</option>
                <option value="lab">Laborator</option>
              </select>
            </div>
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="custom-start">Ora start</label>
              <input
                id="custom-start"
                v-model="newClassForm.startTime"
                type="time"
                class="text-input"
              />
            </div>
            <div class="form-field">
              <label class="field-label" for="custom-end">Ora final</label>
              <input
                id="custom-end"
                v-model="newClassForm.endTime"
                type="time"
                class="text-input"
              />
            </div>
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="custom-building">Cladire UBB</label>
              <select id="custom-building" v-model="newClassForm.building" class="text-input">
                <option v-for="b in buildingOptions" :key="b.id" :value="b.name">
                  {{ b.shortName }}
                </option>
              </select>
            </div>
            <div class="form-field">
              <label class="field-label" for="custom-room">Sala *</label>
              <input
                id="custom-room"
                v-model="newClassForm.room"
                type="text"
                class="text-input"
                placeholder="ex: L320"
              />
            </div>
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="custom-freq">Frecventa</label>
              <select id="custom-freq" v-model="newClassForm.frequency" class="text-input">
                <option value="all">Saptamanal</option>
                <option value="week1">Sapt. 1</option>
                <option value="week2">Sapt. 2</option>
              </select>
            </div>
            <div class="form-field">
              <label class="field-label" for="custom-teacher">Profesor (optional)</label>
              <input
                id="custom-teacher"
                v-model="newClassForm.teacher"
                type="text"
                class="text-input"
                placeholder="ex: Conf. Popescu"
              />
            </div>
          </div>

          <p v-if="formError" class="form-error">{{ formError }}</p>

          <div class="modal-actions">
            <AppButton variant="secondary" @click="showAddClassModal = false">Anuleaza</AppButton>
            <AppButton variant="primary" type="submit">Salveaza ora</AppButton>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page {
  max-width: 580px;
  margin: 0 auto;
  padding: 18px 16px;
  padding-bottom: 104px;
}

/* Header */
.page-header {
  margin-bottom: 14px;
}

.header-top {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.header-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.compact-btn {
  min-height: 36px;
  padding: 6px 14px;
  font-size: 0.8rem;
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

/* Card Urmatorul curs */
.next-class-card {
  margin-bottom: 16px;
  padding: 14px 16px;
}

.next-top-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.next-label-group {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.next-countdown {
  font-size: 0.78rem;
  font-weight: 700;
  color: var(--badge-bus-text);
  font-variant-numeric: tabular-nums;
}

.clock-toggle-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  color: var(--color-text-secondary);
  border-radius: var(--radius-full);
  padding: 4px 10px;
  font-size: 0.72rem;
  font-weight: 600;
  cursor: pointer;
  font-variant-numeric: tabular-nums;
}

.clock-toggle-btn:hover {
  color: var(--color-text-main);
  border-color: var(--color-border-dark);
}

.next-subject {
  font-size: 1rem;
  font-weight: 800;
  color: var(--color-text-main);
  line-height: 1.3;
  letter-spacing: -0.01em;
}

.next-meta {
  font-size: 0.78rem;
  color: var(--color-text-muted);
  margin-top: 3px;
  font-variant-numeric: tabular-nums;
}

.next-meta strong {
  color: var(--color-text-main);
}

.departure-box {
  margin-top: 10px;
  padding: 10px 12px;
  border-radius: var(--radius-md);
  background-color: var(--badge-bus-bg);
  border: 1px solid var(--badge-bus-border);
}

.departure-main {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.departure-icon {
  color: var(--badge-bus-text);
  margin-top: 2px;
  flex-shrink: 0;
}

.departure-title {
  font-size: 0.85rem;
  color: var(--color-text-main);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.departure-sub {
  font-size: 0.75rem;
  color: var(--badge-bus-text);
  font-weight: 600;
  margin-top: 1px;
}

.next-footer-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 12px;
}

.origin-pills {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 4px;
}

.origin-pill {
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  border-radius: var(--radius-full);
  padding: 5px 10px;
  font-size: 0.73rem;
  font-weight: 600;
  cursor: pointer;
  min-height: 30px;
}

.origin-pill.active {
  background: var(--color-selected-bg);
  border-color: var(--color-selected-border);
  color: var(--color-text-main);
  font-weight: 700;
}

.route-cta-btn {
  min-height: 36px;
  padding: 6px 14px;
  font-size: 0.8rem;
}

/* Zile */
.chip-row {
  display: flex;
  gap: 8px;
  margin: 0 -16px 16px;
  padding: 2px 16px;
  overflow-x: auto;
  scrollbar-width: none;
}
.chip-row::-webkit-scrollbar {
  display: none;
}

/* Sumar zi */
.day-summary {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 12px;
  padding: 0 2px;
}

.summary-day {
  font-size: 0.98rem;
  font-weight: 800;
  color: var(--color-text-main);
  letter-spacing: -0.01em;
}

.summary-count {
  font-size: 0.78rem;
  color: var(--color-text-muted);
}

/* Carduri */
.classes-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.class-card {
  padding: 14px 16px;
}

.card-top-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.time-container {
  display: flex;
  align-items: center;
  gap: 6px;
}

.time-text {
  font-size: 0.9rem;
  font-weight: 800;
  color: var(--color-text-main);
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
}

.badges-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.delete-custom-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: var(--radius-full);
  border: 1px solid var(--badge-lab-border);
  background: var(--badge-lab-bg);
  color: var(--badge-lab-text);
  cursor: pointer;
}

.subject-name {
  font-size: 1.02rem;
  font-weight: 700;
  line-height: 1.35;
  color: var(--color-text-main);
  margin-bottom: 12px;
  letter-spacing: -0.01em;
}

.card-footer-meta {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-top: 8px;
  border-top: 1px solid var(--color-border-subtle);
  font-size: 0.78rem;
  color: var(--color-text-muted);
}

.meta-row-between {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.meta-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.meta-row strong {
  color: var(--color-text-main);
}

.inline-route-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--color-border);
  background: var(--color-surface-hover);
  color: var(--color-text-main);
  border-radius: var(--radius-full);
  padding: 4px 10px;
  font-size: 0.72rem;
  font-weight: 700;
  cursor: pointer;
  flex-shrink: 0;
}

.inline-route-link:hover {
  border-color: var(--color-border-dark);
}

.muted-icon {
  color: var(--color-text-tertiary);
  flex-shrink: 0;
}

/* Stare goala */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 6px;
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

/* Modale */
.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.45);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding: 16px;
  z-index: 1200;
}

@media (min-width: 600px) {
  .modal-backdrop {
    align-items: center;
  }
}

.modal-sheet {
  width: 100%;
  max-width: 480px;
  max-height: 86vh;
  overflow-y: auto;
  background: var(--color-surface);
  border-radius: var(--radius-lg);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-floating);
  padding: 18px;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.modal-title {
  font-size: 1.08rem;
  font-weight: 800;
  color: var(--color-text-main);
}

.modal-sub {
  font-size: 0.78rem;
  color: var(--color-text-muted);
  margin-top: 2px;
}

.modal-close-btn {
  border: none;
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
  width: 32px;
  height: 32px;
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.modal-section {
  margin-bottom: 16px;
}

.field-label {
  display: block;
  font-size: 0.76rem;
  font-weight: 700;
  color: var(--color-text-secondary);
  margin-bottom: 6px;
}

.modal-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.faculty-full-name {
  font-size: 0.76rem;
  color: var(--color-text-muted);
  margin-top: 6px;
}

.import-box {
  background: var(--color-bg);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  padding: 12px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
}

.import-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 0.76rem;
  color: var(--color-text-muted);
}

.import-text strong {
  color: var(--color-text-main);
}

.import-notice {
  font-size: 0.76rem;
  font-weight: 600;
  color: var(--badge-curs-text);
}

.custom-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.form-field {
  display: flex;
  flex-direction: column;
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

.form-error {
  font-size: 0.78rem;
  font-weight: 600;
  color: var(--badge-lab-text);
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 6px;
}
</style>
