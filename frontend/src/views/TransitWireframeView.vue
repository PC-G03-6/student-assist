<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  ArrowRight,
  Building2,
  Bus,
  Clock,
  Compass,
  Footprints,
  GraduationCap,
  MapPin,
  Search,
  Sparkles,
  X,
} from 'lucide-vue-next'
import TransitMap from '../components/map/TransitMap.vue'
import type {
  AlternativeRouteOverlay,
  BuildingRouteOption,
  DestinationItem,
  RenderedRouteData,
  TransitStop,
  UserLocation,
} from '../types/transit'
import type { FacultyPoi, StudentSpot } from '../types/community'
import { transitService } from '../services/transitService'
import { SCHEDULE_ORIGINS } from '../constants/uiOptions'
import { useScheduleStore } from '../stores/scheduleStore'
import { useSpotsStore } from '../stores/spotsStore'

const route = useRoute()
const scheduleStore = useScheduleStore()
const spotsStore = useSpotsStore()

const selectedLine = ref('all')
const showFacultyPois = ref(true)
const showStudentSpots = ref(false)

// Cautare & Destinatie
const searchQuery = ref('')
const isSearchFocused = ref(false)
const searchResults = ref<DestinationItem[]>([])
const selectedDestination = ref<DestinationItem | null>(null)
const selectedLineInfo = ref<DestinationItem | null>(null)

const routeOptions = ref<BuildingRouteOption[]>([])
const selectedOptionIndex = ref(0)
const walkOnlySummary = ref<{ distanceMeters: number; minutes: number } | null>(null)
const activeRouteData = ref<RenderedRouteData | null>(null)
const isCalculatingRoute = ref(false)
const routeError = ref<string | null>(null)

let routeRequestId = 0

const activeRoute = computed<BuildingRouteOption | null>(() =>
  selectedOptionIndex.value >= 0
    ? routeOptions.value[selectedOptionIndex.value] ?? null
    : null,
)

const alternativeRouteOverlays = computed<AlternativeRouteOverlay[]>(() =>
  routeOptions.value
    .map((opt, index) => {
      if (index === selectedOptionIndex.value) return null
      const cleaned = transitService.cleanPolyline(
        (opt.path || [])
          .filter((p) => Number.isFinite(p.latitude) && Number.isFinite(p.longitude))
          .map((p) => [p.latitude, p.longitude] as [number, number]),
      )
      if (cleaned.length < 2) return null
      return {
        index,
        lineName: opt.routeShortName || 'CTP',
        totalMinutes: opt.totalMinutes,
        path: cleaned,
      }
    })
    .filter((item): item is AlternativeRouteOverlay => item !== null),
)

const transitMapRef = ref<InstanceType<typeof TransitMap> | null>(null)
const locationState = ref<'requesting' | 'active' | 'denied' | 'unavailable'>('requesting')
const userCoords = ref<{ latitude: number; longitude: number } | null>(null)
const lastRoutedCoords = ref<{
  latitude: number
  longitude: number
} | null>(null)

function formatClockTime(offsetMinutes: number): string {
  const now = new Date()
  const target = new Date(now.getTime() + offsetMinutes * 60000)
  const hh = String(target.getHours()).padStart(2, '0')
  const mm = String(target.getMinutes()).padStart(2, '0')
  return `${hh}:${mm}`
}

function getVehicleTypeLabel(routeType?: number): string {
  if (routeType === 11) return 'troleibuzul'
  if (routeType === 0) return 'tramvaiul'
  return 'autobuzul'
}

function resolveLineColor(_lineName?: string): string {
  return '#7c3aed'
}

async function performDestinationSearch(rawQuery: string): Promise<DestinationItem[]> {
  const baseResults = await transitService.searchDestinations(rawQuery)
  const q = rawQuery.trim().toLowerCase()

  const existingBuildingIds = new Set(
    baseResults.filter((r) => r.buildingId != null).map((r) => r.buildingId!),
  )

  const poiResults: DestinationItem[] = scheduleStore.facultyPois
    .filter((p) => {
      if (p.buildingId && existingBuildingIds.has(p.buildingId)) return false
      if (!q) return p.category !== 'building'
      return (
        p.name.toLowerCase().includes(q) ||
        p.shortName.toLowerCase().includes(q) ||
        p.categoryLabel.toLowerCase().includes(q) ||
        p.address.toLowerCase().includes(q)
      )
    })
    .slice(0, 4)
    .map((p) => ({
      id: p.id,
      type: 'poi',
      title: p.name,
      subtitle: `${p.categoryLabel} • ${p.address}`,
      latitude: p.latitude,
      longitude: p.longitude,
      buildingId: p.buildingId,
      address: p.address,
      poiCategory: p.categoryLabel,
    }))

  const spotResults: DestinationItem[] = spotsStore.spots
    .filter((s) => {
      if (!q) return false
      return (
        s.name.toLowerCase().includes(q) ||
        s.neighborhood.toLowerCase().includes(q) ||
        s.categoryLabel.toLowerCase().includes(q) ||
        s.tags.some((t) => t.toLowerCase().includes(q))
      )
    })
    .slice(0, 4)
    .map((s) => ({
      id: s.id,
      type: 'spot',
      title: s.name,
      subtitle: `${s.categoryLabel} • ${s.neighborhood} (${s.priceLevel})`,
      latitude: s.latitude,
      longitude: s.longitude,
      spotId: s.id,
      address: s.address,
    }))

  return [...baseResults, ...poiResults, ...spotResults].slice(0, 12)
}

