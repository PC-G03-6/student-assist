<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import {
  Check,
  ChevronRight,
  Clock,
  Crosshair,
  GraduationCap,
  Layers,
  RotateCcw,
  Sparkles,
  ZoomIn,
  ZoomOut,
} from 'lucide-vue-next'
import type {
  AlternativeRouteOverlay,
  BackendRouteShape,
  DestinationItem,
  RenderedRouteData,
  TransitRoute,
  TransitStop,
  TransitVehicle,
  UbbBuilding,
  UserLocation,
} from '../../types/transit'
import type { FacultyPoi, StudentSpot } from '../../types/community'
import {
  CLUJ_CENTER,
  CLUJ_DEFAULT_ZOOM,
} from '../../constants/uiOptions'
import { transitService } from '../../services/transitService'
import { useThemeStore } from '../../stores/themeStore'

interface Props {
  selectedLine?: string
  height?: string
  interactive?: boolean
  destination?: DestinationItem | null
  routeData?: RenderedRouteData | null
  alternativeRoutes?: AlternativeRouteOverlay[]
  facultyPois?: FacultyPoi[]
  showFacultyPois?: boolean
  studentSpots?: StudentSpot[]
  showStudentSpots?: boolean
  hasDirections?: boolean
  nextClassLabel?: string | null
}

const props = withDefaults(defineProps<Props>(), {
  selectedLine: 'all',
  height: '280px',
  interactive: true,
  destination: null,
  routeData: null,
  alternativeRoutes: () => [],
  facultyPois: () => [],
  showFacultyPois: false,
  studentSpots: () => [],
  showStudentSpots: false,
  hasDirections: false,
  nextClassLabel: null,
})

type LocationState = 'requesting' | 'active' | 'denied' | 'unavailable'

const emit = defineEmits<{
  (e: 'update:selectedLine', line: string): void
  (e: 'update:showFacultyPois', value: boolean): void
  (e: 'update:showStudentSpots', value: boolean): void
  (e: 'routeToNextClass'): void
  (e: 'stopSelect', stop: TransitStop): void
  (e: 'vehicleSelect', vehicle: TransitVehicle): void
  (e: 'userLocated', location: UserLocation): void
  (e: 'locationStateChange', state: LocationState): void
  (e: 'destinationSelect', destination: DestinationItem): void
  (e: 'selectAlternative', index: number): void
  (e: 'poiSelect', poi: FacultyPoi): void
  (e: 'spotSelect', spot: StudentSpot): void
}>()

const mapContainer = ref<HTMLDivElement | null>(null)
const mapInstance = shallowRef<L.Map | null>(null)
const userLocation = ref<UserLocation | null>(null)
const hasRealGps = ref(false)
const locationState = ref<LocationState>('requesting')
const isLayersMenuOpen = ref(false)
const layersControlRef = ref<HTMLDivElement | null>(null)

function handleLayersPointerDown(event: PointerEvent) {
  const target = event.target as Node | null
  if (!target) return
  if (layersControlRef.value?.contains(target)) return
  closeLayersMenu()
}

function handleLayersKeyDown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    closeLayersMenu()
  }
}

function openLayersMenu() {
  isLayersMenuOpen.value = true
  document.addEventListener('pointerdown', handleLayersPointerDown)
  document.addEventListener('keydown', handleLayersKeyDown)
}

function closeLayersMenu() {
  if (!isLayersMenuOpen.value) return
  isLayersMenuOpen.value = false
  document.removeEventListener('pointerdown', handleLayersPointerDown)
  document.removeEventListener('keydown', handleLayersKeyDown)
}

function toggleLayersMenu() {
  if (isLayersMenuOpen.value) {
    closeLayersMenu()
  } else {
    openLayersMenu()
  }
}

function handleSelectNextClass() {
  if (!props.nextClassLabel) return
  closeLayersMenu()
  emit('routeToNextClass')
}

// Layer groups for clean management
const linesLayer = shallowRef<L.LayerGroup>(L.layerGroup())
const stopsLayer = shallowRef<L.LayerGroup>(L.layerGroup())
const poisLayer = shallowRef<L.LayerGroup>(L.layerGroup())
const vehiclesLayer = shallowRef<L.LayerGroup>(L.layerGroup())
const userLayer = shallowRef<L.LayerGroup>(L.layerGroup())
const destinationLayer = shallowRef<L.LayerGroup>(L.layerGroup())
const routeToDestinationLayer = shallowRef<L.LayerGroup>(L.layerGroup())

// Data caches
const routes = ref<TransitRoute[]>([])
const stops = ref<TransitStop[]>([])
const vehicles = ref<TransitVehicle[]>([])
const activeLineShapes = ref<BackendRouteShape[]>([])
const activeLineStopIds = ref<Set<number>>(new Set())
const buildings = ref<UbbBuilding[]>([])
let lineFetchRequestId = 0

// Polylines & active route bounds
const polylinesMap = new Map<string, L.Polyline>()
let activeRouteBounds: L.LatLngBounds | null = null
let lastFittedRouteKey: string | null = null

let resizeObserver: ResizeObserver | null = null
let vehicleRefreshTimer: ReturnType<typeof setInterval> | null = null
let stopLocationWatch: (() => void) | null = null
let permissionStatus: PermissionStatus | null = null
let userMarkerRef: L.Marker | null = null
let userAccuracyCircleRef: L.Circle | null = null
let hasCenteredOnUser = false
let pendingCenterOnUser = false

const themeStore = useThemeStore()

function getTransitLineColor(): string {
  return themeStore.isDark ? '#3b82f6' : '#2563eb'
}

function getLineCasingColor(): string {
  return themeStore.isDark ? '#000000' : '#ffffff'
}

const WALK_LINE_COLOR = '#525252'

function resolveRouteColor(_lineName?: string): string {
  return getTransitLineColor()
}

function resolveVehicleLine(v: TransitVehicle): string | null {
  if (v.lineName) return v.lineName
  if (v.routeId != null) {
    const matched = routes.value.find((r) => r.routeId === v.routeId)
    if (matched?.routeShortName) return matched.routeShortName
  }
  return null
}

function fitBoundsWithSheetPadding(bounds: L.LatLngBounds) {
  if (!mapInstance.value || !bounds.isValid()) return
  const isDesktop = window.innerWidth >= 900
  mapInstance.value.fitBounds(bounds, {
    paddingTopLeft: isDesktop ? [436, 48] : [40, 170],
    paddingBottomRight: isDesktop ? [72, 48] : [56, 300],
    maxZoom: 16,
  })
}

/**
 * Custom HTML icons using CSS for reliable rendering without asset path issues
 */
function createUserIcon() {
  return L.divIcon({
    className: 'custom-user-marker-wrapper',
    html: `
      <div class="user-pulse-ring"></div>
      <div class="user-center-dot"></div>
    `,
    iconSize: [28, 28],
    iconAnchor: [14, 14],
  })
}

function createStopIcon(isFiltered: boolean) {
  return L.divIcon({
    className: `custom-stop-marker-wrapper ${isFiltered ? 'highlighted' : ''}`,
    html: `
      <div class="stop-pin ${isFiltered ? 'active-pin' : ''}">
        <span class="stop-inner-dot"></span>
      </div>
    `,
    iconSize: [18, 18],
    iconAnchor: [9, 9],
    popupAnchor: [0, -10],
  })
}

