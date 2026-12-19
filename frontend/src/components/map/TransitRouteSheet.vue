<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch, type CSSProperties } from 'vue'
import {
  ArrowLeft,
  Bus,
  ChevronDown,
  ChevronRight,
  ChevronUp,
  Footprints,
  Map as MapIcon,
  TramFront,
} from 'lucide-vue-next'
import type { BuildingRouteOption, DestinationItem } from '../../types/transit'

const props = defineProps<{
  destination: DestinationItem
  travelMode: 'transit' | 'walk'
  routeOptions: BuildingRouteOption[]
  selectedOptionIndex: number
  walkOnlySummary: { distanceMeters: number; minutes: number } | null
  hasUserCoords: boolean
  locationState: 'requesting' | 'active' | 'denied' | 'unavailable'
  isCalculating: boolean
  routeError: string | null
  originLabel: string
  hasNextClassNote?: boolean
}>()

const emit = defineEmits<{
  selectOption: [index: number]
  switchToWalk: []
  requestLocation: []
  useDemoLocation: []
}>()

type SnapState = 'peek' | 'half' | 'full'

const sheetView = ref<'list' | 'details'>('list')
const snapState = ref<SnapState>('peek')
const isFull = computed(() => snapState.value === 'full')

const sheetRef = ref<HTMLDivElement | null>(null)
const scrollRef = ref<HTMLDivElement | null>(null)
const viewportWidth = ref(typeof window !== 'undefined' ? window.innerWidth : 1024)
const viewportHeight = ref(typeof window !== 'undefined' ? window.innerHeight : 800)
const isDesktop = computed(() => viewportWidth.value >= 900)
const isDragging = ref(false)
const dragHeightPx = ref<number | null>(null)

const BOTTOM_DOCK_OFFSET = 70
const DRAG_THRESHOLD = 6

let activePointerId: number | null = null
let activeTouchId: number | null = null
let startX = 0
let startY = 0
let startHeight = 0
let startTime = 0
let startOnHandle = false
let startScrollTop = 0
let dragEngaged = false
let suppressNextClick = false
let ignoreGesture = false

const isContentReady = computed(
  () =>
    props.hasUserCoords &&
    !(props.isCalculating && props.routeOptions.length === 0 && props.travelMode === 'transit'),
)

const snapHeights = computed(() => {
  const vh = viewportHeight.value
  const peek = Math.max(182, Math.min(200, Math.round(vh * 0.28)))
  const half = Math.max(360, Math.min(432, Math.round(vh * 0.56), vh - 190))
  const full = vh
  return { peek, half, full }
})

const sheetStyle = computed<CSSProperties>(() => {
  if (isDesktop.value) {
    return {}
  }

  if (!isContentReady.value) {
    return {
      bottom: 'calc(70px + var(--safe-bottom))',
      maxHeight: '44dvh',
    }
  }

  const { half, full } = snapHeights.value
  const h = isDragging.value && dragHeightPx.value !== null
    ? dragHeightPx.value
    : snapHeights.value[snapState.value]

  const fullProgress = Math.max(0, Math.min(1, (h - half) / Math.max(1, full - half)))
  const bottomPx = Math.round(BOTTOM_DOCK_OFFSET * (1 - fullProgress))
  const sideInsetPx = Math.round(12 * (1 - fullProgress))
  const radiusPx = fullProgress >= 0.98 ? 0 : Math.round(20 * (1 - fullProgress))

  const bottomValue =
    bottomPx <= 0
      ? '0px'
      : `calc(${bottomPx}px + var(--safe-bottom) * ${(1 - fullProgress).toFixed(3)})`

  return {
    height: `${h}px`,
    maxHeight: `${full}px`,
    bottom: bottomValue,
    left: `${sideInsetPx}px`,
    right: `${sideInsetPx}px`,
    maxWidth: fullProgress > 0.05 ? 'none' : '480px',
    borderRadius: `${radiusPx}px`,
  }
})

function handleViewportResize() {
  viewportWidth.value = window.innerWidth
  viewportHeight.value = window.innerHeight
}

function getCurrentHeight(): number {
  return sheetRef.value?.getBoundingClientRect().height ?? snapHeights.value[snapState.value]
}

function canPullFromTarget(target: EventTarget | null): boolean {
  const el = target as HTMLElement | null
  return Boolean(el?.closest('.sheet-handle-btn, .full-topbar, .list-header, .details-header, .walk-header'))
}

