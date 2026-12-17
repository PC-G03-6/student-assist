<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  AlertTriangle,
  Clock,
  Coffee,
  GraduationCap,
  MapPin,
  Navigation,
  Pencil,
  SlidersHorizontal,
  Trash2,
  User,
} from 'lucide-vue-next'
import CustomScheduleModal from '../components/schedule/CustomScheduleModal.vue'
import ScheduleOnboardingWizard from '../components/schedule/ScheduleOnboardingWizard.vue'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppChip from '../components/ui/AppChip.vue'
import AppSegmented from '../components/ui/AppSegmented.vue'
import { type CustomClassEvent, type Frequency } from '../types/schedule'
import { useScheduleStore } from '../stores/scheduleStore'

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

function normalizeAscii(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

const visibleClasses = computed(() =>
  scheduleStore.allClasses.filter(
    (c) =>
      normalizeAscii(c.day) === normalizeAscii(selectedDay.value) &&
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

// Mod / Wizard configurare si modala Orar custom
const showSetupWizard = ref(false)
const showCustomModal = ref(false)
const customModalTab = ref<'official' | 'custom'>('official')
const editingCustomClass = ref<CustomClassEvent | null>(null)

function openCustomModal(
  tab: 'official' | 'custom' = 'official',
  item: CustomClassEvent | null = null,
) {
  customModalTab.value = tab
  editingCustomClass.value = item
  showCustomModal.value = true
}

function onCustomModalSaved(day?: string) {
  if (day && days.includes(day)) {
    selectedDay.value = day
  }
  editingCustomClass.value = null
}

function goToBuildingOnMap(buildingNameOrCode: string, address?: string) {
  const matched = scheduleStore.matchBuilding(buildingNameOrCode, address)
  router.push({
    path: '/transit',
    query: {
      building: matched?.code || buildingNameOrCode,
    },
  })
}

onMounted(() => {
  void scheduleStore.ensureLoaded()
})
</script>

<template>
  <div class="page">
    <AppCard v-if="scheduleStore.isLoading && !scheduleStore.isLoaded" class="empty-state">
      <GraduationCap :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Se incarca orarul...</p>
      <p class="empty-text">Preluam specializarile, grupele si orele din backend.</p>
    </AppCard>

    <AppCard v-else-if="scheduleStore.error && !scheduleStore.isLoaded" class="empty-state">
      <GraduationCap :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Nu am putut incarca orarul</p>
      <p class="empty-text">{{ scheduleStore.error }}</p>
      <AppButton variant="primary" class="compact-btn" @click="scheduleStore.fetchCatalog(true)">
        Reincearca
      </AppButton>
    </AppCard>

    <ScheduleOnboardingWizard
      v-else-if="!scheduleStore.isConfigured || showSetupWizard"
      :is-edit-mode="scheduleStore.isConfigured"
      @completed="showSetupWizard = false"
      @cancel="showSetupWizard = false"
    />

    <template v-else>
      <header class="page-header">
        <div class="header-top">
          <div>
            <h1 class="main-title">
              Orar • {{ scheduleStore.currentGroup?.name || 'Grupa mea' }}
              <template v-if="scheduleStore.selectedSubgroup">
                ({{ scheduleStore.selectedSubgroup }})
              </template>
            </h1>
            <p class="subtitle">
              <template v-if="scheduleStore.currentSpecialization">
                {{ scheduleStore.currentSpecialization.name }} • Anul
                {{ scheduleStore.currentSpecialization.year }}
              </template>
              <template v-else>
                Orar personalizat UBB FMI
              </template>
            </p>
          </div>
          <AppSegmented v-model="selectedWeek" :options="weekOptions" />
        </div>

        <div class="header-actions">
          <AppButton
            variant="outline"
            class="compact-btn"
            @click="showSetupWizard = true"
          >
            <GraduationCap :size="15" :stroke-width="2.2" />
            <span>Schimbă grupa / materiile</span>
          </AppButton>
          <AppButton
            variant="secondary"
            class="compact-btn"
            @click="openCustomModal('official')"
          >
            <SlidersHorizontal :size="15" :stroke-width="2.2" />
            <span>Orar custom</span>
          </AppButton>
        </div>
      </header>

      <!-- Alerta defensiva daca au aparut suprapuneri dupa o sincronizare oficiala -->
      <div v-if="scheduleStore.hasConflicts" class="schedule-conflict-banner" role="alert">
        <AlertTriangle :size="18" class="conflict-banner-icon" />
        <div class="conflict-banner-content">
          <strong>
            Ai {{ scheduleStore.activeConflicts.length }}
            {{ scheduleStore.activeConflicts.length === 1 ? 'suprapunere' : 'suprapuneri' }} in orar
          </strong>
          <ul>
            <li v-for="(c, idx) in scheduleStore.activeConflicts" :key="idx">{{ c.message }}</li>
          </ul>
          <AppButton
            variant="outline"
            class="compact-btn"
            @click="openCustomModal('official')"
          >
            Rezolva suprapunerile
          </AppButton>
        </div>
      </div>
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
              <AppBadge v-if="item.subgroup" variant="neutral">{{ item.subgroup }}</AppBadge>
              <AppBadge v-if="item.isCustom" variant="social">Custom</AppBadge>
              <button
                v-if="item.isCustom"
                type="button"
                class="edit-custom-btn"
                title="Editează ora custom"
                aria-label="Editează ora custom"
                @click="openCustomModal('custom', item)"
              >
                <Pencil :size="14" :stroke-width="2.2" />
              </button>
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
                v-if="scheduleStore.matchBuilding(item.building, item.roomAddress)"
                type="button"
                class="inline-route-link"
                @click="goToBuildingOnMap(item.building, item.roomAddress)"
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
        <p class="empty-text">Nu ai ore selectate pentru aceasta zi sau saptamana.</p>
      </AppCard>
    </template>

    <CustomScheduleModal
      v-model="showCustomModal"
      :default-day="selectedDay"
      :initial-tab="customModalTab"
      :editing-custom-class="editingCustomClass"
      @saved="onCustomModalSaved"
    />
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

.subgroup-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.schedule-conflict-banner {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-bottom: 14px;
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: var(--badge-lab-bg);
  border: 1px solid var(--badge-lab-border);
  color: var(--badge-lab-text);
  font-size: 0.8rem;
}

.conflict-banner-icon {
  flex-shrink: 0;
  margin-top: 2px;
}

.conflict-banner-content {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
}

.conflict-banner-content ul {
  margin: 0;
  padding-left: 16px;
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

.edit-custom-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: var(--radius-full);
  border: 1px solid var(--badge-social-border);
  background: var(--badge-social-bg);
  color: var(--badge-social-text);
  cursor: pointer;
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
</style>