async function onSearchInput() {
  searchResults.value = await performDestinationSearch(searchQuery.value)
}

async function onSearchFocus() {
  isSearchFocused.value = true
  searchResults.value = await performDestinationSearch(searchQuery.value)
}

function handleLocationStateChange(state: 'requesting' | 'active' | 'denied' | 'unavailable') {
  locationState.value = state
}

function handleUserLocated(loc: UserLocation) {
  userCoords.value = { latitude: loc.latitude, longitude: loc.longitude }
  locationState.value = 'active'
  if (!selectedDestination.value) return

  const prev = lastRoutedCoords.value
  const movedMeters = prev
    ? transitService.getDistanceMeters(
        prev.latitude,
        prev.longitude,
        loc.latitude,
        loc.longitude,
      )
    : Infinity

  if (!prev || movedMeters > 60) {
    calculateRoute(selectedDestination.value)
  }
}

async function buildRenderedRoute(
  option: BuildingRouteOption | null,
  destination: DestinationItem,
  reqId: number,
) {
  if (!userCoords.value) return
  const originLat = userCoords.value.latitude
  const originLon = userCoords.value.longitude

  if (!option) {
    const directWalkPath: [number, number][] = [
      [originLat, originLon],
      [destination.latitude, destination.longitude],
    ]
    selectedLine.value = 'all'
    activeRouteData.value = {
      mode: 'walk',
      walkToStopPath: [],
      transitPath: [],
      walkToDestinationPath: [],
      walkOnlyPath: directWalkPath,
    }

    const walkDetails = await transitService.getOsrmRouteDetails(
      originLat,
      originLon,
      destination.latitude,
      destination.longitude,
      'foot',
    )
    if (reqId !== routeRequestId) return
    if (walkDetails && walkDetails.path.length >= 2) {
      const realDist = Math.round(walkDetails.distanceMeters)
      walkOnlySummary.value = {
        distanceMeters: realDist,
        minutes: Math.max(1, Math.ceil(realDist / 75)),
      }
      activeRouteData.value = {
        mode: 'walk',
        walkToStopPath: [],
        transitPath: [],
        walkToDestinationPath: [],
        walkOnlyPath: walkDetails.path,
      }
    }
    return
  }

  const boardLat = option.boardStop.latitude
  const boardLon = option.boardStop.longitude
  const alightLat = option.alightStop.latitude
  const alightLon = option.alightStop.longitude

  const initialWalkToStop: [number, number][] = [
    [originLat, originLon],
    [boardLat, boardLon],
  ]
  const initialWalkToDest: [number, number][] = [
    [alightLat, alightLon],
    [destination.latitude, destination.longitude],
  ]

  let transitPath = transitService.cleanPolyline(
    (option.path || [])
      .filter((p) => Number.isFinite(p.latitude) && Number.isFinite(p.longitude))
      .map((p) => [p.latitude, p.longitude] as [number, number]),
  )

  selectedLine.value = option.routeShortName || 'all'
  const lineColor = resolveLineColor(option.routeShortName)

  // Afisare imediata pe harta a traseului GTFS fara sa asteptam OSRM pentru segmentele pietonale
  if (transitPath.length >= 2) {
    activeRouteData.value = {
      mode: 'transit',
      lineName: option.routeShortName,
      lineColor,
      routeType: option.routeType,
      vehicleLabel: option.vehicleLabel,
      boardStop: option.boardStop,
      alightStop: option.alightStop,
      walkToStopPath: initialWalkToStop,
      transitPath,
      walkToDestinationPath: initialWalkToDest,
    }
  }

  // Rafinare in fundal cu geometria pietonala OSRM (sau auto daca GTFS nu avea >= 2 puncte)
  const [walkToStopOsrm, walkToDestOsrm, fallbackTransitOsrm] = await Promise.all([
    transitService.getOsrmRoute(originLat, originLon, boardLat, boardLon, 'foot'),
    transitService.getOsrmRoute(alightLat, alightLon, destination.latitude, destination.longitude, 'foot'),
    transitPath.length < 2
      ? transitService.getOsrmRoute(boardLat, boardLon, alightLat, alightLon, 'driving')
      : Promise.resolve([] as [number, number][]),
  ])

  if (reqId !== routeRequestId) return

  if (transitPath.length < 2) {
    transitPath =
      fallbackTransitOsrm.length >= 2
        ? fallbackTransitOsrm
        : [
            [boardLat, boardLon],
            [alightLat, alightLon],
          ]
  }

  activeRouteData.value = {
    mode: 'transit',
    lineName: option.routeShortName,
    lineColor,
    routeType: option.routeType,
    vehicleLabel: option.vehicleLabel,
    boardStop: option.boardStop,
    alightStop: option.alightStop,
    walkToStopPath: walkToStopOsrm.length >= 2 ? walkToStopOsrm : initialWalkToStop,
    transitPath,
    walkToDestinationPath: walkToDestOsrm.length >= 2 ? walkToDestOsrm : initialWalkToDest,
  }
}