function beginGesture(clientX: number, clientY: number, target: EventTarget | null) {
  if (isDesktop.value) {
    ignoreGesture = true
    return
  }
  startX = clientX
  startY = clientY
  startHeight = getCurrentHeight()
  startTime = performance.now()
  startOnHandle = canPullFromTarget(target)
  startScrollTop = scrollRef.value?.scrollTop ?? 0
  dragEngaged = false
  ignoreGesture = false
}

function moveGesture(clientX: number, clientY: number): boolean {
  if (ignoreGesture) return false

  const dx = clientX - startX
  const deltaY = startY - clientY // positive = dragging UP

  if (!dragEngaged) {
    if (Math.abs(deltaY) < DRAG_THRESHOLD && Math.abs(dx) < DRAG_THRESHOLD) {
      return false
    }

    // Horizontal swipe -> let normal clicks/interactions proceed
    if (Math.abs(dx) > Math.abs(deltaY)) {
      ignoreGesture = true
      return false
    }

    // When fullscreen and not dragging from handle/header, let inner list scroll
    if (snapState.value === 'full' && !startOnHandle) {
      const currentScrollTop = scrollRef.value?.scrollTop ?? 0
      const pullingDownAtTop = deltaY < 0 && startScrollTop <= 0 && currentScrollTop <= 0
      if (!pullingDownAtTop) {
        ignoreGesture = true
        return false
      }
    }

    dragEngaged = true
    isDragging.value = true
  }

  const { peek, full } = snapHeights.value
  const minH = Math.max(120, peek - 28)
  const maxH = full
  const nextHeight = Math.max(minH, Math.min(maxH, startHeight + deltaY))
  dragHeightPx.value = Math.round(nextHeight)
  return true
}

function finishGesture(clientY: number) {
  if (dragEngaged && dragHeightPx.value !== null) {
    const { peek, half, full } = snapHeights.value
    const currentH = dragHeightPx.value
    const elapsed = Math.max(1, performance.now() - startTime)
    const velocityY = (startY - clientY) / elapsed

    let nextState: SnapState = snapState.value
    if (velocityY > 0.4) {
      if (currentH > (half + full) / 2) {
        nextState = 'full'
      } else {
        nextState = snapState.value === 'peek' ? 'half' : 'full'
      }
    } else if (velocityY < -0.4) {
      if (currentH < (peek + half) / 2) {
        nextState = 'peek'
      } else {
        nextState = snapState.value === 'full' ? 'half' : 'peek'
      }
    } else {
      const candidates: [SnapState, number][] = [
        ['peek', Math.abs(currentH - peek)],
        ['half', Math.abs(currentH - half)],
        ['full', Math.abs(currentH - full)],
      ]
      candidates.sort((a, b) => a[1] - b[1])
      nextState = candidates[0]![0]
    }

    snapState.value = nextState
    if (nextState !== 'full' && scrollRef.value) {
      scrollRef.value.scrollTop = 0
    }

    suppressNextClick = true
    setTimeout(() => {
      suppressNextClick = false
    }, 80)
  }

  isDragging.value = false
  dragHeightPx.value = null
  dragEngaged = false
  ignoreGesture = false
}

// Mouse / stylus pointer events (touch is handled cleanly by touch listeners below)
function detachMouseListeners() {
  window.removeEventListener('pointermove', onMouseMove)
  window.removeEventListener('pointerup', onMouseUp)
  window.removeEventListener('pointercancel', onMouseUp)
}

function onPointerDown(event: PointerEvent) {
  if (!isContentReady.value) return
  if (event.pointerType === 'touch') return
  if (event.button !== 0) return

  activePointerId = event.pointerId
  beginGesture(event.clientX, event.clientY, event.target)
  window.addEventListener('pointermove', onMouseMove)
  window.addEventListener('pointerup', onMouseUp)
  window.addEventListener('pointercancel', onMouseUp)
}

function onMouseMove(event: PointerEvent) {
  if (event.pointerId !== activePointerId) return
  moveGesture(event.clientX, event.clientY)
}

function onMouseUp(event: PointerEvent) {
  if (event.pointerId !== activePointerId) return
  detachMouseListeners()
  finishGesture(event.clientY)
  activePointerId = null
}

// Touch events (non-passive touchmove allows smooth drag without browser pull-to-refresh)
function onTouchStart(event: TouchEvent) {
  if (!isContentReady.value) return
  const touch = event.changedTouches[0]
  if (!touch) return
  activeTouchId = touch.identifier
  beginGesture(touch.clientX, touch.clientY, event.target)
}

function onTouchMove(event: TouchEvent) {
  if (activeTouchId === null) return
  const touch = Array.from(event.touches).find((t) => t.identifier === activeTouchId)
  if (!touch) return
  const consumed = moveGesture(touch.clientX, touch.clientY)
  if (consumed && event.cancelable) {
    event.preventDefault()
  }
}

