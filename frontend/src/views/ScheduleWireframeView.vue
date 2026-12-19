<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  AlertTriangle,
  Clock,
  Coffee,
  GraduationCap,
  MapPin,
  Navigation,
  Pencil,
  Settings,
  SlidersHorizontal,
  Trash2,
  User,
} from 'lucide-vue-next'
import CustomScheduleModal from '../components/schedule/CustomScheduleModal.vue'
import ScheduleOnboardingWizard from '../components/schedule/ScheduleOnboardingWizard.vue'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import { type CustomClassEvent, type Frequency } from '../types/schedule'
import { useScheduleStore } from '../stores/scheduleStore'

const router = useRouter()
const scheduleStore = useScheduleStore()

const dayItems = [
  { value: 'Luni', label: 'Luni', shortLabel: 'Lun' },
  { value: 'Marti', label: 'Marți', shortLabel: 'Mar' },
  { value: 'Miercuri', label: 'Miercuri', shortLabel: 'Mie' },
  { value: 'Joi', label: 'Joi', shortLabel: 'Joi' },
  { value: 'Vineri', label: 'Vineri', shortLabel: 'Vin' },
] as const

const getInitialDay = (): string => {
  const weekday = new Date().getDay()
  const idx = weekday >= 1 && weekday <= 5 ? weekday - 1 : 0
  return dayItems[idx]?.value ?? 'Luni'
}

const selectedDay = ref(getInitialDay())
const selectedWeek = ref('week1')

const weekOptions = [
  { value: 'week1', label: 'Săptămâna 1' },
  { value: 'week2', label: 'Săptămâna 2' },
]

const frequencyLabels: Record<Frequency, string> = {
  all: 'Săptămânal',
  week1: 'Săpt. 1',
  week2: 'Săpt. 2',
}