async function calculateRoute(destination: DestinationItem) {
  if (!userCoords.value) {
    routeOptions.value = []
    selectedOptionIndex.value = 0
    walkOnlySummary.value = null
    activeRouteData.value = null
    isCalculatingRoute.value = false
    transitMapRef.value?.requestLocation()
    return
  }

  const reqId = ++routeRequestId
  isCalculatingRoute.value = true
  routeError.value = null
  lastRoutedCoords.value = {
    latitude: userCoords.value.latitude,
    longitude: userCoords.value.longitude,
  }

  try {
    const originLat = userCoords.value.latitude
    const originLon = userCoords.value.longitude
    const directDist = Math.round(
      transitService.getDistanceMeters(
        originLat,
        originLon,
        destination.latitude,
        destination.longitude,
      ),
    )
    const walkMins = Math.max(1, Math.ceil((directDist * 1.3) / 75))

    let options: BuildingRouteOption[] = []
    let summary = { distanceMeters: directDist, minutes: walkMins }

    try {
      const routeData = destination.buildingId
        ? await transitService.getRouteToBuilding(
            destination.buildingId,
            originLat,
            originLon,
          )
        : await transitService.getRouteToCoordinates(
            originLat,
            originLon,
            destination.latitude,
            destination.longitude,
          )
      if (reqId !== routeRequestId) return
      options = routeData.options || []
      summary = {
        distanceMeters: routeData.directDistanceMeters || directDist,
        minutes: routeData.walkOnlyMinutes || walkMins,
      }
    } catch {
      if (reqId !== routeRequestId) return
      routeError.value = 'Ruta cu autobuzul este temporar indisponibila; afisam traseul pe jos.'
    }

    routeOptions.value = options
    selectedOptionIndex.value = 0
    walkOnlySummary.value = summary

    await buildRenderedRoute(options[0] ?? null, destination, reqId)
  } finally {
    if (reqId === routeRequestId) {
      isCalculatingRoute.value = false
    }
  }
}

async function selectRouteOption(index: number) {
  if (!selectedDestination.value) return
  const opt = routeOptions.value[index]
  if (!opt) return
  selectedOptionIndex.value = index
  const reqId = ++routeRequestId
  isCalculatingRoute.value = true
  try {
    await buildRenderedRoute(opt, selectedDestination.value, reqId)
  } finally {
    if (reqId === routeRequestId) {
      isCalculatingRoute.value = false
    }
  }
}

async function selectWalkOption() {
  if (!selectedDestination.value) return
  selectedOptionIndex.value = -1
  const reqId = ++routeRequestId
  isCalculatingRoute.value = true
  try {
    await buildRenderedRoute(null, selectedDestination.value, reqId)
  } finally {
    if (reqId === routeRequestId) {
      isCalculatingRoute.value = false
    }
  }
}

function handleStopSelect(stop: TransitStop) {
  handleSelectDestination({
    id: `stop-${stop.stopId}`,
    type: 'stop',
    title: `Statia ${stop.stopName}`,
    subtitle:
      stop.lines && stop.lines.length > 0 ? `Linii: ${stop.lines.join(', ')}` : 'Statie CTP',
    latitude: stop.stopLat,
    longitude: stop.stopLon,
    stopId: stop.stopId,
    lineName: stop.lines && stop.lines.length > 0 ? stop.lines[0] : undefined,
  })
}

function handlePoiSelect(poi: FacultyPoi) {
  handleSelectDestination({
    id: poi.id,
    type: poi.buildingId ? 'building' : 'poi',
    title: poi.name,
    subtitle: `${poi.categoryLabel} • ${poi.address}`,
    latitude: poi.latitude,
    longitude: poi.longitude,
    buildingId: poi.buildingId,
    address: poi.address,
    poiCategory: poi.categoryLabel,
  })
}

function handleSpotSelect(spot: StudentSpot) {
  showStudentSpots.value = true
  handleSelectDestination({
    id: spot.id,
    type: 'spot',
    title: spot.name,
    subtitle: `${spot.categoryLabel} • ${spot.address}`,
    latitude: spot.latitude,
    longitude: spot.longitude,
    spotId: spot.id,
    address: spot.address,
  })
}

function routeToNextClass() {
  const rec = scheduleStore.nextClassRecommendation
  if (!rec) return
  if (rec.buildingPoi) {
    handlePoiSelect(rec.buildingPoi)
    return
  }
  const matchedBuilding = scheduleStore.matchBuilding(
    rec.classEvent.building,
    rec.classEvent.roomAddress,
  )
  if (matchedBuilding) {
    handleSelectDestination({
      id: `bld-${matchedBuilding.id}`,
      type: 'building',
      title: matchedBuilding.name,
      subtitle: matchedBuilding.address || `Campus UBB (${matchedBuilding.code})`,
      latitude: matchedBuilding.latitude,
      longitude: matchedBuilding.longitude,
      buildingId: matchedBuilding.id,
      address: matchedBuilding.address || 'Cluj-Napoca',
    })
  }
}

function useDemoLocation() {
  transitMapRef.value?.setDemoLocation(
    SCHEDULE_ORIGINS.hasdeu.latitude,
    SCHEDULE_ORIGINS.hasdeu.longitude,
  )
}

const matchingNextClass = computed(() => {
  const rec = scheduleStore.nextClassRecommendation
  const dest = selectedDestination.value
  if (!rec || !dest) return null
  if (
    (rec.buildingPoi?.buildingId && dest.buildingId === rec.buildingPoi.buildingId) ||
    dest.title.toLowerCase().includes(rec.classEvent.building.toLowerCase())
  ) {
    return rec
  }
  return null
})