function onTouchEnd(event: TouchEvent) {
  if (activeTouchId === null) return
  const touch = Array.from(event.changedTouches).find((t) => t.identifier === activeTouchId)
  if (!touch) return
  finishGesture(touch.clientY)
  activeTouchId = null
}

function onSheetClickCapture(event: MouseEvent) {
  if (!suppressNextClick) return
  event.stopPropagation()
  event.preventDefault()
  suppressNextClick = false
}

onMounted(() => {
  window.addEventListener('resize', handleViewportResize)
  const sheet = sheetRef.value
  if (sheet) {
    sheet.addEventListener('touchmove', onTouchMove, { passive: false })
  }
})

onUnmounted(() => {
  window.removeEventListener('resize', handleViewportResize)
  detachMouseListeners()
  const sheet = sheetRef.value
  if (sheet) {
    sheet.removeEventListener('touchmove', onTouchMove)
  }
})

watch(
  () => props.destination.id,
  () => {
    sheetView.value = 'list'
    snapState.value = 'peek'
    if (scrollRef.value) scrollRef.value.scrollTop = 0
  },
)

watch(
  () => props.travelMode,
  (mode) => {
    if (mode === 'transit') {
      sheetView.value = 'list'
    }
  },
)

watch(
  () => props.selectedOptionIndex,
  (newIdx, oldIdx) => {
    if (isDesktop.value) return
    if (newIdx >= 0 && oldIdx >= 0 && newIdx !== oldIdx && sheetView.value === 'list') {
      collapseToPeek(false)
      nextTick(() => {
        const selectedEl = scrollRef.value?.querySelector('.gm-route-item.is-selected')
        if (selectedEl instanceof HTMLElement) {
          selectedEl.scrollIntoView({ block: 'nearest' })
        }
      })
    }
  },
)

const orderedRouteEntries = computed(() =>
  props.routeOptions.map((opt, index) => ({ opt, index })),
)

const activeOption = computed<BuildingRouteOption | null>(() => {
  if (props.travelMode !== 'transit') return null
  if (props.selectedOptionIndex >= 0 && props.routeOptions[props.selectedOptionIndex]) {
    return props.routeOptions[props.selectedOptionIndex]!
  }
  return props.routeOptions[0] ?? null
})

function formatClockTime(offsetMinutes: number): string {
  const safeOffset = Number.isFinite(offsetMinutes) ? Math.max(0, Math.round(offsetMinutes)) : 0
  const target = new Date(Date.now() + safeOffset * 60000)
  const hh = String(target.getHours()).padStart(2, '0')
  const mm = String(target.getMinutes()).padStart(2, '0')
  return `${hh}:${mm}`
}

function formatDistance(meters: number): string {
  const safe = Number.isFinite(meters) ? Math.max(0, Math.round(meters)) : 0
  if (safe < 1000) return `${safe} m`
  return `${(safe / 1000).toFixed(1).replace('.', ',')} km`
}

function getVehicleTypeLabel(routeType?: number): string {
  if (routeType === 11) return 'troleibuzul'
  if (routeType === 0) return 'tramvaiul'
  return 'autobuzul'
}

function isTram(routeType?: number): boolean {
  return routeType === 0
}

function handleCardClick(idx: number) {
  if (idx === props.selectedOptionIndex) {
    sheetView.value = 'details'
    if (snapState.value === 'peek') snapState.value = 'half'
  } else {
    emit('selectOption', idx)
    if (!isDesktop.value) collapseToPeek(false)
  }
}

function openDetails(idx: number) {
  sheetView.value = 'details'
  emit('selectOption', idx)
  if (snapState.value === 'peek') snapState.value = 'half'
}

function collapseToPeek(resetScroll = true) {
  snapState.value = 'peek'
  if (resetScroll && scrollRef.value) scrollRef.value.scrollTop = 0
}

function cycleSnap() {
  if (snapState.value === 'peek') {
    snapState.value = 'half'
  } else if (snapState.value === 'half') {
    snapState.value = 'full'
  } else {
    snapState.value = 'peek'
    if (scrollRef.value) scrollRef.value.scrollTop = 0
  }
}
</script>

