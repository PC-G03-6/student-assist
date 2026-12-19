<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  ArrowRight,
  Building2,
  Bus,
  Compass,
  MapPin,
  Search,
  Sparkles,
  X,
} from 'lucide-vue-next'
import TransitDirectionsHeader from '../components/map/TransitDirectionsHeader.vue'
import TransitMap from '../components/map/TransitMap.vue'
import TransitRouteSheet from '../components/map/TransitRouteSheet.vue'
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
const showFacultyPois = ref(false)
const showStudentSpots = ref(false)

// Cautare & Destinatie
const searchQuery = ref('')
const isSearchFocused = ref(false)
const searchResults = ref<DestinationItem[]>([])
const selectedDestination = ref<DestinationItem | null>(null)
const selectedLineInfo = ref<DestinationItem | null>(null)

const routeOptions = ref<BuildingRouteOption[]>([])
const selectedOptionIndex = ref(0)
const lastTransitOptionIndex = ref(0)
const walkOnlySummary = ref<{ distanceMeters: number; minutes: number } | null>(null)
const activeRouteData = ref<RenderedRouteData | null>(null)
const isCalculatingRoute = ref(false)
const routeError = ref<string | null>(null)

let routeRequestId = 0

const travelMode = computed<'transit' | 'walk'>(() => {
  if (selectedOptionIndex.value === -1) return 'walk'
  if (routeOptions.value.length === 0 && activeRouteData.value?.mode === 'walk') return 'walk'
  return 'transit'
})

const fastestTransitMinutes = computed<number | null>(() => {
  if (routeOptions.value.length === 0) return null
  return Math.min(...routeOptions.value.map((o) => o.totalMinutes))
})

const nextClassNote = computed<string | null>(() => {
  const rec = matchingNextClass.value
  if (!rec) return null
  return `Urm. curs: ${rec.classEvent.subject} (${rec.classEvent.time}) · Pornește la ${rec.leaveAtTime}`
})

const nextClassOptionLabel = computed<string | null>(() => {
  const rec = scheduleStore.nextClassRecommendation
  if (!rec) return null
  const place = rec.buildingPoi?.shortName || rec.classEvent.building
  const startTime = rec.classEvent.time.split('-')[0]?.trim() || rec.classEvent.time
  return startTime ? `${place} · ${startTime}` : place
})

const alternativeRouteOverlays = computed<AlternativeRouteOverlay[]>(() => {
  if (travelMode.value !== 'transit') return []
  return routeOptions.value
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
    .filter((item): item is AlternativeRouteOverlay => item !== null)
})

const transitMapRef = ref<InstanceType<typeof TransitMap> | null>(null)
const locationState = ref<'requesting' | 'active' | 'denied' | 'unavailable'>('requesting')
const userCoords = ref<{ latitude: number; longitude: number } | null>(null)
const userIsSimulated = ref(false)
const lastRoutedCoords = ref<{
  latitude: number
  longitude: number
} | null>(null)

const originLabel = computed(() => {
  if (!userCoords.value) {
    return locationState.value === 'requesting' ? 'Se localizează...' : 'Locație indisponibilă'
  }
  return userIsSimulated.value ? 'Hasdeu (Demo)' : 'Locația ta'
})