async function applyRouteQuery() {
  const buildingParam = typeof route.query.building === 'string' ? route.query.building : ''
  const spotParam = typeof route.query.spotId === 'string' ? route.query.spotId : ''
  const latParam = typeof route.query.lat === 'string' ? Number(route.query.lat) : NaN
  const lonParam = typeof route.query.lon === 'string' ? Number(route.query.lon) : NaN
  const titleParam = typeof route.query.title === 'string' ? route.query.title : ''

  if (spotParam) {
    const spot = spotsStore.getSpotById(spotParam) ?? (await spotsStore.fetchSpotById(spotParam))
    if (spot) {
      await handleSelectDestination({
        id: spot.id,
        type: 'spot',
        title: spot.name,
        subtitle: `${spot.categoryLabel} • ${spot.address}`,
        latitude: spot.latitude,
        longitude: spot.longitude,
        spotId: spot.id,
        address: spot.address,
      })
      showStudentSpots.value = true
      return
    }
  }

  if (buildingParam) {
    const q = buildingParam.toLowerCase()
    const buildings = await transitService.getBuildings().catch(() => [])
    const matched =
      buildings.find(
        (b) =>
          b.code.toLowerCase() === q ||
          String(b.id) === q ||
          b.name.toLowerCase() === q ||
          b.name.toLowerCase().includes(q),
      ) ?? scheduleStore.matchBuilding(buildingParam)
    if (matched) {
      await handleSelectDestination({
        id: `bld-${matched.id}`,
        type: 'building',
        title: matched.name,
        subtitle: matched.address || `Campus UBB (${matched.code})`,
        latitude: matched.latitude,
        longitude: matched.longitude,
        buildingId: matched.id,
        address: matched.address || 'Cluj-Napoca',
      })
      return
    }
  }

  if (Number.isFinite(latParam) && Number.isFinite(lonParam)) {
    await handleSelectDestination({
      id: `custom-${latParam}-${lonParam}`,
      type: 'poi',
      title: titleParam || 'Destinatie selectata',
      subtitle: 'Punct selectat pe harta',
      latitude: latParam,
      longitude: lonParam,
    })
  }
}

async function handleSelectDestination(dest: DestinationItem) {
  searchQuery.value = dest.title
  isSearchFocused.value = false

  if (dest.type === 'line') {
    routeRequestId++
    selectedDestination.value = null
    routeOptions.value = []
    selectedOptionIndex.value = 0
    walkOnlySummary.value = null
    activeRouteData.value = null
    isCalculatingRoute.value = false
    selectedLineInfo.value = dest
    selectedLine.value = dest.lineName || 'all'
    return
  }

  selectedLineInfo.value = null
  selectedDestination.value = dest
  await calculateRoute(dest)
}

function clearDestination() {
  routeRequestId++
  selectedDestination.value = null
  selectedLineInfo.value = null
  searchQuery.value = ''
  isSearchFocused.value = false
  routeOptions.value = []
  selectedOptionIndex.value = 0
  walkOnlySummary.value = null
  activeRouteData.value = null
  routeError.value = null
  lastRoutedCoords.value = null
  isCalculatingRoute.value = false
  selectedLine.value = 'all'
}

onMounted(async () => {
  await Promise.allSettled([spotsStore.ensureLoaded(), scheduleStore.ensureLoaded()])
  searchResults.value = await performDestinationSearch('')
  await applyRouteQuery()
})

watch(
  () => route.query,
  () => {
    applyRouteQuery()
  },
)
</script>