<template>
  <div
    ref="sheetRef"
    class="route-sheet"
    :class="[
      `snap-${snapState}`,
      {
        'is-dragging': isDragging,
        'is-ready': isContentReady,
        'is-desktop': isDesktop,
        'has-next-class-note': hasNextClassNote,
      },
    ]"
    :style="sheetStyle"
    @pointerdown="onPointerDown"
    @touchstart.passive="onTouchStart"
    @touchend="onTouchEnd"
    @touchcancel="onTouchEnd"
    @click.capture="onSheetClickCapture"
  >
    <!-- Fullscreen top bar -->
    <div v-if="!isDesktop && isFull" class="full-topbar">
      <button
        type="button"
        class="sheet-handle-btn full-handle"
        aria-label="Restrânge panoul"
        @click="collapseToPeek()"
      >
        <span class="sheet-handle" />
      </button>
      <div class="full-topbar-row">
        <div class="full-dest-copy">
          <span class="full-dest-label">Destinație</span>
          <strong class="full-dest-title">{{ destination.title }}</strong>
        </div>
        <button type="button" class="map-back-pill" @click="collapseToPeek()">
          <MapIcon :size="14" :stroke-width="2.2" />
          <span>Hartă</span>
        </button>
      </div>
    </div>

    <button
      v-else-if="!isDesktop"
      type="button"
      class="sheet-handle-btn"
      :aria-label="snapState === 'half' ? 'Extinde pe tot ecranul' : 'Arată toate rutele'"
      @click="cycleSnap"
    >
      <span class="sheet-handle" />
    </button>

    <div ref="scrollRef" class="sheet-scroll">
      <!-- Fara GPS -->
      <div v-if="!hasUserCoords" class="status-box">
        <div class="status-copy">
          <strong class="status-title">
            {{
              locationState === 'requesting'
                ? 'Se solicită locația ta...'
                : locationState === 'denied'
                  ? 'Accesul la locație este blocat.'
                  : 'Locația este necesară pentru traseu.'
            }}
          </strong>
          <p class="status-sub">
            {{
              locationState === 'requesting'
                ? 'Acceptă permisiunea de localizare în browser.'
                : locationState === 'denied'
                  ? 'Permite localizarea din bara de adresă, apoi reîncearcă.'
                  : 'Verifică dacă serviciul de localizare este activ pe dispozitiv.'
            }}
          </p>
        </div>
        <div class="status-actions">
          <button
            v-if="locationState === 'denied' || locationState === 'unavailable'"
            type="button"
            class="primary-pill-btn"
            @click="emit('requestLocation')"
          >
            Reîncearcă
          </button>
          <button
            type="button"
            class="secondary-pill-btn"
            @click="emit('useDemoLocation')"
          >
            Hasdeu (Demo)
          </button>
        </div>
      </div>

      <!-- Se incarca -->
      <div
        v-else-if="isCalculating && routeOptions.length === 0 && travelMode === 'transit'"
        class="status-box"
      >
        <strong class="status-title">Se caută cele mai bune rute...</strong>
        <p class="status-sub">Verificăm liniile CTP și vehiculele disponibile.</p>
      </div>

      <!-- MOD TRANSPORT: LISTA RUTE -->
      <template v-else-if="travelMode === 'transit' && sheetView === 'list'">
        <div v-if="routeOptions.length > 0" class="list-view">
          <div class="list-header">
            <div class="list-header-title">
              <span>Rute sugerate</span>
              <span class="list-count">{{ routeOptions.length }}</span>
            </div>
            <button
              v-if="!isDesktop"
              type="button"
              class="expand-btn"
              :aria-label="isFull ? 'Restrânge' : 'Extinde'"
              @click="cycleSnap"
            >
              <ChevronDown v-if="isFull" :size="18" :stroke-width="2.2" />
              <ChevronUp v-else :size="18" :stroke-width="2.2" />
            </button>
          </div>

          <div class="routes-list">
            <div
              v-for="entry in orderedRouteEntries"
              :key="`${entry.opt.routeId}-${entry.index}`"
              class="gm-route-item"
              :class="{ 'is-selected': entry.index === selectedOptionIndex }"
              role="button"
              tabindex="0"
              @click="handleCardClick(entry.index)"
              @keydown.enter.prevent="handleCardClick(entry.index)"
              @keydown.space.prevent="handleCardClick(entry.index)"
            >
              <div class="route-top-row">
                <span class="route-clock-range">
                  {{ formatClockTime(0) }} – {{ formatClockTime(entry.opt.totalMinutes) }}
                </span>
                <span class="route-duration">{{ entry.opt.totalMinutes }} min</span>
              </div>

              <div class="leg-chain">
                <span class="leg-walk">
                  <Footprints :size="13" :stroke-width="2.2" />
                  <span>{{ entry.opt.walkToStopMinutes }}</span>
                </span>
                <ChevronRight :size="13" class="leg-sep" />
                <span class="line-badge">
                  <TramFront v-if="isTram(entry.opt.routeType)" :size="12" :stroke-width="2.4" />
                  <Bus v-else :size="12" :stroke-width="2.4" />
                  <span>{{ entry.opt.routeShortName }}</span>
                </span>
                <ChevronRight :size="13" class="leg-sep" />
                <span class="leg-walk">
                  <Footprints :size="13" :stroke-width="2.2" />
                  <span>{{ entry.opt.walkToBuildingMinutes }}</span>
                </span>
              </div>

              <div class="route-meta-row">
                <div class="route-meta-left">
                  <span v-if="entry.opt.liveEstimate" class="live-chip">
                    <span class="live-dot" />
                    Live{{ entry.opt.vehicleLabel ? ` #${entry.opt.vehicleLabel}` : '' }}
                  </span>
                  <span class="route-sub-text">
                    Plecare în {{ entry.opt.busArrivesInMinutes }} min · {{ entry.opt.boardStop.stopName }}
                  </span>
                </div>

                <div class="route-meta-right">
                  <span v-if="entry.index === 0 && routeOptions.length > 1" class="fastest-tag">
                    Rapidă
                  </span>
                  <button
                    type="button"
                    class="steps-link"
                    @click.stop="openDetails(entry.index)"
                  >
                    <span>Pași</span>
                    <ChevronRight :size="13" :stroke-width="2.4" />
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div v-else class="status-box">
          <strong class="status-title">Nu există o linie directă</strong>
          <p class="status-sub">
            {{ routeError || 'Cel mai rapid este să mergi pe jos către destinație.' }}
          </p>
          <div class="status-actions">
            <button
              type="button"
              class="primary-pill-btn"
              @click="emit('switchToWalk')"
            >
              Vezi traseul pe jos
            </button>
          </div>
        </div>
      </template>

      <!-- MOD TRANSPORT: DETALII PAS CU PAS -->
      <template v-else-if="travelMode === 'transit' && sheetView === 'details' && activeOption">
        <div class="details-header">
          <button
            type="button"
            class="back-to-list-btn"
            @click="sheetView = 'list'"
          >
            <ArrowLeft :size="15" :stroke-width="2.3" />
            <span>Rute</span>
          </button>
          <div class="details-summary">
            <strong class="details-duration">{{ activeOption.totalMinutes }} min</strong>
            <span class="details-range">
              {{ formatClockTime(0) }} – {{ formatClockTime(activeOption.totalMinutes) }}
            </span>
          </div>
        </div>

        <div class="gm-timeline">
          <div class="tl-row">
            <span class="tl-time">{{ formatClockTime(0) }}</span>
            <div class="tl-rail">
              <span class="tl-node origin" />
              <span class="tl-connector walk" />
            </div>
            <div class="tl-body">
              <strong class="tl-title">{{ originLabel }}</strong>
            </div>
          </div>

          <div class="tl-row leg-row">
            <span class="tl-time" />
            <div class="tl-rail">
              <span class="tl-connector walk" />
            </div>
            <div class="tl-body">
              <p class="tl-leg-text">
                <Footprints :size="13" :stroke-width="2.1" class="inline-icon" />
                <span>
                  Mers pe jos · {{ activeOption.walkToStopMinutes }} min ({{ formatDistance(activeOption.boardStop.walkMeters) }})
                </span>
              </p>
            </div>
          </div>

          <div class="tl-row">
            <span class="tl-time">{{ formatClockTime(activeOption.walkToStopMinutes) }}</span>
            <div class="tl-rail">
              <span class="tl-node stop" />
              <span class="tl-connector transit" />
            </div>
            <div class="tl-body">
              <strong class="tl-title">{{ activeOption.boardStop.stopName }}</strong>
              <span class="tl-sub">
                Urcare · plecare în {{ activeOption.busArrivesInMinutes }} min
              </span>
            </div>
          </div>

          <div class="tl-row leg-row">
            <span class="tl-time" />
            <div class="tl-rail">
              <span class="tl-connector transit" />
            </div>
            <div class="tl-body">
              <div class="tl-transit-card">
                <div class="tl-transit-top">
                  <span class="line-badge">
                    <TramFront v-if="isTram(activeOption.routeType)" :size="12" :stroke-width="2.4" />
                    <Bus v-else :size="12" :stroke-width="2.4" />
                    <span>{{ activeOption.routeShortName }}</span>
                  </span>
                  <span v-if="activeOption.liveEstimate" class="live-chip">
                    <span class="live-dot" />
                    Live{{ activeOption.vehicleLabel ? ` #${activeOption.vehicleLabel}` : '' }}
                  </span>
                </div>
                <p v-if="activeOption.headsign || activeOption.routeLongName" class="tl-headsign">
                  {{ activeOption.headsign || activeOption.routeLongName }}
                </p>
                <span class="tl-sub">
                  {{ activeOption.rideMinutes }} min cu {{ getVehicleTypeLabel(activeOption.routeType) }}
                </span>
              </div>
            </div>
          </div>

          <div class="tl-row">
            <span class="tl-time">
              {{ formatClockTime(activeOption.totalMinutes - activeOption.walkToBuildingMinutes) }}
            </span>
            <div class="tl-rail">
              <span class="tl-node stop" />
              <span class="tl-connector walk" />
            </div>
            <div class="tl-body">
              <strong class="tl-title">{{ activeOption.alightStop.stopName }}</strong>
              <span class="tl-sub">Coborâre</span>
            </div>
          </div>

          <div class="tl-row leg-row">
            <span class="tl-time" />
            <div class="tl-rail">
              <span class="tl-connector walk" />
            </div>
            <div class="tl-body">
              <p class="tl-leg-text">
                <Footprints :size="13" :stroke-width="2.1" class="inline-icon" />
                <span>
                  Mers pe jos · {{ activeOption.walkToBuildingMinutes }} min ({{ formatDistance(activeOption.alightStop.walkMeters) }})
                </span>
              </p>
            </div>
          </div>

          <div class="tl-row">
            <span class="tl-time">{{ formatClockTime(activeOption.totalMinutes) }}</span>
            <div class="tl-rail">
              <span class="tl-node dest" />
            </div>
            <div class="tl-body">
              <strong class="tl-title">{{ destination.title }}</strong>
              <span v-if="destination.subtitle" class="tl-sub">{{ destination.subtitle }}</span>
            </div>
          </div>
        </div>
      </template>

      <!-- MOD PE JOS -->
      <template v-else-if="travelMode === 'walk'">
        <div class="walk-header">
          <div class="walk-duration-line">
            <strong class="walk-minutes">{{ walkOnlySummary?.minutes || 5 }} min</strong>
            <span v-if="walkOnlySummary" class="walk-distance">
              ({{ formatDistance(walkOnlySummary.distanceMeters) }})
            </span>
          </div>
          <p class="walk-arrival">
            Sosire estimată la {{ formatClockTime(walkOnlySummary?.minutes || 5) }}
          </p>
          <p v-if="routeError" class="walk-error-note">{{ routeError }}</p>
        </div>

        <div class="gm-timeline">
          <div class="tl-row">
            <span class="tl-time">{{ formatClockTime(0) }}</span>
            <div class="tl-rail">
              <span class="tl-node origin" />
              <span class="tl-connector walk" />
            </div>
            <div class="tl-body">
              <strong class="tl-title">{{ originLabel }}</strong>
            </div>
          </div>

          <div class="tl-row leg-row">
            <span class="tl-time" />
            <div class="tl-rail">
              <span class="tl-connector walk" />
            </div>
            <div class="tl-body">
              <p class="tl-leg-text">
                <Footprints :size="13" :stroke-width="2.1" class="inline-icon" />
                <span>
                  Mers pe jos direct · {{ walkOnlySummary ? formatDistance(walkOnlySummary.distanceMeters) : 'traseu direct' }}
                </span>
              </p>
            </div>
          </div>

          <div class="tl-row">
            <span class="tl-time">{{ formatClockTime(walkOnlySummary?.minutes || 5) }}</span>
            <div class="tl-rail">
              <span class="tl-node dest" />
            </div>
            <div class="tl-body">
              <strong class="tl-title">{{ destination.title }}</strong>
              <span v-if="destination.subtitle" class="tl-sub">{{ destination.subtitle }}</span>
            </div>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.route-sheet {
  position: fixed;
  left: 12px;
  right: 12px;
  bottom: calc(70px + var(--safe-bottom));
  max-width: 480px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  background: var(--color-surface-glass-strong);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-floating);
  border-radius: var(--radius-lg);
  overflow: hidden;
  z-index: 1100;
  transition:
    height 0.28s cubic-bezier(0.16, 1, 0.3, 1),
    max-height 0.28s cubic-bezier(0.16, 1, 0.3, 1),
    bottom 0.28s cubic-bezier(0.16, 1, 0.3, 1),
    left 0.28s cubic-bezier(0.16, 1, 0.3, 1),
    right 0.28s cubic-bezier(0.16, 1, 0.3, 1),
    border-radius 0.28s cubic-bezier(0.16, 1, 0.3, 1);
}