function normalizeAscii(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

const selectedDayLabel = computed(
  () => dayItems.find((d) => d.value === selectedDay.value)?.label ?? selectedDay.value,
)

const visibleClasses = computed(() =>
  scheduleStore.allClasses.filter(
    (c) =>
      normalizeAscii(c.day) === normalizeAscii(selectedDay.value) &&
      (c.frequency === 'all' || c.frequency === selectedWeek.value),
  ),
)

const summaryText = computed(() => {
  const n = visibleClasses.value.length
  if (n === 0) return 'nicio activitate'
  return n === 1 ? '1 activitate' : `${n} activități`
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
  if (day && dayItems.some((d) => d.value === day)) {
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

// Meniu setari orar
const isSettingsOpen = ref(false)
const settingsControlRef = ref<HTMLDivElement | null>(null)

function handleSettingsPointerDown(event: PointerEvent) {
  const target = event.target as Node | null
  if (!target) return
  if (settingsControlRef.value?.contains(target)) return
  closeSettingsMenu()
}

function handleSettingsKeyDown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    closeSettingsMenu()
  }
}

function openSettingsMenu() {
  isSettingsOpen.value = true
  document.addEventListener('pointerdown', handleSettingsPointerDown)
  document.addEventListener('keydown', handleSettingsKeyDown)
}

function closeSettingsMenu() {
  if (!isSettingsOpen.value) return
  isSettingsOpen.value = false
  document.removeEventListener('pointerdown', handleSettingsPointerDown)
  document.removeEventListener('keydown', handleSettingsKeyDown)
}

function toggleSettingsMenu() {
  if (isSettingsOpen.value) {
    closeSettingsMenu()
  } else {
    openSettingsMenu()
  }
}

function handleOpenSetupWizard() {
  closeSettingsMenu()
  showSetupWizard.value = true
}

function handleOpenCustomModal() {
  closeSettingsMenu()
  openCustomModal('official')
}

onMounted(() => {
  void scheduleStore.ensureLoaded()
})

onUnmounted(() => {
  closeSettingsMenu()
})
</script>

<template>
  <div class="page">
    <div v-if="scheduleStore.isLoading && !scheduleStore.isLoaded" class="empty-plain">
      <GraduationCap :size="28" :stroke-width="1.7" class="muted-icon" />
      <p class="empty-title">Se încarcă orarul...</p>
      <p class="empty-text">Preluăm specializările, grupele și orele din backend.</p>
    </div>

    <div v-else-if="scheduleStore.error && !scheduleStore.isLoaded" class="empty-plain">
      <GraduationCap :size="28" :stroke-width="1.7" class="muted-icon" />
      <p class="empty-title">Nu am putut încărca orarul</p>
      <p class="empty-text">{{ scheduleStore.error }}</p>
      <AppButton variant="primary" size="sm" class="empty-action-btn" @click="scheduleStore.fetchCatalog(true)">
        Reîncearcă
      </AppButton>
    </div>

    <div
      v-else-if="!scheduleStore.isConfigured || showSetupWizard"
      class="wizard-container"
    >
      <ScheduleOnboardingWizard
        :is-edit-mode="scheduleStore.isConfigured"
        @completed="showSetupWizard = false"
        @cancel="showSetupWizard = false"
      />
    </div>

    <template v-else>
      <header class="page-header">
        <div class="header-heading">
          <h1 class="main-title">
            Orar · {{ scheduleStore.currentGroup?.name || 'Grupa mea' }}
            <template v-if="scheduleStore.selectedSubgroup">
              ({{ scheduleStore.selectedSubgroup }})
            </template>
          </h1>
          <p class="subtitle">
            <template v-if="scheduleStore.currentSpecialization">
              {{ scheduleStore.currentSpecialization.name }} · Anul
              {{ scheduleStore.currentSpecialization.year }}
            </template>
            <template v-else>
              Orar personalizat UBB FMI
            </template>
          </p>
        </div>

        <div class="header-tabs-row">
          <nav class="page-tabs" role="tablist" aria-label="Săptămână orar">
            <button
              v-for="opt in weekOptions"
              :key="opt.value"
              type="button"
              role="tab"
              class="page-tab"
              :class="{ active: selectedWeek === opt.value }"
              :aria-selected="selectedWeek === opt.value"
              @click="selectedWeek = opt.value"
            >
              <span>{{ opt.label }}</span>
            </button>
          </nav>

          <div ref="settingsControlRef" class="settings-control-wrap">
            <button
              type="button"
              class="settings-btn"
              :class="{ 'is-open': isSettingsOpen }"
              title="Setări orar"
              aria-label="Setări orar"
              aria-haspopup="menu"
              :aria-expanded="isSettingsOpen"
              @click="toggleSettingsMenu"
            >
              <Settings :size="18" :stroke-width="2.1" />
            </button>

            <div v-if="isSettingsOpen" class="settings-popover" role="menu" aria-label="Setări orar">
              <button
                type="button"
                role="menuitem"
                class="settings-option"
                @click="handleOpenSetupWizard"
              >
                <GraduationCap :size="16" :stroke-width="2.1" class="settings-option-icon" />
                <span class="settings-option-text">
                  <span class="settings-option-title">Schimbă grupa / materiile</span>
                  <span class="settings-option-sub">Specializare, grupă și subgrupă</span>
                </span>
              </button>

              <button
                type="button"
                role="menuitem"
                class="settings-option"
                @click="handleOpenCustomModal"
              >
                <SlidersHorizontal :size="16" :stroke-width="2.1" class="settings-option-icon" />
                <span class="settings-option-text">
                  <span class="settings-option-title">Orar custom</span>
                  <span class="settings-option-sub">Ore individuale sau ore proprii</span>
                </span>
              </button>
            </div>
          </div>
        </div>
      </header>

      <div class="day-strip" role="tablist" aria-label="Ziua săptămânii">
        <button
          v-for="day in dayItems"
          :key="day.value"
          type="button"
          role="tab"
          class="day-btn"
          :class="{ active: selectedDay === day.value }"
          :aria-selected="selectedDay === day.value"
          @click="selectedDay = day.value"
        >
          <span class="day-label-full">{{ day.label }}</span>
          <span class="day-label-short">{{ day.shortLabel }}</span>
        </button>
      </div>

      <!-- Alerta defensiva daca au aparut suprapuneri dupa o sincronizare oficiala -->
      <div v-if="scheduleStore.hasConflicts" class="schedule-conflict-banner" role="alert">
        <AlertTriangle :size="18" class="conflict-banner-icon" />
        <div class="conflict-banner-content">
          <strong>
            Ai {{ scheduleStore.activeConflicts.length }}
            {{ scheduleStore.activeConflicts.length === 1 ? 'suprapunere' : 'suprapuneri' }} în orar
          </strong>
          <ul>
            <li v-for="(c, idx) in scheduleStore.activeConflicts" :key="idx">{{ c.message }}</li>
          </ul>
          <AppButton
            variant="outline"
            size="sm"
            class="conflict-resolve-btn"
            @click="openCustomModal('official')"
          >
            Rezolvă suprapunerile
          </AppButton>
        </div>
      </div>

      <div class="day-summary">
        <h2 class="section-label">{{ selectedDayLabel }}</h2>
        <span class="section-count">{{ summaryText }}</span>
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
              <AppBadge :variant="item.type">{{ item.typeLabel }}</AppBadge>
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
                title="Șterge ora custom"
                aria-label="Șterge ora custom"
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
                <span>Rută</span>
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
      <div v-else class="empty-schedule">
        <Coffee :size="26" :stroke-width="1.65" class="muted-icon" />
        <p class="empty-title">Nicio oră programată</p>
        <p class="empty-text">Nu ai activități pentru această zi sau săptămână.</p>
      </div>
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
  padding-bottom: calc(104px + var(--safe-bottom));
}

/* Header & underline tabs (identic cu CommunityView) */
.page-header {
  display: flex;
  flex-direction: column;
  gap: 12px;
  border-bottom: 1px solid var(--color-border);
  margin-bottom: 14px;
}

.header-heading {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.main-title {
  font-size: 1.4rem;
  font-weight: 800;
  letter-spacing: -0.025em;
  color: var(--color-text-main);
  line-height: 1.2;
}

.subtitle {
  font-size: 0.78rem;
  color: var(--color-text-muted);
  font-weight: 500;
}

.header-tabs-row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
}

.page-tabs {
  display: flex;
  align-items: center;
  gap: 22px;
}

.page-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 2px 2px 10px;
  border: none;
  background: transparent;
  color: var(--color-text-muted);
  font-family: inherit;
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: color 0.15s ease;
}