function createVehicleIcon(lineName: string, color: string, isHighlighted = false) {
  return L.divIcon({
    className: 'custom-vehicle-marker-wrapper',
    html: `
      <div class="vehicle-pin ${isHighlighted ? 'is-highlighted' : ''}" style="background-color: ${color}">
        <svg xmlns="http://www.w3.org/2000/svg" width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
          <path d="M8 6v6"></path><path d="M15 6v6"></path><path d="M2 12h19.6"></path><path d="M18 18h3s.5-1.7.8-2.8c.1-.4.2-.8.2-1.2 0-3.3-2.7-6-6-6H7c-3.3 0-6 2.7-6 6 0 .4.1.8.2 1.2.3 1.1.8 2.8.8 2.8h3"></path><circle cx="7" cy="18" r="2"></circle><circle cx="17" cy="18" r="2"></circle>
        </svg>
        <span class="vehicle-num">${lineName}</span>
        <span class="vehicle-sonar-ping" style="border-color: ${color}"></span>
      </div>
    `,
    iconSize: [44, 22],
    iconAnchor: [22, 11],
    popupAnchor: [0, -12],
  })
}

function createDestinationIcon(title: string) {
  return L.divIcon({
    className: 'custom-destination-marker-wrapper',
    html: `
      <div class="destination-pulse-ring"></div>
      <div class="destination-pin">
        <svg xmlns="http://www.w3.org/2000/svg" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
          <path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"></path>
          <line x1="4" y1="22" x2="4" y2="15"></line>
        </svg>
      </div>
      <div class="destination-label-tag">${title}</div>
    `,
    iconSize: [30, 30],
    iconAnchor: [15, 15],
    popupAnchor: [0, -16],
  })
}

function createBoardingIcon(lineName?: string) {
  const label = lineName && lineName !== 'all' ? `Urcare ${lineName}` : 'Urcare'
  return L.divIcon({
    className: 'custom-board-marker-wrapper',
    html: `
      <div class="board-pin">
        <svg xmlns="http://www.w3.org/2000/svg" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="12" r="10"></circle>
          <polyline points="12 16 12 12 8 12"></polyline>
        </svg>
      </div>
      <div class="board-label-tag">${label}</div>
    `,
    iconSize: [28, 28],
    iconAnchor: [14, 14],
    popupAnchor: [0, -14],
  })
}

function createPoiIcon(poi: FacultyPoi) {
  const colorMap: Record<FacultyPoi['category'], string> = {
    building: '#2563eb',
    library: '#047857',
    canteen: '#d97706',
    dorm: '#525252',
    secretariat: '#475569',
  }
  const bg = colorMap[poi.category] || '#2563eb'
  const letter = poi.category === 'building'
    ? 'U'
    : poi.category === 'library'
      ? 'B'
      : poi.category === 'canteen'
        ? 'C'
        : poi.category === 'dorm'
          ? 'H'
          : 'S'
  return L.divIcon({
    className: 'custom-poi-marker-wrapper',
    html: `
      <div class="poi-pin" style="background-color: ${bg}">${letter}</div>
      <div class="poi-label-tag">${poi.shortName}</div>
    `,
    iconSize: [24, 24],
    iconAnchor: [12, 12],
    popupAnchor: [0, -14],
  })
}

function createSpotIcon(spot: StudentSpot) {
  return L.divIcon({
    className: 'custom-poi-marker-wrapper',
    html: `
      <div class="spot-pin">★</div>
      <div class="spot-label-tag">${spot.name}</div>
    `,
    iconSize: [24, 24],
    iconAnchor: [12, 12],
    popupAnchor: [0, -14],
  })
}

function createAlightingIcon() {
  return L.divIcon({
    className: 'custom-alight-marker-wrapper',
    html: `
      <div class="alight-pin">
        <svg xmlns="http://www.w3.org/2000/svg" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="12" r="10"></circle>
          <polyline points="12 8 12 12 16 12"></polyline>
        </svg>
      </div>
      <div class="alight-label-tag">Coborare</div>
    `,
    iconSize: [28, 28],
    iconAnchor: [14, 14],
    popupAnchor: [0, -14],
  })
}

/**
 * Initialize Leaflet Map
 */
function initMap() {
  if (!mapContainer.value) return

  const map = L.map(mapContainer.value, {
    center: CLUJ_CENTER,
    zoom: CLUJ_DEFAULT_ZOOM,
    zoomControl: false,
    attributionControl: false,
    scrollWheelZoom: props.interactive,
    dragging: props.interactive,
  })

  // OpenStreetMap tile layer
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    minZoom: 11,
    attribution: '&copy; OpenStreetMap',
  }).addTo(map)

  // Minimal attribution placed bottom-right
  L.control
    .attribution({
      position: 'bottomright',
      prefix: false,
    })
    .addTo(map)

  // Add layer groups in proper z-order
  linesLayer.value.addTo(map)
  routeToDestinationLayer.value.addTo(map)
  poisLayer.value.addTo(map)
  stopsLayer.value.addTo(map)
  vehiclesLayer.value.addTo(map)
  destinationLayer.value.addTo(map)
  userLayer.value.addTo(map)

  mapInstance.value = map

  // Invalidate size on container resize
  resizeObserver = new ResizeObserver(() => {
    map.invalidateSize()
  })
  resizeObserver.observe(mapContainer.value)

  // Initial resize after mount
  nextTick(() => {
    setTimeout(() => {
      map.invalidateSize()
    }, 150)
  })
}

/**
 * Render transit lines (shapes) when inspecting a specific line
 */
function renderLines() {
  linesLayer.value.clearLayers()
  polylinesMap.clear()

  if (props.destination) {
    return
  }

  const activeLine = props.selectedLine
  if (!activeLine || activeLine === 'all' || activeLineShapes.value.length === 0) {
    return
  }

  const matchedRoute = routes.value.find((r) => r.routeShortName === activeLine)
  const routeLongName = matchedRoute?.routeLongName || 'Traseu CTP'
  const color = resolveRouteColor(activeLine)

  for (const shape of activeLineShapes.value) {
    const cleanedCoords = transitService.cleanPolyline(shape.points)
    if (cleanedCoords.length < 2) continue

    const latLngs: L.LatLngExpression[] = cleanedCoords.map((coord) => [coord[0], coord[1]])

    // 1. Halo
    L.polyline(latLngs, {
      color,
      weight: 10,
      opacity: 0.25,
      lineCap: 'round',
      lineJoin: 'round',
    }).addTo(linesLayer.value)

    // 2. High-contrast casing over OSM map
    L.polyline(latLngs, {
      color: getLineCasingColor(),
      weight: 7,
      opacity: 0.92,
      lineCap: 'round',
      lineJoin: 'round',
    }).addTo(linesLayer.value)

    // 3. Main colored line (uniform solid style for all transit lines)
    const polyline = L.polyline(latLngs, {
      color,
      weight: 4.5,
      opacity: 0.96,
      lineCap: 'round',
      lineJoin: 'round',
    })

    polyline.bindTooltip(
      `<strong>Linia ${escapeHtml(activeLine)}</strong>: ${escapeHtml(routeLongName)}`,
      {
        sticky: true,
        className: 'custom-leaflet-tooltip',
      },
    )

    polyline.addTo(linesLayer.value)
    if (!polylinesMap.has(activeLine)) {
      polylinesMap.set(activeLine, polyline)
    }
  }
}

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