.route-sheet.is-ready {
  cursor: grab;
  user-select: none;
  touch-action: none;
}

.route-sheet.snap-full {
  border-left: none;
  border-right: none;
  border-bottom: none;
  touch-action: pan-y;
}

.route-sheet.is-dragging {
  transition: none !important;
  cursor: grabbing;
}

.sheet-handle-btn {
  width: 100%;
  padding: 10px 0 6px;
  border: none;
  background: transparent;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: inherit;
  touch-action: none;
  flex-shrink: 0;
}

.sheet-handle {
  width: 38px;
  height: 4px;
  border-radius: var(--radius-full);
  background: var(--color-border-dark);
}

/* Fullscreen top bar */
.full-topbar {
  padding-top: var(--safe-top);
  border-bottom: 1px solid var(--color-border-subtle);
  background: var(--color-surface);
  flex-shrink: 0;
  touch-action: none;
}

.full-handle {
  padding: 10px 0 4px;
}

.full-topbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 6px 14px 12px;
}

.full-dest-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.full-dest-label {
  font-size: 0.68rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: var(--color-text-muted);
}

.full-dest-title {
  font-size: 0.98rem;
  font-weight: 800;
  color: var(--color-text-main);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.map-back-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 36px;
  padding: 6px 12px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface-hover);
  color: var(--color-text-main);
  font-family: inherit;
  font-size: 0.78rem;
  font-weight: 700;
  cursor: pointer;
  flex-shrink: 0;
}