<template>
  <div class="transit-page-container">
    <!-- Harta Leaflet pe toata pagina -->
    <TransitMap
      ref="transitMapRef"
      :selected-line="selectedLine"
      :destination="selectedDestination"
      :route-data="activeRouteData"
      :alternative-routes="alternativeRouteOverlays"
      :faculty-pois="scheduleStore.facultyPois"
      :show-faculty-pois="showFacultyPois"
      :student-spots="spotsStore.spots"
      :show-student-spots="showStudentSpots"
      @user-located="handleUserLocated"
      @location-state-change="handleLocationStateChange"
      @stop-select="handleStopSelect"
      @poi-select="handlePoiSelect"
      @spot-select="handleSpotSelect"
      @select-alternative="selectRouteOption"
    />

    <!-- Bara de cautare plutitoare sus -->
    <div class="search-floating-wrapper">
      <div class="search-bar-shell" :class="{ 'is-active': isSearchFocused }">
        <Search :size="18" :stroke-width="2.5" class="search-icon" />
        <input
          v-model="searchQuery"
          type="text"
          class="search-input"
          placeholder="Cauta o destinatie (ex: FSEGA, Memo, Zorilor)..."
          @focus="onSearchFocus"
          @input="onSearchInput"
        />
        <button
          v-if="searchQuery || selectedDestination || selectedLineInfo"
          type="button"
          class="search-clear-btn"
          aria-label="Sterge cautarea"
          @click="clearDestination"
        >
          <X :size="16" :stroke-width="2.5" />
        </button>
      </div>

      <!-- Pastile de straturi POI & Urmatorul curs -->
      <div v-if="!isSearchFocused" class="map-layer-pills">
        <button
          type="button"
          class="layer-pill"
          :class="{ active: showFacultyPois }"
          @click="showFacultyPois = !showFacultyPois"
        >
          <GraduationCap :size="13" :stroke-width="2.3" />
          <span>Cladiri UBB</span>
        </button>

        <button
          type="button"
          class="layer-pill spot-pill"
          :class="{ active: showStudentSpots }"
          @click="showStudentSpots = !showStudentSpots"
        >
          <Sparkles :size="13" :stroke-width="2.3" />
          <span>Locatii studenti</span>
        </button>

        <button
          v-if="scheduleStore.nextClassRecommendation"
          type="button"
          class="layer-pill next-class-pill"
          @click="routeToNextClass"
        >
          <Clock :size="13" :stroke-width="2.3" />
          <span>
            Urm. curs: {{ scheduleStore.nextClassRecommendation.buildingPoi?.shortName || scheduleStore.nextClassRecommendation.classEvent.building }}
          </span>
        </button>
      </div>

      <!-- Banner cerere locatie reala cand accesul este blocat sau indisponibil -->
      <div
        v-if="!userCoords && !selectedDestination && (locationState === 'denied' || locationState === 'unavailable')"
        class="location-prompt-banner"
      >
        <div class="location-prompt-text">
          <strong>
            {{
              locationState === 'denied'
                ? 'Accesul la locatie este blocat in browser.'
                : 'Locatia in timp real este indisponibila.'
            }}
          </strong>
          <span v-if="locationState === 'denied'" class="location-prompt-hint">
            Apasa pe iconita de langa bara de adresa (URL) &rarr; Permisiuni / Locatie &rarr; Permite (sau Reseteaza), apoi reincearca.
          </span>
          <span v-else class="location-prompt-hint">
            Verifica daca serviciul de localizare (GPS / Location Services) este activ pe dispozitiv, apoi reincearca.
          </span>
        </div>
        <div class="location-banner-actions">
          <button
            type="button"
            class="location-prompt-btn"
            @click="transitMapRef?.requestLocation()"
          >
            Reincearca
          </button>
          <button
            type="button"
            class="location-demo-btn"
            @click="useDemoLocation"
          >
            Hasdeu (Demo)
          </button>
        </div>
      </div>

      <!-- Dropdown rezultate instantanee -->
      <div v-if="isSearchFocused && searchResults.length > 0" class="search-dropdown-menu">
        <div class="dropdown-top-row">
          <span>Destinatii Cluj-Napoca</span>
          <button type="button" class="close-btn" @click="isSearchFocused = false">
            Inchide
          </button>
        </div>
        <div class="dropdown-scroll-area">
          <button
            v-for="item in searchResults"
            :key="item.id"
            type="button"
            class="result-row"
            @click="handleSelectDestination(item)"
          >
            <span class="type-avatar" :class="item.type">
              <Building2 v-if="item.type === 'building'" :size="15" />
              <MapPin v-else-if="item.type === 'stop'" :size="15" />
              <Compass v-else-if="item.type === 'poi'" :size="15" />
              <Sparkles v-else-if="item.type === 'spot'" :size="15" />
              <Bus v-else :size="15" />
            </span>
            <div class="result-text">
              <strong class="result-title">{{ item.title }}</strong>
              <span class="result-sub">{{ item.subtitle }}</span>
            </div>
            <ArrowRight :size="14" class="result-arrow" />
          </button>
        </div>
      </div>
    </div>

    <!-- Sheet / Card plutitor jos cu ruta calculata -->
    <transition name="sheet-slide">
      <div v-if="selectedDestination" class="route-sheet-card">
        <div class="sheet-header">
          <div class="sheet-title-info">
            <span class="sheet-badge">
              {{ activeRouteData?.mode === 'walk' ? 'Traseu pietonal' : 'Ruta calculata' }}
            </span>
            <h3 class="sheet-dest-title">{{ selectedDestination.title }}</h3>
            <p class="sheet-dest-subtitle">{{ selectedDestination.subtitle }}</p>
            <p v-if="matchingNextClass" class="next-class-inline-pill">
              <Clock :size="12" :stroke-width="2.3" />
              <span>
                Urmatorul curs: {{ matchingNextClass.classEvent.subject }} ({{ matchingNextClass.classEvent.time }}) • Porneste la {{ matchingNextClass.leaveAtTime }}
              </span>
            </p>
          </div>
          <button type="button" class="sheet-dismiss-btn" title="Inchide ruta" @click="clearDestination">
            <X :size="18" :stroke-width="2.5" />
          </button>
        </div>

        <!-- Selector rute alternative (tranzit + optiune pe jos) -->
        <div v-if="userCoords && routeOptions.length > 0" class="route-options-pills">
          <button
            v-for="(opt, idx) in routeOptions"
            :key="`${opt.routeId}-${idx}`"
            type="button"
            class="option-pill"
            :class="{ active: idx === selectedOptionIndex }"
            @click="selectRouteOption(idx)"
          >
            <span
              class="option-color-dot"
              :style="{ backgroundColor: resolveLineColor(opt.routeShortName) }"
            />
            <span>Linia {{ opt.routeShortName }}</span>
            <span class="option-pill-time">~{{ opt.totalMinutes }} min</span>
            <span v-if="opt.liveEstimate" class="option-live-dot" title="Timp real GPS">●</span>
          </button>

          <button
            v-if="walkOnlySummary"
            type="button"
            class="option-pill"
            :class="{ active: selectedOptionIndex === -1 }"
            @click="selectWalkOption"
          >
            <Footprints :size="12" :stroke-width="2.5" />
            <span>Pe jos</span>
            <span class="option-pill-time">~{{ walkOnlySummary.minutes }} min</span>
          </button>
        </div>

        <!-- Cerere locatie in timp real daca nu exista inca un fix GPS -->
        <div v-if="!userCoords" class="route-summary-row location-waiting-row">
          <div class="summary-time">
            <span class="summary-minutes">
              {{
                locationState === 'requesting'
                  ? 'Se solicita locatia ta in timp real...'
                  : locationState === 'denied'
                    ? 'Accesul la locatie este blocat in browser.'
                    : 'Locatia in timp real este necesara'
              }}
            </span>
            <span class="summary-sub">
              {{
                locationState === 'requesting'
                  ? 'Accepta permisiunea de localizare in browser pentru a calcula ruta'
                  : locationState === 'denied'
                    ? 'Apasa pe iconita de langa bara de adresa (URL) → Permisiuni / Locatie → Permite (sau Reseteaza), apoi reincearca.'
                    : 'Verifica daca serviciul de localizare (GPS / Location Services) este activ pe dispozitiv, apoi reincearca.'
              }}
            </span>
          </div>
          <div class="location-banner-actions">
            <button
              v-if="locationState === 'denied' || locationState === 'unavailable'"
              type="button"
              class="location-prompt-btn"
              @click="transitMapRef?.requestLocation()"
            >
              Reincearca
            </button>
            <button
              type="button"
              class="location-demo-btn"
              @click="useDemoLocation"
            >
              Foloseste Hasdeu (Demo)
            </button>
          </div>
        </div>

        <!-- Stare de incarcare initiala -->
        <div
          v-else-if="isCalculatingRoute && !activeRoute && activeRouteData?.mode !== 'walk'"
          class="route-summary-row"
        >
          <div class="summary-time">
            <span class="summary-minutes">Se calculeaza cea mai buna ruta...</span>
            <span class="summary-sub">Verificam liniile si vehiculele live</span>
          </div>
        </div>

        <!-- Varianta cu transport in comun -->
        <template v-if="activeRoute">
          <div class="route-summary-row">
            <div class="summary-time">
              <span class="summary-minutes">~{{ activeRoute.totalMinutes }} min</span>
              <span class="summary-sub">
                {{ isCalculatingRoute ? 'Se incarca traseul...' : 'cu transportul in comun' }}
              </span>
            </div>
            <div v-if="activeRoute.routeShortName" class="summary-line-badge">
              <Bus :size="14" :stroke-width="2.5" />
              <span>Linia {{ activeRoute.routeShortName }}</span>
            </div>
          </div>

          <div class="sheet-steps-list">
            <div class="step-entry">
              <span class="step-point walk" />
              <div class="step-content">
                <span class="step-time-badge">{{ formatClockTime(0) }}</span>
                <p class="step-description">
                  Mers pe jos spre <strong>{{ activeRoute.boardStop.stopName }}</strong>
                  ({{ activeRoute.walkToStopMinutes }} min • {{ activeRoute.boardStop.walkMeters }} m)
                </p>
              </div>
            </div>

            <div class="step-entry">
              <span class="step-point bus" />
              <div class="step-content">
                <span class="step-time-badge">{{ formatClockTime(activeRoute.walkToStopMinutes) }}</span>
                <p class="step-description">
                  Ia {{ getVehicleTypeLabel(activeRoute.routeType) }}
                  <strong>Linia {{ activeRoute.routeShortName }}</strong>
                  ({{ activeRoute.rideMinutes }} min)
                  <span v-if="activeRoute.liveEstimate" class="step-live-dot">
                    ● Live GPS{{ activeRoute.vehicleLabel ? ` #${activeRoute.vehicleLabel}` : '' }}
                  </span>
                </p>
              </div>
            </div>

            <div class="step-entry">
              <span class="step-point finish" />
              <div class="step-content">
                <span class="step-time-badge">{{ formatClockTime(activeRoute.totalMinutes) }}</span>
                <p class="step-description">
                  Coborare la <strong>{{ activeRoute.alightStop.stopName }}</strong>, apoi
                  {{ activeRoute.walkToBuildingMinutes }} min pe jos pana la
                  <strong>{{ selectedDestination.title }}</strong>
                </p>
              </div>
            </div>
          </div>
        </template>

        <!-- Varianta doar pe jos -->
        <template v-else-if="activeRouteData?.mode === 'walk'">
          <div class="route-summary-row">
            <div class="summary-time">
              <span class="summary-minutes">~{{ walkOnlySummary?.minutes || 5 }} min</span>
              <span class="summary-sub">
                {{
                  routeError
                    ? routeError
                    : walkOnlySummary
                      ? `${walkOnlySummary.distanceMeters} m pe jos`
                      : 'mers pe jos'
                }}
              </span>
            </div>
            <div class="summary-line-badge walk-badge">
              <Footprints :size="14" :stroke-width="2.5" />
              <span>Pe jos</span>
            </div>
          </div>

          <div class="sheet-steps-list">
            <div class="step-entry">
              <span class="step-point walk" />
              <div class="step-content">
                <span class="step-time-badge">{{ formatClockTime(0) }}</span>
                <p class="step-description">
                  Mers pe jos direct spre <strong>{{ selectedDestination.title }}</strong>
                </p>
              </div>
            </div>
            <div class="step-entry">
              <span class="step-point finish" />
              <div class="step-content">
                <span class="step-time-badge">{{ formatClockTime(walkOnlySummary?.minutes || 5) }}</span>
                <p class="step-description">
                  Sosire la destinatie
                </p>
              </div>
            </div>
          </div>
        </template>
      </div>
    </transition>

    <!-- Card compact pentru modul de inspectie linie -->
    <transition name="sheet-slide">
      <div v-if="selectedLineInfo && !selectedDestination" class="route-sheet-card line-inspect-card">
        <div class="sheet-header line-inspect-header">
          <div class="sheet-title-info">
            <span class="sheet-badge">Inspectie linie CTP</span>
            <h3 class="sheet-dest-title">{{ selectedLineInfo.title }}</h3>
            <p class="sheet-dest-subtitle">{{ selectedLineInfo.subtitle }}</p>
          </div>
          <button type="button" class="sheet-dismiss-btn" title="Inchide linia" @click="clearDestination">
            <X :size="18" :stroke-width="2.5" />
          </button>
        </div>
      </div>
    </transition>
  </div>