@media (hover: hover) {
  .page-tab:hover:not(.active) {
    color: var(--color-text-secondary);
  }
}

.page-tab.active {
  color: var(--color-text-main);
  font-weight: 700;
}

.page-tab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 2px;
  background: var(--color-text-main);
}

.day-strip {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 3px;
  padding: 3px;
  margin-bottom: 14px;
  border-radius: var(--radius-md);
  background: var(--color-track-bg);
  border: 1px solid var(--color-border);
}

.day-btn {
  min-height: 34px;
  padding: 6px 8px;
  border: none;
  border-radius: calc(var(--radius-md) - 3px);
  background: transparent;
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.15s ease, color 0.15s ease, box-shadow 0.15s ease;
}

@media (hover: hover) {
  .day-btn:hover:not(.active) {
    color: var(--color-text-main);
  }
}

.day-btn.active {
  background: var(--color-surface);
  color: var(--color-text-main);
  font-weight: 700;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.1);
}

.day-label-short {
  display: none;
}

.settings-control-wrap {
  position: relative;
  flex-shrink: 0;
}

.settings-btn {
  width: 36px;
  height: 36px;
  margin-bottom: 6px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  box-shadow: var(--shadow-subtle);
  transition: transform 0.12s ease, background-color 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.settings-btn:active {
  transform: scale(0.95);
}

@media (hover: hover) {
  .settings-btn:hover:not(.is-open) {
    border-color: var(--color-border-dark);
    color: var(--color-text-main);
  }
}

.settings-btn.is-open {
  background: var(--color-primary);
  color: var(--color-text-inverse);
  border-color: var(--color-primary);
}

.settings-popover {
  position: absolute;
  top: calc(100% + 6px);
  right: 0;
  width: 244px;
  max-width: calc(100vw - 32px);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-floating);
  padding: 5px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  z-index: 600;
}