.sheet-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: hidden;
  padding: 4px 14px 14px;
}

.route-sheet.snap-full .sheet-scroll {
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  padding: 12px 16px calc(24px + var(--safe-bottom));
}

/* Status / empty / no GPS */
.status-box {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 6px 2px;
}

.status-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.status-title {
  font-size: 0.94rem;
  font-weight: 700;
  color: var(--color-text-main);
}

.status-sub {
  font-size: 0.78rem;
  color: var(--color-text-muted);
  line-height: 1.4;
}

.status-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 2px;
}

.primary-pill-btn,
.secondary-pill-btn {
  min-height: 36px;
  padding: 7px 14px;
  border-radius: var(--radius-full);
  font-family: inherit;
  font-size: 0.78rem;
  font-weight: 700;
  cursor: pointer;
}

.primary-pill-btn {
  border: none;
  background: var(--color-primary);
  color: var(--color-text-inverse);
}

.secondary-pill-btn {
  border: 1px solid var(--color-border-dark);
  background: var(--color-surface);
  color: var(--color-text-main);
}

/* List header */
.list-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  padding: 0 2px;
}

.list-header-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 0.74rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: var(--color-text-muted);
}

.list-count {
  font-variant-numeric: tabular-nums;
  padding: 1px 6px;
  border-radius: var(--radius-full);
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
}