</template>

<style scoped>
.transit-page-container {
  position: fixed;
  inset: 0;
  width: 100vw;
  height: 100vh;
  height: 100dvh;
  overflow: hidden;
  background-color: var(--color-surface);
}

/* Floating Search Bar (Top) */
.search-floating-wrapper {
  position: absolute;
  top: 14px;
  left: 14px;
  right: 14px;
  max-width: 480px;
  margin: 0 auto;
  z-index: 1000;
}

.search-bar-shell {
  display: flex;
  align-items: center;
  gap: 10px;
  background: rgba(255, 255, 255, 0.95);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid var(--color-border);
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.1);
  border-radius: var(--radius-full);
  padding: 8px 16px;
  transition: all 0.2s ease;
}

.search-bar-shell.is-active {
  border-color: #2563eb;
  box-shadow: 0 4px 20px rgba(37, 99, 235, 0.18);
}

.search-icon {
  color: var(--color-text-muted);
  flex-shrink: 0;
}

.search-input {
  flex: 1;
  border: none;
  background: none;
  outline: none;
  font-size: 0.88rem;
  font-weight: 500;
  color: var(--color-text-main);
  min-width: 0;
}

.search-input::placeholder {
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.search-clear-btn {
  background: none;
  border: none;
  cursor: pointer;
  color: var(--color-text-muted);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 4px;
  border-radius: var(--radius-full);
  transition: color 0.15s ease;
}

.search-clear-btn:hover {
  color: var(--color-text-main);
}

.location-prompt-banner {
  margin-top: 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid #bfdbfe;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.1);
  border-radius: var(--radius-md);
  padding: 8px 12px;
  font-size: 0.74rem;
  color: var(--color-text-main);
}

.location-prompt-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.location-prompt-hint {
  font-size: 0.68rem;
  color: var(--color-text-muted);
  line-height: 1.3;
}

.location-prompt-btn {
  flex-shrink: 0;
  border: none;
  background-color: #2563eb;
  color: #ffffff;
  font-size: 0.72rem;
  font-weight: 700;
  padding: 6px 10px;
  border-radius: var(--radius-full);
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.location-prompt-btn:hover {
  background-color: #1d4ed8;
}

.location-banner-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  flex-shrink: 0;
}

.location-demo-btn {
  flex-shrink: 0;
  border: 1px solid #cbd5e1;
  background-color: #ffffff;
  color: #0f172a;
  font-size: 0.72rem;
  font-weight: 700;
  padding: 6px 10px;
  border-radius: var(--radius-full);
  cursor: pointer;
}

.location-demo-btn:hover {
  background-color: #f1f5f9;
}

.map-layer-pills {
  display: flex;
  gap: 6px;
  margin-top: 8px;
  overflow-x: auto;
  scrollbar-width: none;
  padding-bottom: 2px;
}

.map-layer-pills::-webkit-scrollbar {
  display: none;
}

.layer-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 11px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border);
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(8px);
  color: var(--color-text-secondary);
  font-size: 0.73rem;
  font-weight: 700;
  cursor: pointer;
  white-space: nowrap;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.08);
  flex-shrink: 0;
}