.settings-option {
  width: 100%;
  min-height: 44px;
  padding: 8px 10px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.82rem;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 10px;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.14s ease, color 0.14s ease;
}

@media (hover: hover) {
  .settings-option:hover {
    background: var(--color-surface-hover);
    color: var(--color-text-main);
  }
}

.settings-option-icon {
  flex-shrink: 0;
  color: var(--color-text-secondary);
}

.settings-option-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.settings-option-title {
  color: var(--color-text-main);
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.settings-option-sub {
  font-size: 0.71rem;
  font-weight: 500;
  color: var(--color-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* Alerta conflicte */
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

/* Sumar zi discret (stil sectiuni CommunityView / ProfileView) */
.day-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  padding: 0 2px;
}

.section-label {
  font-size: 0.72rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.06em;
  color: var(--color-text-muted);
}

.section-count {
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--color-text-tertiary);
  font-variant-numeric: tabular-nums;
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
  width: 34px;
  height: 34px;
  border-radius: var(--radius-full);
  border: 1px solid var(--badge-social-border);
  background: var(--badge-social-bg);
  color: var(--badge-social-text);
  cursor: pointer;
  transition: transform 0.12s ease;
}

.edit-custom-btn:active {
  transform: scale(0.92);
}

.delete-custom-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: var(--radius-full);
  border: 1px solid var(--badge-lab-border);
  background: var(--badge-lab-bg);
  color: var(--badge-lab-text);
  cursor: pointer;
  transition: transform 0.12s ease;
}

.delete-custom-btn:active {
  transform: scale(0.92);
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
  gap: 5px;
  min-height: 32px;
  border: 1px solid var(--color-border);
  background: var(--color-surface-hover);
  color: var(--color-text-main);
  border-radius: var(--radius-full);
  padding: 5px 12px;
  font-size: 0.76rem;
  font-weight: 700;
  cursor: pointer;
  flex-shrink: 0;
  transition: transform 0.12s ease, border-color 0.15s ease;
}

.inline-route-link:active {
  transform: scale(0.95);
}

@media (hover: hover) {
  .inline-route-link:hover {
    border-color: var(--color-border-dark);
  }
}

.muted-icon {
  color: var(--color-text-tertiary);
  flex-shrink: 0;
}

/* Stari goale curate direct pe fundal */
.empty-schedule {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 8px;
  padding: 52px 20px;
}

.empty-plain {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 6px;
  padding: 36px 20px;
}

.empty-action-btn {
  margin-top: 8px;
}

.empty-title {
  font-size: 0.95rem;
  font-weight: 700;
  color: var(--color-text-main);
}

.empty-text {
  font-size: 0.8rem;
  color: var(--color-text-muted);
  max-width: 280px;
}

@media (max-width: 600px) {
  .day-btn {
    min-height: 36px;
  }

  .settings-btn {
    width: 38px;
    height: 38px;
  }

  .settings-option {
    min-height: 46px;
  }
}

@media (max-width: 480px) {
  .conflict-banner-content {
    width: 100%;
  }

  .conflict-resolve-btn {
    width: 100%;
  }
}

@media (max-width: 400px) {
  .day-label-full {
    display: none;
  }

  .day-label-short {
    display: inline;
  }
}

@media (min-width: 900px) {
  .page {
    max-width: 820px;
    padding: 32px 32px 56px;
  }

  .wizard-container {
    max-width: 640px;
    margin: 0 auto;
  }

  .page-header {
    flex-direction: row;
    align-items: flex-end;
    justify-content: space-between;
    gap: 16px;
    margin-bottom: 18px;
  }

  .header-heading {
    padding-bottom: 12px;
  }

  .header-tabs-row {
    gap: 16px;
  }

  .main-title {
    font-size: 1.6rem;
  }

  .page-tab {
    padding: 4px 2px 13px;
    font-size: 0.9rem;
  }

  .settings-btn {
    margin-bottom: 8px;
  }

  .day-strip {
    max-width: none;
    margin-bottom: 16px;
  }

  .classes-list {
    gap: 14px;
  }

  .class-card {
    padding: 18px 22px;
  }

  .subject-name {
    font-size: 1.06rem;
  }
}
</style>