function resolveLineColor(_lineName?: string): string {
  return '#2563eb'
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
  userIsSimulated.value = Boolean(loc.isSimulated)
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
  lastTransitOptionIndex.value = index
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

function handleTravelModeChange(mode: 'transit' | 'walk') {
  if (mode === 'walk') {
    void selectWalkOption()
  } else if (routeOptions.value.length > 0) {
    const safeIdx =
      lastTransitOptionIndex.value >= 0 && lastTransitOptionIndex.value < routeOptions.value.length
        ? lastTransitOptionIndex.value
        : 0
    void selectRouteOption(safeIdx)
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
      showStudentSpots.value = false
      showFacultyPois.value = false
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
  lastTransitOptionIndex.value = 0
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
      :has-directions="Boolean(selectedDestination && !isSearchFocused)"
      :next-class-label="nextClassOptionLabel"
      @update:show-faculty-pois="showFacultyPois = $event"
      @update:show-student-spots="showStudentSpots = $event"
      @route-to-next-class="routeToNextClass"
      @user-located="handleUserLocated"
      @location-state-change="handleLocationStateChange"
      @stop-select="handleStopSelect"
      @poi-select="handlePoiSelect"
      @spot-select="handleSpotSelect"
      @select-alternative="selectRouteOption"
    />

    <!-- Bara de cautare / Directii Google Maps sus -->
    <div class="search-floating-wrapper">
      <TransitDirectionsHeader
        v-if="selectedDestination && !isSearchFocused"
        :origin-label="originLabel"
        :destination-title="selectedDestination.title"
        :travel-mode="travelMode"
        :fastest-transit-minutes="fastestTransitMinutes"
        :walk-minutes="walkOnlySummary?.minutes ?? null"
        :has-transit-options="routeOptions.length > 0"
        :next-class-note="nextClassNote"
        @back="clearDestination"
        @edit-destination="onSearchFocus"
        @update:travel-mode="handleTravelModeChange"
      />

      <template v-else>
        <div class="search-bar-shell" :class="{ 'is-active': isSearchFocused }">
          <Search :size="18" :stroke-width="2.5" class="search-icon" />
          <input
            v-model="searchQuery"
            type="text"
            class="search-input"
            placeholder="Caută o destinație (ex: FSEGA, Memo, Zorilor)..."
            @focus="onSearchFocus"
            @input="onSearchInput"
          />
          <button
            v-if="searchQuery || selectedDestination || selectedLineInfo"
            type="button"
            class="search-clear-btn"
            aria-label="Șterge căutarea"
            @click="clearDestination"
          >
            <X :size="16" :stroke-width="2.5" />
          </button>
        </div>
      </template>

      <!-- Banner cerere locatie reala cand accesul este blocat sau indisponibil -->
      <div
        v-if="!userCoords && !selectedDestination && (locationState === 'denied' || locationState === 'unavailable')"
        class="location-prompt-banner"
      >
        <div class="location-prompt-text">
          <strong>
            {{
              locationState === 'denied'
                ? 'Accesul la locație este blocat în browser.'
                : 'Locația în timp real este indisponibilă.'
            }}
          </strong>
          <span v-if="locationState === 'denied'" class="location-prompt-hint">
            Apasă pe iconița de lângă bara de adresă (URL) &rarr; Permisiuni / Locație &rarr; Permite (sau Resetează), apoi reîncearcă.
          </span>
          <span v-else class="location-prompt-hint">
            Verifică dacă serviciul de localizare (GPS / Location Services) este activ pe dispozitiv, apoi reîncearcă.
          </span>
        </div>
        <div class="location-banner-actions">
          <button
            type="button"
            class="location-prompt-btn"
            @click="transitMapRef?.requestLocation()"
          >
            Reîncearcă
          </button>
          <button
            type="button"
            class="location-demo-btn"
            @click="useDemoLocation"
          >
            Hașdeu (Demo)
          </button>
        </div>
      </div>

      <!-- Dropdown rezultate instantanee -->
      <div v-if="isSearchFocused && searchResults.length > 0" class="search-dropdown-menu">
        <div class="dropdown-top-row">
          <span>Destinații Cluj-Napoca</span>
          <button type="button" class="close-btn" @click="isSearchFocused = false">
            Închide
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

    <!-- Sheet Google Maps jos cu lista de rute & timeline pas cu pas -->
    <transition name="sheet-slide">
      <TransitRouteSheet
        v-if="selectedDestination"
        :destination="selectedDestination"
        :travel-mode="travelMode"
        :route-options="routeOptions"
        :selected-option-index="selectedOptionIndex"
        :walk-only-summary="walkOnlySummary"
        :has-user-coords="Boolean(userCoords)"
        :location-state="locationState"
        :is-calculating="isCalculatingRoute"
        :route-error="routeError"
        :origin-label="originLabel"
        :has-next-class-note="Boolean(nextClassNote)"
        @select-option="selectRouteOption"
        @switch-to-walk="selectWalkOption"
        @request-location="transitMapRef?.requestLocation()"
        @use-demo-location="useDemoLocation"
      />
    </transition>

    <!-- Card compact pentru modul de inspectie linie -->
    <transition name="sheet-slide">
      <div v-if="selectedLineInfo && !selectedDestination" class="route-sheet-card line-inspect-card">
        <div class="sheet-header line-inspect-header">
          <div class="sheet-title-info">
            <span class="sheet-badge">Inspecție linie CTP</span>
            <h3 class="sheet-dest-title">{{ selectedLineInfo.title }}</h3>
            <p class="sheet-dest-subtitle">{{ selectedLineInfo.subtitle }}</p>
          </div>
          <button type="button" class="sheet-dismiss-btn" title="Închide linia" @click="clearDestination">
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
  top: calc(12px + var(--safe-top));
  left: 12px;
  right: 12px;
  max-width: 480px;
  margin: 0 auto;
  z-index: 1000;
}

.search-bar-shell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 46px;
  background: var(--color-surface-glass);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-card);
  border-radius: var(--radius-full);
  padding: 8px 14px;
  transition: all 0.2s ease;
}