.layer-pill.active {
  background: #eff6ff;
  border-color: #93c5fd;
  color: #1d4ed8;
}

.layer-pill.spot-pill.active {
  background: #fff7ed;
  border-color: #fdba74;
  color: #c2410c;
}

.layer-pill.next-class-pill {
  background: #f5f3ff;
  border-color: #ddd6fe;
  color: #6d28d9;
}

.next-class-inline-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin: 5px 0 0;
  padding: 4px 8px;
  border-radius: var(--radius-sm);
  background: #f5f3ff;
  color: #6d28d9;
  font-size: 0.7rem;
  font-weight: 700;
}

.location-waiting-row {
  gap: 10px;
}

/* Dropdown rezultate instant */
.search-dropdown-menu {
  position: absolute;
  top: calc(100% + 8px);
  left: 0;
  right: 0;
  background: #ffffff;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: 0 8px 30px rgba(15, 23, 42, 0.15);
  overflow: hidden;
  max-height: 340px;
  display: flex;
  flex-direction: column;
}

.dropdown-top-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 14px;
  background-color: #f8fafc;
  border-bottom: 1px solid var(--color-border);
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--color-text-muted);
}

.close-btn {
  background: none;
  border: none;
  font-size: 0.72rem;
  color: #2563eb;
  font-weight: 600;
  cursor: pointer;
}

.dropdown-scroll-area {
  overflow-y: auto;
  max-height: 280px;
}

.result-row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  border: none;
  background: none;
  cursor: pointer;
  text-align: left;
  border-bottom: 1px solid #f1f5f9;
  transition: background-color 0.15s ease;
}