/**
 * Render Faculty POIs & Student Spots layers
 */
function renderPois() {
  poisLayer.value.clearLayers()

  const activeDest = props.destination

  if (props.showFacultyPois && props.facultyPois && props.facultyPois.length > 0) {
    props.facultyPois.forEach((poi) => {
      if (
        activeDest &&
        ((poi.buildingId && activeDest.buildingId === poi.buildingId) ||
          activeDest.id === poi.id ||
          (Math.abs(activeDest.latitude - poi.latitude) < 0.0002 &&
            Math.abs(activeDest.longitude - poi.longitude) < 0.0002))
      ) {
        return
      }

      const marker = L.marker([poi.latitude, poi.longitude], {
        icon: createPoiIcon(poi),
        zIndexOffset: 380,
      })

      const classBadge =
        poi.classCount && poi.classCount > 0
          ? `<div class="poi-popup-meta">${poi.classCount} ore in orarul tau</div>`
          : ''

      const popupHtml = `
        <div class="poi-popup-content">
          <span class="poi-popup-badge">${escapeHtml(poi.categoryLabel)}</span>
          <strong class="poi-popup-title">${escapeHtml(poi.name)}</strong>
          <div class="poi-popup-sub">${escapeHtml(poi.address)} • ${escapeHtml(poi.hours)}</div>
          ${classBadge}
          <button type="button" class="popup-route-btn">Calculeaza ruta</button>
        </div>
      `

      marker.bindPopup(popupHtml, {
        className: 'custom-leaflet-popup',
        closeButton: false,
      })

      marker.on('popupopen', (e) => {
        const popupEl = e.popup.getElement()
        const btn = popupEl?.querySelector('.popup-route-btn')
        if (btn) {
          btn.addEventListener('click', () => {
            emit('poiSelect', poi)
            marker.closePopup()
          })
        }
      })

      marker.addTo(poisLayer.value)
    })
  }

  if (props.showStudentSpots && props.studentSpots && props.studentSpots.length > 0) {
    props.studentSpots.forEach((spot) => {
      if (
        activeDest &&
        (activeDest.spotId === spot.id ||
          (Math.abs(activeDest.latitude - spot.latitude) < 0.0002 &&
            Math.abs(activeDest.longitude - spot.longitude) < 0.0002))
      ) {
        return
      }

      const marker = L.marker([spot.latitude, spot.longitude], {
        icon: createSpotIcon(spot),
        zIndexOffset: 360,
      })

      const popupHtml = `
        <div class="poi-popup-content">
          <span class="poi-popup-badge spot">${escapeHtml(spot.categoryLabel)} • ${escapeHtml(spot.priceLevel)}</span>
          <strong class="poi-popup-title">${escapeHtml(spot.name)}</strong>
          <div class="poi-popup-sub">${escapeHtml(spot.address)}</div>
          <div class="poi-popup-meta">Pont: ${escapeHtml(spot.studentTip)}</div>
          <button type="button" class="popup-route-btn">Calculeaza ruta</button>
        </div>
      `

      marker.bindPopup(popupHtml, {
        className: 'custom-leaflet-popup',
        closeButton: false,
      })

      marker.on('popupopen', (e) => {
        const popupEl = e.popup.getElement()
        const btn = popupEl?.querySelector('.popup-route-btn')
        if (btn) {
          btn.addEventListener('click', () => {
            emit('spotSelect', spot)
            marker.closePopup()
          })
        }
      })

      marker.addTo(poisLayer.value)
    })
  }
}

/**
 * Render transit stops
 */
function renderStops() {
  stopsLayer.value.clearLayers()

  if (props.destination) {
    return
  }

  const activeLine = props.selectedLine
  if (!activeLine || activeLine === 'all') {
    return
  }

  stops.value.forEach((stop) => {
    const stopLines = stop.lines || []
    const matchesStopId = activeLineStopIds.value.has(stop.stopId)
    const matchesLineName = stopLines.includes(activeLine)
    if (!matchesStopId && !matchesLineName) {
      return
    }

    const marker = L.marker([stop.stopLat, stop.stopLon], {
      icon: createStopIcon(true),
      title: stop.stopName,
    })

    const lineLabel = stopLines.length > 0 ? stopLines.join(', ') : activeLine
    const popupContent = `
      <div class="stop-popup-content">
        <div class="popup-header">
          <span class="popup-title">${escapeHtml(stop.stopName)}</span>
        </div>
        <div class="popup-lines">
          <small>Linii: ${escapeHtml(lineLabel)}</small>
        </div>
      </div>
    `

    marker.bindPopup(popupContent, {
      className: 'custom-leaflet-popup',
      closeButton: false,
    })

    marker.on('click', () => {
      emit('stopSelect', stop)
    })

    marker.addTo(stopsLayer.value)
  })
}

/**
 * Render live vehicles (either the tracked route vehicle or deduplicated vehicles on an inspected line)
 */
function renderVehicles() {
  vehiclesLayer.value.clearLayers()

  let targetLine: string | null = null
  let trackedLabel: string | null = null
  const isRouteMode = Boolean(props.destination)

  if (isRouteMode) {
    if (
      props.routeData?.mode === 'transit' &&
      props.routeData.lineName &&
      props.routeData.vehicleLabel
    ) {
      targetLine = props.routeData.lineName
      trackedLabel = props.routeData.vehicleLabel
    } else {
      return
    }
  } else if (props.selectedLine && props.selectedLine !== 'all') {
    targetLine = props.selectedLine
  } else {
    return
  }

  const placedCoords: [number, number][] = []

  vehicles.value.forEach((v) => {
    const line = resolveVehicleLine(v)
    if (!line || line !== targetLine) {
      return
    }

    if (isRouteMode) {
      if (v.label !== trackedLabel) {
        return
      }
    } else {
      const tooClose = placedCoords.some(
        ([lat, lon]) =>
          transitService.getDistanceMeters(lat, lon, v.latitude, v.longitude) < 40,
      )
      if (tooClose) {
        return
      }
    }

    placedCoords.push([v.latitude, v.longitude])
    const color = resolveRouteColor(line)
    const isHighlighted = Boolean(trackedLabel && v.label === trackedLabel)

    const marker = L.marker([v.latitude, v.longitude], {
      icon: createVehicleIcon(line, color, isHighlighted),
      zIndexOffset: isHighlighted ? 700 : 500,
    })

    const speedText = v.speed != null ? `${Math.round(v.speed)} km/h` : 'In circulatie'
    const popupHtml = `
      <div class="vehicle-popup-content">
        <div class="vehicle-header">
          <span class="vehicle-badge" style="background-color: ${color}">Linia ${line}</span>
          <strong>#${v.label || v.id}</strong>
        </div>
        ${v.destination ? `<p class="dest-text">${v.destination}</p>` : ''}
        <p class="speed-text">${speedText}</p>
        <span class="live-status-pill">● Live GPS</span>
      </div>
    `

    marker.bindPopup(popupHtml, {
      className: 'custom-leaflet-popup',
      closeButton: false,
    })

    marker.on('click', () => {
      emit('vehicleSelect', v)
    })

    marker.addTo(vehiclesLayer.value)
  })
}