.search-bar-shell.is-active {
  border-color: var(--color-border-dark);
  box-shadow: var(--shadow-card);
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
  width: 32px;
  height: 32px;
  background: none;
  border: none;
  cursor: pointer;
  color: var(--color-text-muted);
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--radius-full);
  transition: color 0.15s ease, background-color 0.15s ease;
  flex-shrink: 0;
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
  background: var(--color-surface-glass-strong);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid var(--badge-social-border);
  box-shadow: var(--shadow-card);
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
  background-color: var(--color-primary);
  color: var(--color-text-inverse);
  font-size: 0.72rem;
  font-weight: 700;
  padding: 6px 10px;
  border-radius: var(--radius-full);
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.location-prompt-btn:hover {
  background-color: var(--color-primary-light);
}

.location-banner-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  flex-shrink: 0;
}

.location-demo-btn {
  flex-shrink: 0;
  border: 1px solid var(--color-border-dark);
  background-color: var(--color-surface);
  color: var(--color-text-main);
  font-size: 0.72rem;
  font-weight: 700;
  padding: 6px 10px;
  border-radius: var(--radius-full);
  cursor: pointer;
}

.location-demo-btn:hover {
  background-color: var(--color-surface-hover);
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
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-floating);
  overflow: hidden;
  max-height: min(360px, 55dvh);
  display: flex;
  flex-direction: column;
}

.dropdown-top-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 14px;
  background-color: var(--color-bg);
  border-bottom: 1px solid var(--color-border);
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--color-text-muted);
}

.close-btn {
  background: none;
  border: none;
  font-size: 0.72rem;
  color: var(--color-accent);
  font-weight: 600;
  cursor: pointer;
}

.dropdown-scroll-area {
  overflow-y: auto;
  max-height: 280px;
}

.result-row {
  width: 100%;
  min-height: 52px;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  border: none;
  background: none;
  cursor: pointer;
  text-align: left;
  border-bottom: 1px solid var(--color-border-subtle);
  transition: background-color 0.15s ease;
}

.result-row:last-child {
  border-bottom: none;
}

.result-row:hover {
  background-color: var(--color-surface-hover);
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
  background-color: var(--badge-social-bg);
  color: var(--badge-social-text);
}

.type-avatar.stop {
  background-color: var(--badge-curs-bg);
  color: var(--badge-curs-text);
}

.type-avatar.line {
  background-color: var(--badge-bus-bg);
  color: var(--badge-bus-text);
}

.type-avatar.poi {
  background-color: var(--badge-curs-bg);
  color: var(--badge-curs-text);
}

.type-avatar.spot {
  background-color: var(--badge-spot-bg);
  color: var(--badge-spot-text);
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
  bottom: calc(70px + var(--safe-bottom));
  left: 12px;
  right: 12px;
  max-width: 480px;
  max-height: 58dvh;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  margin: 0 auto;
  background: var(--color-surface-glass-strong);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-floating);
  border-radius: var(--radius-lg);
  padding: 10px 16px 14px;
  z-index: 1000;
}

.sheet-handle {
  width: 36px;
  height: 4px;
  border-radius: var(--radius-full);
  background: var(--color-border-dark);
  margin: 0 auto 10px;
  flex-shrink: 0;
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
  color: var(--badge-social-text);
  background-color: var(--badge-social-bg);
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
  width: 34px;
  height: 34px;
  background: var(--color-surface-hover);
  border: none;
  cursor: pointer;
  color: var(--color-text-muted);
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: transform 0.12s ease, background-color 0.15s ease, color 0.15s ease;
}

.sheet-dismiss-btn:active {
  transform: scale(0.92);
}

@media (hover: hover) {
  .sheet-dismiss-btn:hover {
    color: var(--color-text-main);
    background-color: var(--color-border);
  }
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

@media (max-width: 600px) {
  .search-input {
    font-size: 16px;
  }
}

@media (max-width: 520px) {
  .location-prompt-banner {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
    padding: 10px 12px;
  }

  .location-waiting-row {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .location-banner-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
    width: 100%;
  }

  .location-prompt-btn,
  .location-demo-btn {
    min-height: 38px;
    padding: 8px 12px;
    font-size: 0.78rem;
    text-align: center;
  }
}

@media (min-width: 900px) {
  .transit-page-container {
    left: var(--sidebar-width);
    width: calc(100vw - var(--sidebar-width));
  }

  .search-floating-wrapper {
    top: 16px;
    left: 16px;
    right: auto;
    width: 392px;
    max-width: calc(100% - 88px);
    margin: 0;
  }

  .route-sheet-card {
    left: 16px;
    right: auto;
    bottom: 16px;
    width: 392px;
    margin: 0;
  }
}
</style>