.expand-btn {
  width: 30px;
  height: 30px;
  border: none;
  border-radius: var(--radius-full);
  background: transparent;
  color: var(--color-text-muted);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

/* Route list cards */
.routes-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.gm-route-item {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 11px 12px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  cursor: pointer;
  transition: border-color 0.15s ease, background-color 0.15s ease, transform 0.12s ease;
}

.gm-route-item:active {
  transform: scale(0.99);
}

.gm-route-item.is-selected {
  border-color: #2563eb;
  background: var(--color-bg);
}

:global(:root[data-theme='dark']) .gm-route-item.is-selected {
  border-color: #60a5fa;
}

.route-top-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
}

.route-clock-range {
  font-size: 0.86rem;
  font-weight: 700;
  color: var(--color-text-main);
  font-variant-numeric: tabular-nums;
}

.route-duration {
  font-size: 0.96rem;
  font-weight: 800;
  color: var(--color-text-main);
  font-variant-numeric: tabular-nums;
}

/* Visual leg chain */
.leg-chain {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
}

.leg-walk {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 0.75rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  font-variant-numeric: tabular-nums;
}

.leg-sep {
  color: var(--color-text-tertiary);
}

.line-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 6px;
  background: #2563eb;
  color: #ffffff;
  font-size: 0.75rem;
  font-weight: 800;
  line-height: 1.3;
  letter-spacing: -0.01em;
}

.route-meta-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.route-meta-left {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  flex: 1;
}

.live-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 0.69rem;
  font-weight: 700;
  color: var(--status-live-text);
  white-space: nowrap;
  flex-shrink: 0;
}

.live-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--status-live-dot);
}