/**
 * Render selected destination marker and full multi-leg route (walk + transit + walk)
 */
function renderDestination() {
  destinationLayer.value.clearLayers()
  routeToDestinationLayer.value.clearLayers()
  activeRouteBounds = null

  if (!props.destination) {
    lastFittedRouteKey = null
    return
  }

  const d = props.destination
  const bounds = L.latLngBounds([[d.latitude, d.longitude]])

  if (userLocation.value) {
    bounds.extend([userLocation.value.latitude, userLocation.value.longitude])
  }

  const destMarker = L.marker([d.latitude, d.longitude], {
    icon: createDestinationIcon(d.title),
    zIndexOffset: 1500,
  })

  const popupHtml = `
    <div class="destination-popup-content">
      <span class="destination-badge">Destinatie selectata</span>
      <strong>${d.title}</strong>
      ${d.subtitle ? `<p class="dest-sub">${d.subtitle}</p>` : ''}
    </div>
  `

  destMarker.bindPopup(popupHtml, {
    className: 'custom-leaflet-popup',
    closeButton: false,
  })

  destMarker.addTo(destinationLayer.value)

  // Rute alternative secundare (apasabile pe harta)
  if (
    props.routeData?.mode !== 'walk' &&
    props.alternativeRoutes &&
    props.alternativeRoutes.length > 0
  ) {
    props.alternativeRoutes.forEach((alt) => {
      if (!alt.path || alt.path.length < 2) return
      const altLatLngs: L.LatLngExpression[] = alt.path.map((p) => [p[0], p[1]])

      L.polyline(altLatLngs, {
        color: getLineCasingColor(),
        weight: 6.5,
        opacity: 0.75,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)

      const altPoly = L.polyline(altLatLngs, {
        color: '#94a3b8',
        weight: 4,
        opacity: 0.75,
        lineCap: 'round',
        lineJoin: 'round',
      })

      altPoly.bindTooltip(
        `<strong>Linia ${alt.lineName}</strong> • ~${alt.totalMinutes} min<br><small>Apasa pentru a selecta aceasta ruta</small>`,
        {
          sticky: true,
          className: 'custom-leaflet-tooltip',
        },
      )

      altPoly.on('click', () => {
        emit('selectAlternative', alt.index)
      })

      altPoly.addTo(routeToDestinationLayer.value)
      bounds.extend(altPoly.getBounds())
    })
  }

  const rd = props.routeData
  if (rd?.mode === 'walk') {
    const walkLatLngs: L.LatLngExpression[] =
      rd.walkOnlyPath && rd.walkOnlyPath.length >= 2
        ? rd.walkOnlyPath.map((p) => [p[0], p[1]])
        : userLocation.value
          ? [
              [userLocation.value.latitude, userLocation.value.longitude],
              [d.latitude, d.longitude],
            ]
          : []

    if (walkLatLngs.length >= 2) {
      L.polyline(walkLatLngs, {
        color: getLineCasingColor(),
        weight: 7,
        opacity: 0.85,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)

      const walkPoly = L.polyline(walkLatLngs, {
        color: WALK_LINE_COLOR,
        weight: 4,
        dashArray: '6, 8',
        opacity: 0.9,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)

      bounds.extend(walkPoly.getBounds())
    }
  } else if (rd?.mode === 'transit') {
    // 1. Walk leg: user -> boarding stop
    if (rd.walkToStopPath && rd.walkToStopPath.length >= 2) {
      const walk1LatLngs: L.LatLngExpression[] = rd.walkToStopPath.map((p) => [p[0], p[1]])
      const walk1Poly = L.polyline(walk1LatLngs, {
        color: WALK_LINE_COLOR,
        weight: 4,
        dashArray: '6, 8',
        opacity: 0.9,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)
      bounds.extend(walk1Poly.getBounds())
    }

    // 2. Transit leg: boarding stop -> alighting stop (uniform solid style)
    if (rd.transitPath && rd.transitPath.length >= 2) {
      const transitLatLngs: L.LatLngExpression[] = rd.transitPath.map((p) => [p[0], p[1]])
      const lineColor = getTransitLineColor()

      // Halo
      L.polyline(transitLatLngs, {
        color: lineColor,
        weight: 10,
        opacity: 0.22,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)

      // High-contrast casing
      L.polyline(transitLatLngs, {
        color: getLineCasingColor(),
        weight: 7,
        opacity: 0.92,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)

      // Main transit line
      const transitPoly = L.polyline(transitLatLngs, {
        color: lineColor,
        weight: 4.5,
        opacity: 0.96,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)

      const lineLabel = rd.lineName ? `Linia ${rd.lineName}` : 'Traseu CTP'
      const stopsDesc =
        rd.boardStop && rd.alightStop
          ? `${rd.boardStop.stopName} → ${rd.alightStop.stopName}`
          : ''
      transitPoly.bindTooltip(
        stopsDesc ? `<strong>${lineLabel}</strong><br>${stopsDesc}` : `<strong>${lineLabel}</strong>`,
        {
          sticky: true,
          className: 'custom-leaflet-tooltip',
        },
      )

      bounds.extend(transitPoly.getBounds())
    }

    // 3. Walk leg: alighting stop -> destination
    if (rd.walkToDestinationPath && rd.walkToDestinationPath.length >= 2) {
      const walk2LatLngs: L.LatLngExpression[] = rd.walkToDestinationPath.map((p) => [p[0], p[1]])
      const walk2Poly = L.polyline(walk2LatLngs, {
        color: WALK_LINE_COLOR,
        weight: 4,
        dashArray: '6, 8',
        opacity: 0.9,
        lineCap: 'round',
        lineJoin: 'round',
      }).addTo(routeToDestinationLayer.value)
      bounds.extend(walk2Poly.getBounds())
    }

    // 4. Boarding marker
    const boardCoord: [number, number] | null = rd.boardStop
      ? [rd.boardStop.latitude, rd.boardStop.longitude]
      : rd.transitPath[0] ?? null
    if (boardCoord) {
      const boardMarker = L.marker(boardCoord, {
        icon: createBoardingIcon(rd.lineName),
        zIndexOffset: 1200,
      })
      const boardName = rd.boardStop?.stopName || 'Statia de urcare'
      const boardWalk = rd.boardStop?.walkMeters != null ? ` (${rd.boardStop.walkMeters} m pe jos)` : ''
      boardMarker.bindPopup(
        `<div class="stop-popup-content"><strong>Statie urcare: ${boardName}</strong><br><small>Linia ${rd.lineName || 'CTP'}${boardWalk}</small></div>`,
        {
          className: 'custom-leaflet-popup',
          closeButton: false,
        },
      )
      boardMarker.addTo(routeToDestinationLayer.value)
      bounds.extend(boardCoord)
    }

    // 5. Alighting marker
    const alightCoord: [number, number] | null = rd.alightStop
      ? [rd.alightStop.latitude, rd.alightStop.longitude]
      : rd.transitPath[rd.transitPath.length - 1] ?? null
    if (alightCoord) {
      const alightMarker = L.marker(alightCoord, {
        icon: createAlightingIcon(),
        zIndexOffset: 1150,
      })
      const alightName = rd.alightStop?.stopName || 'Statia de coborare'
      const alightWalk = rd.alightStop?.walkMeters != null ? ` (${rd.alightStop.walkMeters} m pana la destinatie)` : ''
      alightMarker.bindPopup(
        `<div class="stop-popup-content"><strong>Statie coborare: ${alightName}</strong><br><small>${alightWalk ? alightWalk.trim() : 'Coborare CTP'}</small></div>`,
        {
          className: 'custom-leaflet-popup',
          closeButton: false,
        },
      )
      alightMarker.addTo(routeToDestinationLayer.value)
      bounds.extend(alightCoord)
    }
  }

  activeRouteBounds = bounds
  const routeKey = `${d.id}|${rd?.mode ?? 'none'}|${rd?.lineName ?? ''}|${rd?.boardStop?.stopName ?? ''}|${rd?.alightStop?.stopName ?? ''}`
  if (mapInstance.value && routeKey !== lastFittedRouteKey) {
    lastFittedRouteKey = routeKey
    if (bounds.isValid() && (rd || userLocation.value)) {
      fitBoundsWithSheetPadding(bounds)
    } else {
      mapInstance.value.flyTo([d.latitude, d.longitude], 15, { duration: 0.8 })
    }
  }
}

function setLocationState(state: LocationState) {
  locationState.value = state
  emit('locationStateChange', state)
}

/**
 * Render or smoothly update user location marker and accuracy circle
 */
function renderUserLocation(loc: UserLocation) {
  const popupText = `<div class="stop-popup-content"><strong>Pozitia ta in timp real</strong><br><small>Acuratete: ±${Math.round(loc.accuracy || 20)}m</small></div>`

  if (userMarkerRef) {
    userMarkerRef.setLatLng([loc.latitude, loc.longitude])
    userMarkerRef.setPopupContent(popupText)
  } else {
    userMarkerRef = L.marker([loc.latitude, loc.longitude], {
      icon: createUserIcon(),
      zIndexOffset: 1000,
    })
    userMarkerRef.bindPopup(popupText, {
      className: 'custom-leaflet-popup',
      closeButton: false,
    })
    userMarkerRef.addTo(userLayer.value)
  }

  if (loc.accuracy && loc.accuracy <= 1000) {
    if (userAccuracyCircleRef) {
      userAccuracyCircleRef.setLatLng([loc.latitude, loc.longitude])
      userAccuracyCircleRef.setRadius(loc.accuracy)
    } else {
      userAccuracyCircleRef = L.circle([loc.latitude, loc.longitude], {
        radius: loc.accuracy,
        color: '#3b82f6',
        fillColor: '#3b82f6',
        fillOpacity: 0.1,
        weight: 1,
      }).addTo(userLayer.value)
    }
  } else if (userAccuracyCircleRef) {
    userLayer.value.removeLayer(userAccuracyCircleRef)
    userAccuracyCircleRef = null
  }
}

/**
 * Start real-time GPS tracking via watchPosition
 */
function startLocationTracking() {
  if (stopLocationWatch) {
    stopLocationWatch()
    stopLocationWatch = null
  }

  setLocationState('requesting')

  stopLocationWatch = transitService.watchUserLocation(
    (loc) => {
      hasRealGps.value = true
      setLocationState('active')
      userLocation.value = loc
      renderUserLocation(loc)
      emit('userLocated', loc)

      if ((!hasCenteredOnUser && !props.destination) || pendingCenterOnUser) {
        if (mapInstance.value) {
          hasCenteredOnUser = true
          pendingCenterOnUser = false
          mapInstance.value.flyTo([loc.latitude, loc.longitude], 15, { duration: 0.7 })
        }
      }
    },
    (reason) => {
      if (!hasRealGps.value) {
        setLocationState(reason === 'denied' ? 'denied' : 'unavailable')
      }
    },
  )
}

/**
 * Listen for browser geolocation permission changes so enabling GPS in Chrome Page Info
 * immediately starts real-time tracking without requiring a page reload.
 */
async function initPermissionListener() {
  if (!('permissions' in navigator)) {
    startLocationTracking()
    return
  }

  try {
    permissionStatus = await navigator.permissions.query({ name: 'geolocation' })
    permissionStatus.onchange = () => {
      if (!permissionStatus) return
      if (permissionStatus.state === 'denied') {
        if (stopLocationWatch) {
          stopLocationWatch()
          stopLocationWatch = null
        }
        hasRealGps.value = false
        setLocationState('denied')
      } else {
        startLocationTracking()
      }
    }

    if (permissionStatus.state === 'denied') {
      setLocationState('denied')
      return
    }
  } catch {
    // Fallback if Permissions API query is unsupported
  }

  startLocationTracking()
}

/**
 * Center map on real-time user location (one-shot center, does not lock the button)
 */
async function locateUser(panToUser = true) {
  if (panToUser) {
    if (userLocation.value && mapInstance.value) {
      pendingCenterOnUser = false
      mapInstance.value.flyTo(
        [userLocation.value.latitude, userLocation.value.longitude],
        16,
        { duration: 0.6 },
      )
      if (hasRealGps.value) return
    } else {
      pendingCenterOnUser = true
    }
  }

  if (permissionStatus?.state === 'denied') {
    pendingCenterOnUser = false
    setLocationState('denied')
    return
  }

  if (!hasRealGps.value) {
    startLocationTracking()
  }
}

function setDemoLocation(latitude: number, longitude: number) {
  const demoLoc: UserLocation = {
    latitude,
    longitude,
    accuracy: 25,
    isSimulated: true,
  }
  hasRealGps.value = true
  setLocationState('active')
  userLocation.value = demoLoc
  renderUserLocation(demoLoc)
  emit('userLocated', demoLoc)
  if (!props.destination && mapInstance.value) {
    hasCenteredOnUser = true
    mapInstance.value.flyTo([latitude, longitude], 15, { duration: 0.7 })
  }
}

defineExpose({
  requestLocation: () => locateUser(true),
  setDemoLocation,
})

/**
 * Reset map view to active route, active line, or Cluj-Napoca center
 */
function resetClujView() {
  if (!mapInstance.value) return
  if (props.destination && activeRouteBounds && activeRouteBounds.isValid()) {
    fitBoundsWithSheetPadding(activeRouteBounds)
    return
  }
  if (props.selectedLine !== 'all' && polylinesMap.has(props.selectedLine)) {
    const polyline = polylinesMap.get(props.selectedLine)
    if (polyline) {
      mapInstance.value.fitBounds(polyline.getBounds(), {
        paddingTopLeft: [35, 88],
        paddingBottomRight: [35, 160],
      })
      return
    }
  }
  mapInstance.value.flyTo(CLUJ_CENTER, CLUJ_DEFAULT_ZOOM, { duration: 0.6 })
}

/**
 * Zoom In / Out controls
 */
function zoomIn() {
  mapInstance.value?.zoomIn()
}

function zoomOut() {
  mapInstance.value?.zoomOut()
}

async function loadSelectedLineGeometry(lineShortName: string) {
  const reqId = ++lineFetchRequestId
  if (!lineShortName || lineShortName === 'all' || props.destination) {
    activeLineShapes.value = []
    activeLineStopIds.value = new Set()
    renderLines()
    renderStops()
    return
  }

  const matchedRoute = routes.value.find((r) => r.routeShortName === lineShortName)
  if (!matchedRoute) {
    activeLineShapes.value = []
    activeLineStopIds.value = new Set()
    renderLines()
    renderStops()
    return
  }

  const [shapesRes, stopsRes] = await Promise.allSettled([
    transitService.getRouteShapes(matchedRoute.routeId),
    transitService.getRouteStops(matchedRoute.routeId),
  ])

  if (reqId !== lineFetchRequestId) return

  activeLineShapes.value = shapesRes.status === 'fulfilled' ? shapesRes.value : []
  activeLineStopIds.value =
    stopsRes.status === 'fulfilled' ? new Set(stopsRes.value) : new Set()

  renderLines()
  renderStops()
  renderVehicles()

  const poly = polylinesMap.get(lineShortName)
  if (!props.destination && poly && mapInstance.value) {
    mapInstance.value.fitBounds(poly.getBounds(), {
      paddingTopLeft: [35, 88],
      paddingBottomRight: [35, 160],
    })
  }
}

/**
 * Refresh and adjust view when line filter changes
 */
watch(
  () => props.selectedLine,
  (newLine) => {
    void loadSelectedLineGeometry(newLine)
    renderVehicles()

    if (props.destination) return

    if (newLine === 'all' && mapInstance.value) {
      mapInstance.value.flyTo(CLUJ_CENTER, CLUJ_DEFAULT_ZOOM, { duration: 0.5 })
    }
  },
)

watch(
  () => [props.destination, props.routeData, props.alternativeRoutes],
  () => {
    renderLines()
    renderStops()
    renderPois()
    renderDestination()
    renderVehicles()
  },
  { deep: true },
)

watch(
  () => [props.facultyPois, props.showFacultyPois, props.studentSpots, props.showStudentSpots],
  () => {
    renderPois()
  },
  { deep: true },
)

watch(
  () => themeStore.isDark,
  () => {
    renderLines()
    renderStops()
    renderDestination()
    renderVehicles()
  },
)

/**
 * Load all transit data
 */
async function loadData() {
  const [routesRes, stopsRes, vehiclesRes, buildingsRes] = await Promise.allSettled([
    transitService.getRoutes(),
    transitService.getStops(),
    transitService.getActiveVehicles(),
    transitService.getBuildings(),
  ])

  routes.value = routesRes.status === 'fulfilled' ? routesRes.value : []
  stops.value = stopsRes.status === 'fulfilled' ? stopsRes.value : []
  vehicles.value = vehiclesRes.status === 'fulfilled' ? vehiclesRes.value : []
  buildings.value = buildingsRes.status === 'fulfilled' ? buildingsRes.value : []

  if (props.selectedLine && props.selectedLine !== 'all' && !props.destination) {
    await loadSelectedLineGeometry(props.selectedLine)
  } else {
    renderLines()
    renderStops()
  }

  renderPois()
  renderDestination()
  renderVehicles()
}

onMounted(async () => {
  initMap()
  initPermissionListener()
  await loadData()

  vehicleRefreshTimer = setInterval(async () => {
    try {
      const updated = await transitService.getActiveVehicles()
      vehicles.value = updated
      renderVehicles()
    } catch {
      // Quiet fail
    }
  }, 20000)
})

onUnmounted(() => {
  closeLayersMenu()
  if (permissionStatus) {
    permissionStatus.onchange = null
    permissionStatus = null
  }
  if (stopLocationWatch) {
    stopLocationWatch()
    stopLocationWatch = null
  }
  if (vehicleRefreshTimer) {
    clearInterval(vehicleRefreshTimer)
  }
  if (resizeObserver && mapContainer.value) {
    resizeObserver.unobserve(mapContainer.value)
  }
  userMarkerRef = null
  userAccuracyCircleRef = null
  hasCenteredOnUser = false
  pendingCenterOnUser = false
  if (mapInstance.value) {
    mapInstance.value.remove()
    mapInstance.value = null
  }
})
</script>

<template>
  <div class="transit-map-wrapper">
    <!-- Map Container Target -->
    <div ref="mapContainer" class="leaflet-map-element" />

    <!-- Side Floating Action Controls -->
    <div class="map-fab-column" :class="{ 'has-directions': hasDirections }">
      <!-- Map layers & next class menu -->
      <div ref="layersControlRef" class="layers-control-wrap">
        <button
          type="button"
          class="fab-btn layers-btn"
          :class="{ 'is-open': isLayersMenuOpen }"
          title="Straturi și opțiuni hartă"
          aria-label="Straturi și opțiuni hartă"
          aria-haspopup="menu"
          :aria-expanded="isLayersMenuOpen"
          @click="toggleLayersMenu"
        >
          <Layers :size="18" :stroke-width="2.2" />
          <span
            v-if="(showFacultyPois || showStudentSpots) && !isLayersMenuOpen"
            class="layers-active-dot"
            aria-hidden="true"
          />
        </button>

        <div v-if="isLayersMenuOpen" class="layers-popover" role="menu" aria-label="Opțiuni hartă">
          <button
            type="button"
            role="menuitemcheckbox"
            class="layers-option"
            :class="{ selected: showFacultyPois }"
            :aria-checked="showFacultyPois"
            @click="emit('update:showFacultyPois', !showFacultyPois)"
          >
            <GraduationCap :size="15" :stroke-width="2.2" class="layers-option-icon" />
            <span class="layers-option-text">
              <span class="layers-option-title">Clădiri UBB</span>
            </span>
            <Check v-if="showFacultyPois" :size="15" :stroke-width="2.4" class="layers-option-check" />
          </button>

          <button
            type="button"
            role="menuitemcheckbox"
            class="layers-option"
            :class="{ selected: showStudentSpots }"
            :aria-checked="showStudentSpots"
            @click="emit('update:showStudentSpots', !showStudentSpots)"
          >
            <Sparkles :size="15" :stroke-width="2.2" class="layers-option-icon" />
            <span class="layers-option-text">
              <span class="layers-option-title">Locații studenți</span>
            </span>
            <Check v-if="showStudentSpots" :size="15" :stroke-width="2.4" class="layers-option-check" />
          </button>

          <div class="layers-divider" />

          <button
            type="button"
            role="menuitem"
            class="layers-option next-class-option"
            :disabled="!nextClassLabel"
            @click="handleSelectNextClass"
          >
            <Clock :size="15" :stroke-width="2.2" class="layers-option-icon" />
            <span class="layers-option-text">
              <span class="layers-option-title">Următorul curs</span>
              <span class="layers-option-sub">{{ nextClassLabel || 'Niciun curs programat' }}</span>
            </span>
            <ChevronRight v-if="nextClassLabel" :size="15" :stroke-width="2.2" class="layers-option-arrow" />
          </button>
        </div>
      </div>

      <!-- Locate user -->
      <button
        type="button"
        class="fab-btn locate-btn"
        title="Centreaza pe locatia mea"
        aria-label="Centreaza pe locatia mea"
        @click="locateUser(true)"
      >
        <Crosshair :size="18" :stroke-width="2.5" />
      </button>

      <!-- Reset Cluj Center -->
      <button
        type="button"
        class="fab-btn reset-btn"
        title="Recentreaza pe Cluj-Napoca"
        aria-label="Recentreaza pe Cluj-Napoca"
        @click="resetClujView"
      >
        <RotateCcw :size="16" :stroke-width="2.25" />
      </button>

      <!-- Zoom in / out -->
      <div class="zoom-btn-group">
        <button
          type="button"
          class="fab-btn zoom-btn zoom-in"
          title="Mareste zoom"
          aria-label="Mareste zoom"
          @click="zoomIn"
        >
          <ZoomIn :size="16" :stroke-width="2.25" />
        </button>
        <button
          type="button"
          class="fab-btn zoom-btn zoom-out"
          title="Micsoreaza zoom"
          aria-label="Micsoreaza zoom"
          @click="zoomOut"
        >
          <ZoomOut :size="16" :stroke-width="2.25" />
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.transit-map-wrapper {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background-color: var(--color-surface);
  touch-action: pan-x pan-y;
}

.leaflet-map-element {
  width: 100%;
  height: 100%;
  z-index: 1;
}

/* Floating Actions Column (top right, sub bara de cautare) */
.map-fab-column {
  position: absolute;
  top: calc(70px + var(--safe-top));
  right: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  z-index: 500;
  transition: top 0.2s ease;
}

.map-fab-column.has-directions {
  top: calc(176px + var(--safe-top));
}

.layers-control-wrap {
  position: relative;
}

.layers-btn {
  position: relative;
}

.layers-btn.is-open {
  background: var(--color-primary);
  color: var(--color-text-inverse);
  border-color: var(--color-primary);
}

.layers-active-dot {
  position: absolute;
  top: 6px;
  right: 6px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--color-primary);
}

.layers-popover {
  position: absolute;
  top: 0;
  right: calc(100% + 10px);
  width: 228px;
  max-width: calc(100vw - 80px);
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

.layers-option {
  width: 100%;
  min-height: 38px;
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
  gap: 9px;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.14s ease, color 0.14s ease;
}

.layers-option:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

@media (hover: hover) {
  .layers-option:hover:not(:disabled):not(.selected) {
    background: var(--color-surface-hover);
    color: var(--color-text-main);
  }
}

.layers-option.selected {
  background: var(--color-selected-bg);
  color: var(--color-text-main);
  font-weight: 700;
}

.layers-option-icon,
.layers-option-check,
.layers-option-arrow {
  flex-shrink: 0;
}

.layers-option-arrow {
  color: var(--color-text-muted);
}

.layers-option-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.layers-option-title {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.layers-option-sub {
  font-size: 0.7rem;
  font-weight: 500;
  color: var(--color-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.layers-divider {
  height: 1px;
  background: var(--color-border-subtle);
  margin: 3px 4px;
}

.fab-btn {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-full);
  background: var(--color-surface-glass);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-card);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  color: var(--color-text-main);
  transition: transform 0.15s ease, background-color 0.15s ease, color 0.15s ease;
}

.fab-btn:active {
  transform: scale(0.92);
}

.locate-btn {
  color: var(--color-accent);
}

@media (hover: hover) {
  .locate-btn:hover {
    background-color: var(--badge-social-bg);
  }
}

.zoom-btn-group {
  display: flex;
  flex-direction: column;
  background: var(--color-surface-glass);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-card);
  overflow: hidden;
}

.zoom-btn-group .fab-btn {
  border: none;
  box-shadow: none;
  border-radius: 0;
  width: 40px;
  height: 36px;
}

.zoom-btn-group .zoom-in {
  border-bottom: 1px solid var(--color-border);
}

@media (max-width: 600px) {
  .fab-btn {
    width: 44px;
    height: 44px;
  }

  .zoom-btn-group .fab-btn {
    width: 44px;
    height: 40px;
  }

  .layers-option {
    min-height: 42px;
  }
}

@media (min-width: 900px) {
  .map-fab-column,
  .map-fab-column.has-directions {
    top: 16px;
    right: 16px;
  }
}
</style>

<!-- Global overrides for Leaflet DOM elements -->
<style>
:root[data-theme='dark'] .transit-map-wrapper .leaflet-container {
  background: var(--color-bg);
}

:root[data-theme='dark'] .transit-map-wrapper .leaflet-tile-pane {
  filter: grayscale(100%) invert(100%) brightness(88%) contrast(95%);
}

:root[data-theme='dark'] .transit-map-wrapper .destination-label-tag {
  background: #171717;
  color: #f5f5f5;
  border: 1px solid #383838;
}

:root[data-theme='dark'] .transit-map-wrapper .vehicle-pin {
  background-color: #f5f5f5 !important;
  color: #0a0a0a;
  border: 1.5px solid #000000;
}

:root[data-theme='dark'] .transit-map-wrapper .vehicle-sonar-ping {
  border-color: #a3a3a3 !important;
}

:root[data-theme='dark'] .transit-map-wrapper .leaflet-control-attribution {
  background: var(--color-surface-glass);
  color: var(--color-text-muted);
}

:root[data-theme='dark'] .transit-map-wrapper .leaflet-control-attribution a {
  color: var(--color-accent);
}

/* User location marker styling */
.custom-user-marker-wrapper {
  display: flex;
  align-items: center;
  justify-content: center;
}

.user-center-dot {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background-color: #2563eb;
  border: 2.5px solid #ffffff;
  box-shadow: 0 0 4px rgba(37, 99, 235, 0.6);
  z-index: 2;
}

.user-pulse-ring {
  position: absolute;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background-color: rgba(37, 99, 235, 0.25);
  animation: user-radar-pulse 2s infinite cubic-bezier(0.2, 0.8, 0.2, 1);
  z-index: 1;
}

@keyframes user-radar-pulse {
  0% { transform: scale(0.5); opacity: 1; }
  100% { transform: scale(1.6); opacity: 0; }
}

/* Stop marker styling */
.custom-stop-marker-wrapper {
  display: flex;
  align-items: center;
  justify-content: center;
}

.stop-pin {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background-color: var(--color-surface);
  border: 2px solid var(--color-text-muted);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.25);
  transition: transform 0.15s ease, border-color 0.15s ease;
}

.stop-inner-dot {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background-color: var(--color-text-muted);
}

.stop-pin.active-pin {
  border-color: var(--color-text-main);
  background-color: var(--color-surface-hover);
  transform: scale(1.25);
}

.stop-pin.active-pin .stop-inner-dot {
  background-color: var(--color-text-main);
}

/* Vehicle marker styling */
.custom-vehicle-marker-wrapper {
  display: flex;
  align-items: center;
  justify-content: center;
}

.vehicle-pin {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 3px 6px;
  border-radius: var(--radius-full);
  color: #ffffff;
  font-size: 0.68rem;
  font-weight: 800;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.28);
  white-space: nowrap;
}

.vehicle-pin.is-highlighted {
  outline: 2.5px solid #ffffff;
  transform: scale(1.1);
}

.vehicle-num {
  line-height: 1;
}

.vehicle-sonar-ping {
  position: absolute;
  inset: -3px;
  border: 2px solid currentColor;
  border-radius: var(--radius-full);
  animation: vehicle-radar 2s infinite ease-out;
  pointer-events: none;
}

@keyframes vehicle-radar {
  0% { transform: scale(1); opacity: 0.9; }
  100% { transform: scale(1.35); opacity: 0; }
}

/* Custom Popup Design System overrides */
.leaflet-popup-content-wrapper {
  padding: 0 !important;
  border-radius: var(--radius-md) !important;
  box-shadow: var(--shadow-floating) !important;
  background: var(--color-surface) !important;
  color: var(--color-text-main) !important;
  border: 1px solid var(--color-border);
  overflow: hidden;
}

.leaflet-popup-tip {
  background: var(--color-surface) !important;
}

.leaflet-popup-content {
  margin: 0 !important;
  line-height: 1.35 !important;
  font-family: inherit !important;
}

.stop-popup-content,
.vehicle-popup-content,
.destination-popup-content {
  padding: 10px 12px;
  font-size: 0.78rem;
  color: var(--color-text-main);
}

.popup-header {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 6px;
}

.popup-title {
  font-weight: 700;
  color: var(--color-text-main);
  font-size: 0.82rem;
}

.popup-lines {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

/* Vehicle popup */
.vehicle-header {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}

.vehicle-badge {
  padding: 2px 6px;
  border-radius: var(--radius-full);
  color: #ffffff;
  font-size: 0.68rem;
  font-weight: 800;
}

.dest-text {
  margin: 2px 0;
  font-size: 0.74rem;
  color: var(--color-text-muted);
}

.speed-text {
  margin: 2px 0 6px 0;
  font-size: 0.72rem;
}

.live-status-pill {
  display: inline-block;
  font-size: 0.68rem;
  color: var(--status-live-text);
  font-weight: 600;
}

/* Tooltip */
.custom-leaflet-tooltip {
  font-size: 0.72rem !important;
  font-weight: 600 !important;
  border-radius: var(--radius-sm) !important;
  box-shadow: var(--shadow-subtle) !important;
  background: var(--color-surface) !important;
  color: var(--color-text-main) !important;
  border: 1px solid var(--color-border) !important;
}

/* Destination marker and popups */
.custom-destination-marker-wrapper {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.destination-pin {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background-color: #ef4444;
  color: #ffffff;
  border: 2.5px solid #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 8px rgba(239, 68, 68, 0.55);
  z-index: 3;
}

.destination-pulse-ring {
  position: absolute;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background-color: rgba(239, 68, 68, 0.35);
  animation: dest-radar-pulse 2s infinite cubic-bezier(0.2, 0.8, 0.2, 1);
  z-index: 1;
}

@keyframes dest-radar-pulse {
  0% { transform: scale(0.6); opacity: 1; }
  100% { transform: scale(1.6); opacity: 0; }
}

.destination-label-tag {
  position: absolute;
  top: 32px;
  background: rgba(15, 23, 42, 0.92);
  color: #ffffff;
  padding: 2px 6px;
  border-radius: var(--radius-sm);
  font-size: 0.65rem;
  font-weight: 700;
  white-space: nowrap;
  box-shadow: var(--shadow-subtle);
  pointer-events: none;
  z-index: 4;
}

/* Boarding stop marker styling */
.custom-board-marker-wrapper {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.board-pin {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background-color: #10b981;
  color: #ffffff;
  border: 2px solid #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 6px rgba(16, 185, 129, 0.45);
  z-index: 3;
}

.board-label-tag {
  position: absolute;
  top: 26px;
  background: rgba(6, 78, 59, 0.92);
  color: #ffffff;
  padding: 2px 6px;
  border-radius: var(--radius-sm);
  font-size: 0.65rem;
  font-weight: 700;
  white-space: nowrap;
  box-shadow: var(--shadow-subtle);
  pointer-events: none;
  z-index: 4;
}

/* Alighting stop marker styling */
.custom-alight-marker-wrapper {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.alight-pin {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background-color: #f59e0b;
  color: #ffffff;
  border: 2px solid #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 6px rgba(245, 158, 11, 0.45);
  z-index: 3;
}

.alight-label-tag {
  position: absolute;
  top: 26px;
  background: rgba(146, 64, 14, 0.92);
  color: #ffffff;
  padding: 2px 6px;
  border-radius: var(--radius-sm);
  font-size: 0.65rem;
  font-weight: 700;
  white-space: nowrap;
  box-shadow: var(--shadow-subtle);
  pointer-events: none;
  z-index: 4;
}

.destination-badge {
  display: inline-block;
  background: var(--badge-lab-bg);
  color: var(--badge-lab-text);
  font-size: 0.65rem;
  font-weight: 800;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  padding: 2px 6px;
  border-radius: var(--radius-full);
  margin-bottom: 4px;
}

.dest-sub {
  margin: 2px 0 0;
  font-size: 0.72rem;
  color: var(--color-text-muted);
}

/* Faculty POIs & Student Spots markers */
.custom-poi-marker-wrapper {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.poi-pin,
.spot-pin {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  color: #ffffff;
  border: 2px solid #ffffff;
  font-size: 0.7rem;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.28);
}

.spot-pin {
  background-color: #ea580c;
  font-size: 0.72rem;
}

.poi-label-tag,
.spot-label-tag {
  position: absolute;
  top: 26px;
  background: var(--color-surface-glass);
  color: var(--color-text-main);
  border: 1px solid var(--color-border-dark);
  padding: 1px 6px;
  border-radius: var(--radius-xs);
  font-size: 0.62rem;
  font-weight: 700;
  white-space: nowrap;
  box-shadow: var(--shadow-subtle);
  pointer-events: none;
}

.spot-label-tag {
  border-color: var(--badge-spot-border);
  color: var(--badge-spot-text);
}

.poi-popup-content {
  padding: 10px 12px;
  min-width: 190px;
  max-width: 240px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.poi-popup-badge {
  display: inline-block;
  align-self: flex-start;
  font-size: 0.63rem;
  font-weight: 800;
  text-transform: uppercase;
  letter-spacing: 0.03em;
  background: var(--badge-social-bg);
  color: var(--badge-social-text);
  padding: 2px 6px;
  border-radius: var(--radius-full);
}

.poi-popup-badge.spot {
  background: var(--badge-spot-bg);
  color: var(--badge-spot-text);
}

.poi-popup-title {
  font-size: 0.84rem;
  font-weight: 800;
  color: var(--color-text-main);
}

.poi-popup-sub {
  font-size: 0.72rem;
  color: var(--color-text-muted);
}

.poi-popup-meta {
  font-size: 0.72rem;
  color: var(--color-text-secondary);
  font-weight: 600;
}

.popup-route-btn {
  margin-top: 4px;
  border: none;
  background: var(--color-primary);
  color: var(--color-text-inverse);
  font-size: 0.72rem;
  font-weight: 700;
  padding: 6px 10px;
  border-radius: var(--radius-full);
  cursor: pointer;
  align-self: flex-start;
}

.popup-route-btn:hover {
  background: var(--color-primary-light);
}
</style>