.result-row:last-child {
  border-bottom: none;
}

.result-row:hover {
  background-color: #f8fafc;
}

.type-avatar {
  width: 32px;
  height: 32px;
  border-radius: var(--radius-md);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.type-avatar.building {
  background-color: #eff6ff;
  color: #2563eb;
}

.type-avatar.stop {
  background-color: #f0fdf4;
  color: #16a34a;
}

.type-avatar.line {
  background-color: #f5f3ff;
  color: #7c3aed;
}

.type-avatar.poi {
  background-color: #ecfdf5;
  color: #047857;
}

.type-avatar.spot {
  background-color: #fff7ed;
  color: #c2410c;
}

.result-text {
  flex: 1;
  min-width: 0;
}

.result-title {
  display: block;
  font-size: 0.85rem;
  color: var(--color-text-main);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.result-sub {
  display: block;
  font-size: 0.72rem;
  color: var(--color-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.result-arrow {
  color: var(--color-text-muted);
}

/* Floating Bottom Route Sheet */
.route-sheet-card {
  position: absolute;
  bottom: 84px;
  left: 14px;
  right: 14px;
  max-width: 480px;
  margin: 0 auto;
  background: rgba(255, 255, 255, 0.98);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  border: 1px solid var(--color-border);
  box-shadow: 0 8px 30px rgba(15, 23, 42, 0.18);
  border-radius: var(--radius-lg);
  padding: 14px 16px;
  z-index: 1000;
}

.line-inspect-header {
  margin-bottom: 0;
}

.sheet-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 10px;
}

.line-inspect-card .sheet-header {
  margin-bottom: 0;
}

.sheet-title-info {
  min-width: 0;
}

.sheet-badge {
  display: inline-block;
  font-size: 0.65rem;
  font-weight: 800;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: #2563eb;
  background-color: #eff6ff;
  padding: 2px 7px;
  border-radius: var(--radius-full);
  margin-bottom: 4px;
}

.sheet-dest-title {
  font-size: 0.98rem;
  font-weight: 800;
  color: var(--color-text-main);
  margin: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sheet-dest-subtitle {
  font-size: 0.72rem;
  color: var(--color-text-muted);
  margin: 2px 0 0;
}

.sheet-dismiss-btn {
  background: none;
  border: none;
  cursor: pointer;
  color: var(--color-text-muted);
  padding: 4px;
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
}

.sheet-dismiss-btn:hover {
  color: var(--color-text-main);
  background-color: #f1f5f9;
}

/* Route options pills */
.route-options-pills {
  display: flex;
  gap: 6px;
  overflow-x: auto;
  margin-bottom: 10px;
  padding-bottom: 2px;
}

.option-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border-radius: var(--radius-full);
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  color: var(--color-text-main);
  font-size: 0.72rem;
  font-weight: 700;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.15s ease;
}

.option-pill.active {
  background: #eff6ff;
  border-color: #2563eb;
  color: #1d4ed8;
}

.option-pill-time {
  color: var(--color-text-muted);
  font-weight: 600;
}

.option-pill.active .option-pill-time {
  color: #2563eb;
}

.option-color-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.option-live-dot {
  color: #047857;
  font-size: 0.6rem;
  line-height: 1;
}

/* Route summary strip */
.route-summary-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: var(--radius-md);
  padding: 8px 12px;
  margin-bottom: 12px;
}

.summary-time {
  display: flex;
  flex-direction: column;
}

.summary-minutes {
  font-size: 1.05rem;
  font-weight: 800;
  color: var(--color-text-main);
}

.summary-sub {
  font-size: 0.68rem;
  color: var(--color-text-muted);
}

.summary-line-badge {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  background: var(--badge-bus-bg);
  color: var(--badge-bus-text);
  border-radius: var(--radius-full);
  font-size: 0.78rem;
  font-weight: 800;
}

.summary-line-badge.walk-badge {
  background: #eff6ff;
  color: #1d4ed8;
}

/* Steps list */
.sheet-steps-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  position: relative;
  padding-left: 14px;
}

.sheet-steps-list::before {
  content: '';
  position: absolute;
  left: 4px;
  top: 6px;
  bottom: 6px;
  width: 2px;
  background: #cbd5e1;
}

.step-entry {
  display: flex;
  align-items: baseline;
  position: relative;
}

.step-point {
  position: absolute;
  left: -14px;
  top: 5px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #ffffff;
  border: 2px solid #64748b;
}

.step-point.walk {
  border-color: #94a3b8;
}

.step-point.bus {
  border-color: var(--badge-bus-text);
  background: var(--badge-bus-text);
}

.step-point.finish {
  border-color: #ef4444;
  background: #ef4444;
}

.step-content {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 0.78rem;
}

.step-time-badge {
  font-weight: 800;
  color: var(--color-text-muted);
  font-variant-numeric: tabular-nums;
  width: 36px;
  flex-shrink: 0;
}

.step-description {
  margin: 0;
  color: var(--color-text-main);
}

.step-live-dot {
  font-weight: 700;
  color: #047857;
  font-size: 0.68rem;
  margin-left: 4px;
}

/* Slide up animation */
.sheet-slide-enter-active,
.sheet-slide-leave-active {
  transition: all 0.28s cubic-bezier(0.16, 1, 0.3, 1);
}

.sheet-slide-enter-from,
.sheet-slide-leave-to {
  transform: translateY(24px);
  opacity: 0;
}
</style>