.route-sub-text {
  font-size: 0.74rem;
  color: var(--color-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.route-meta-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.fastest-tag {
  font-size: 0.68rem;
  font-weight: 700;
  color: var(--status-live-text);
  background: var(--status-live-bg);
  border: 1px solid var(--badge-curs-border);
  padding: 2px 7px;
  border-radius: var(--radius-full);
}

.steps-link {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px 6px;
  border: none;
  border-radius: var(--radius-xs);
  background: transparent;
  color: var(--color-text-main);
  font-family: inherit;
  font-size: 0.74rem;
  font-weight: 700;
  cursor: pointer;
}

@media (hover: hover) {
  .steps-link:hover {
    background: var(--color-surface-hover);
  }
}

/* Details header */
.details-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding-bottom: 10px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--color-border-subtle);
}

.back-to-list-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-height: 32px;
  padding: 4px 10px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-full);
  background: var(--color-surface);
  color: var(--color-text-main);
  font-family: inherit;
  font-size: 0.76rem;
  font-weight: 700;
  cursor: pointer;
}

.details-summary {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.details-duration {
  font-size: 1rem;
  font-weight: 800;
  color: var(--color-text-main);
  font-variant-numeric: tabular-nums;
}

.details-range {
  font-size: 0.76rem;
  font-weight: 600;
  color: var(--color-text-muted);
  font-variant-numeric: tabular-nums;
}

/* Walk header */
.walk-header {
  padding-bottom: 10px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--color-border-subtle);
}

.walk-duration-line {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.walk-minutes {
  font-size: 1.12rem;
  font-weight: 800;
  color: var(--color-text-main);
  font-variant-numeric: tabular-nums;
}

.walk-distance {
  font-size: 0.86rem;
  font-weight: 600;
  color: var(--color-text-muted);
}

.walk-arrival {
  font-size: 0.76rem;
  color: var(--color-text-secondary);
  margin-top: 2px;
}

.walk-error-note {
  font-size: 0.73rem;
  color: var(--badge-lab-text);
  margin-top: 4px;
}

/* Vertical Google Maps timeline */
.gm-timeline {
  display: flex;
  flex-direction: column;
}

.tl-row {
  display: grid;
  grid-template-columns: 42px 20px 1fr;
  gap: 8px;
  min-height: 28px;
}

.tl-row.leg-row {
  min-height: 36px;
}

.tl-time {
  font-size: 0.75rem;
  font-weight: 700;
  color: var(--color-text-main);
  font-variant-numeric: tabular-nums;
  padding-top: 1px;
  text-align: right;
}

.tl-rail {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.tl-node {
  position: relative;
  z-index: 2;
  margin-top: 4px;
  width: 11px;
  height: 11px;
  border-radius: 50%;
  flex-shrink: 0;
}

.tl-node.origin {
  background: #2563eb;
  box-shadow: 0 0 0 2.5px rgba(37, 99, 235, 0.22);
}

.tl-node.stop {
  background: var(--color-surface);
  border: 2.5px solid #2563eb;
}

.tl-node.dest {
  background: #ef4444;
  box-shadow: 0 0 0 2.5px rgba(239, 68, 68, 0.22);
}

.tl-connector {
  flex: 1;
  min-height: 14px;
}

.tl-connector.walk {
  width: 0;
  border-left: 2px dotted var(--color-text-tertiary);
}

.tl-connector.transit {
  width: 4px;
  border-radius: 2px;
  background: #2563eb;
}

.tl-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding-bottom: 10px;
  min-width: 0;
}

.tl-title {
  font-size: 0.84rem;
  font-weight: 700;
  color: var(--color-text-main);
  line-height: 1.3;
}

.tl-sub {
  font-size: 0.73rem;
  color: var(--color-text-muted);
}

.tl-leg-text {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 0.78rem;
  color: var(--color-text-secondary);
  padding: 2px 0;
}

.inline-icon {
  color: var(--color-text-muted);
  flex-shrink: 0;
}

.tl-transit-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  background: var(--color-bg);
  border: 1px solid var(--color-border);
}

.tl-transit-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.tl-headsign {
  font-size: 0.78rem;
  font-weight: 600;
  color: var(--color-text-main);
  line-height: 1.35;
}

@media (min-width: 900px) {
  .route-sheet {
    top: 174px;
    left: calc(var(--sidebar-width) + 16px);
    right: auto;
    bottom: auto;
    width: 392px;
    max-width: calc(100vw - var(--sidebar-width) - 96px);
    max-height: calc(100dvh - 190px);
    height: auto;
    margin: 0;
    border-radius: var(--radius-lg);
    cursor: default;
    user-select: auto;
    touch-action: auto;
  }

  .route-sheet.has-next-class-note {
    top: 204px;
    max-height: calc(100dvh - 220px);
  }

  .route-sheet.is-ready {
    cursor: default;
    user-select: auto;
    touch-action: auto;
  }
}
</style>
