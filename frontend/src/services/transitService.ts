import { CLUJ_CENTER } from '../constants/uiOptions'
import type {
  BackendRouteShape,
  BackendRouteStops,
  BuildingRouteOption,
  BuildingRouteResult,
  DestinationItem,
  OsrmRouteDetails,
  TransitRoute,
  TransitRouteResult,
  TransitStop,
  TransitVehicle,
  UbbBuilding,
  UserLocation,
} from '../types/transit'
import { apiJson } from './apiClient'

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api'

export class TransitService {
  private routesCache: TransitRoute[] | null = null
  private routesPromise: Promise<TransitRoute[]> | null = null

  private stopsCache: TransitStop[] | null = null
  private stopsPromise: Promise<TransitStop[]> | null = null

  private buildingsCache: UbbBuilding[] | null = null
  private buildingsPromise: Promise<UbbBuilding[]> | null = null

  private routeShapesCache = new Map<number, BackendRouteShape[]>()
  private routeStopsCache = new Map<number, number[]>()

  private osrmCache = new Map<string, OsrmRouteDetails>()
  private routeCache = new Map<string, { data: BuildingRouteResult; timestamp: number }>()
  private coordRouteCache = new Map<string, { data: TransitRouteResult; timestamp: number }>()
  private static readonly ROUTE_CACHE_TTL_MS = 20_000

  /**
   * Preluare rute de tranzit din backend cu cache in memorie
   */
  async getRoutes(): Promise<TransitRoute[]> {
    if (this.routesCache) return this.routesCache
    if (this.routesPromise) return this.routesPromise

    this.routesPromise = (async () => {
      const data = await apiJson<TransitRoute[]>('/transit/routes', { skipAuth: true })
      const normalized = Array.isArray(data) ? data : []
      this.routesCache = normalized
      return normalized
    })().finally(() => {
      this.routesPromise = null
    })

    return this.routesPromise
  }

  /**
   * Preluare statii de tranzit din backend cu cache in memorie
   */
  async getStops(): Promise<TransitStop[]> {
    if (this.stopsCache) return this.stopsCache
    if (this.stopsPromise) return this.stopsPromise

    this.stopsPromise = (async () => {
      const data = await apiJson<TransitStop[]>('/transit/stops', { skipAuth: true })
      const normalized = Array.isArray(data)
        ? data.map((s) => ({
            ...s,
            lines: Array.isArray(s.lines) ? s.lines : [],
          }))
        : []
      this.stopsCache = normalized
      return normalized
    })().finally(() => {
      this.stopsPromise = null
    })

    return this.stopsPromise
  }

  /**
   * Preluare vehicule live active din backend
   */
  async getActiveVehicles(): Promise<TransitVehicle[]> {
    const data = await apiJson<TransitVehicle[]>('/transit/vehicles?activeOnly=true', {
      skipAuth: true,
    })
    return Array.isArray(data) ? data : []
  }

  /**
   * Preluare cladiri UBB cu coordonate (cu cache in memorie)
   */
  async getBuildings(): Promise<UbbBuilding[]> {
    if (this.buildingsCache) return this.buildingsCache
    if (this.buildingsPromise) return this.buildingsPromise

    this.buildingsPromise = (async () => {
      const data = await apiJson<UbbBuilding[]>('/buildings', { skipAuth: true })
      const normalized = Array.isArray(data) ? data : []
      this.buildingsCache = normalized
      return normalized
    })().finally(() => {
      this.buildingsPromise = null
    })

    return this.buildingsPromise
  }

  /**
   * Preluare traseul geometric (per directie) pentru o linie din GTFS pe backend
   */
  async getRouteShapes(routeId: number): Promise<BackendRouteShape[]> {
    const cached = this.routeShapesCache.get(routeId)
    if (cached) return cached

    const data = await apiJson<BackendRouteShape[]>(
      `/transit/${encodeURIComponent(String(routeId))}/shapes`,
      { skipAuth: true },
    )
    const normalized = Array.isArray(data) ? data : []
    this.routeShapesCache.set(routeId, normalized)
    return normalized
  }

  /**
   * Preluare lista de stopId-uri deservite de o linie din GTFS pe backend
   */
  async getRouteStops(routeId: number): Promise<number[]> {
    const cached = this.routeStopsCache.get(routeId)
    if (cached) return cached

    const data = await apiJson<BackendRouteStops>(
      `/transit/${encodeURIComponent(String(routeId))}/stops`,
      { skipAuth: true },
    )
    const stopIds = Array.isArray(data?.stopIds) ? data.stopIds : []
    this.routeStopsCache.set(routeId, stopIds)
    return stopIds
  }

  /**
   * Cautare destinatii (cladiri UBB, statii CTP, linii de transport) exclusiv din backend
   */
  async searchDestinations(rawQuery: string): Promise<DestinationItem[]> {
    const q = rawQuery.trim().toLowerCase()
    const [buildingsRes, stopsRes, routesRes] = await Promise.allSettled([
      this.getBuildings(),
      this.getStops(),
      this.getRoutes(),
    ])

    const buildings = buildingsRes.status === 'fulfilled' ? buildingsRes.value : []
    const stops = stopsRes.status === 'fulfilled' ? stopsRes.value : []
    const routes = routesRes.status === 'fulfilled' ? routesRes.value : []

    const results: DestinationItem[] = []

    // 1. Cladiri UBB
    buildings.forEach((b) => {
      const match =
        !q ||
        b.name.toLowerCase().includes(q) ||
        b.code.toLowerCase().includes(q) ||
        (b.address && b.address.toLowerCase().includes(q))
      if (match) {
        results.push({
          id: `bld-${b.id}`,
          type: 'building',
          title: b.name,
          subtitle: b.address || `Campus UBB (${b.code})`,
          latitude: b.latitude,
          longitude: b.longitude,
          buildingId: b.id,
          address: b.address || 'Cluj-Napoca',
        })
      }
    })

    // 2. Statii CTP
    stops.forEach((s) => {
      const match =
        !q ||
        s.stopName.toLowerCase().includes(q) ||
        (s.stopCode && s.stopCode.toLowerCase().includes(q)) ||
        (s.lines && s.lines.some((l) => l.toLowerCase().includes(q)))
      if (match) {
        results.push({
          id: `stop-${s.stopId}`,
          type: 'stop',
          title: `Statia ${s.stopName}`,
          subtitle: s.lines && s.lines.length > 0 ? `Linii: ${s.lines.join(', ')}` : 'Statie CTP',
          latitude: s.stopLat,
          longitude: s.stopLon,
          stopId: s.stopId,
          address: 'Cluj-Napoca',
        })
      }
    })

    // 3. Linii de transport
    routes.forEach((r) => {
      const match =
        q &&
        (r.routeShortName.toLowerCase().includes(q) ||
          r.routeLongName.toLowerCase().includes(q) ||
          `linia ${r.routeShortName.toLowerCase()}`.includes(q))
      if (match) {
        results.push({
          id: `route-${r.routeId}`,
          type: 'line',
          title: `Linia ${r.routeShortName}`,
          subtitle: r.routeLongName,
          latitude: CLUJ_CENTER[0],
          longitude: CLUJ_CENTER[1],
          routeId: r.routeId,
          lineName: r.routeShortName,
          address: r.routeLongName,
        })
      }
    })

    if (!q) {
      return results.slice(0, 7)
    }

    return results.slice(0, 10)
  }

  /**
   * Calculeaza ruta de transport catre o cladire exclusiv prin backend (/api/buildings/{id}/route)
   */
  async getRouteToBuilding(
    buildingId: number,
    fromLat: number,
    fromLon: number,
  ): Promise<BuildingRouteResult> {
    const cacheKey = `${buildingId}:${fromLat.toFixed(3)},${fromLon.toFixed(3)}`
    const cached = this.routeCache.get(cacheKey)
    if (cached && Date.now() - cached.timestamp < TransitService.ROUTE_CACHE_TTL_MS) {
      return cached.data
    }

    const controller = new AbortController()
    const timeoutId = setTimeout(() => controller.abort(), 8000)

    try {
      const response = await fetch(
        `${API_BASE}/buildings/${buildingId}/route?fromLat=${fromLat}&fromLon=${fromLon}`,
        { headers: { Accept: 'application/json' }, signal: controller.signal },
      )
      if (!response.ok) {
        throw new Error(`Eroare server (${response.status}) la calcularea rutei.`)
      }
      const raw = await response.json()
      if (!raw || !Array.isArray(raw.options)) {
        throw new Error('Raspuns invalid de la serviciul de rutare.')
      }

      const result: BuildingRouteResult = {
        ...raw,
        options: this.normalizeRouteOptions(raw.options),
      }
      this.routeCache.set(cacheKey, { data: result, timestamp: Date.now() })
      return result
    } finally {
      clearTimeout(timeoutId)
    }
  }

  /**
   * Calculeaza ruta de transport catre orice coordonate (ex. locatii de studenti, POI-uri, statii)
   * prin backend (/api/transit/route)
   */
  async getRouteToCoordinates(
    fromLat: number,
    fromLon: number,
    toLat: number,
    toLon: number,
  ): Promise<TransitRouteResult> {
    const cacheKey = `${fromLat.toFixed(3)},${fromLon.toFixed(3)}->${toLat.toFixed(3)},${toLon.toFixed(3)}`
    const cached = this.coordRouteCache.get(cacheKey)
    if (cached && Date.now() - cached.timestamp < TransitService.ROUTE_CACHE_TTL_MS) {
      return cached.data
    }

    const controller = new AbortController()
    const timeoutId = setTimeout(() => controller.abort(), 8000)

    try {
      const response = await fetch(
        `${API_BASE}/transit/route?fromLat=${fromLat}&fromLon=${fromLon}&toLat=${toLat}&toLon=${toLon}`,
        { headers: { Accept: 'application/json' }, signal: controller.signal },
      )
      if (!response.ok) {
        throw new Error(`Eroare server (${response.status}) la calcularea rutei.`)
      }
      const raw = await response.json()
      if (!raw || !Array.isArray(raw.options)) {
        throw new Error('Raspuns invalid de la serviciul de rutare.')
      }

      const result: TransitRouteResult = {
        ...raw,
        options: this.normalizeRouteOptions(raw.options),
      }
      this.coordRouteCache.set(cacheKey, { data: result, timestamp: Date.now() })
      return result
    } finally {
      clearTimeout(timeoutId)
    }
  }

  private normalizeRouteOptions(
    rawOptions: Array<
      Omit<BuildingRouteOption, 'path'> & {
        path?: Array<{ latitude?: number; longitude?: number; lat?: number; lon?: number }>
      }
    >,
  ): BuildingRouteOption[] {
    return rawOptions.map((opt) => ({
      ...opt,
      path: (opt.path || [])
        .map((p) => ({
          latitude: Number(p.latitude ?? p.lat),
          longitude: Number(p.longitude ?? p.lon),
        }))
        .filter(
          (p) =>
            Number.isFinite(p.latitude) &&
            Number.isFinite(p.longitude) &&
            !(p.latitude === 0 && p.longitude === 0),
        ),
    }))
  }

  /**
   * Curata o polilinie: elimina coordonate invalide/duplicate consecutive si micro-reversari A -> B -> A
   */
  cleanPolyline(coords: [number, number][]): [number, number][] {
    if (!coords || coords.length === 0) return []

    const deduped: [number, number][] = []
    for (const pt of coords) {
      if (!pt || !Number.isFinite(pt[0]) || !Number.isFinite(pt[1])) continue
      if (pt[0] === 0 && pt[1] === 0) continue

      if (deduped.length === 0) {
        deduped.push([pt[0], pt[1]])
      } else {
        const last = deduped[deduped.length - 1]!
        if (this.getDistanceMeters(last[0], last[1], pt[0], pt[1]) >= 2) {
          deduped.push([pt[0], pt[1]])
        }
      }
    }

    if (deduped.length < 3) return deduped

    // Elimina varfurile de tip backtrack imediat (A -> B -> A) din datele GTFS
    const cleaned: [number, number][] = []
    for (let i = 0; i < deduped.length; i++) {
      const curr = deduped[i]!
      if (cleaned.length >= 1 && i < deduped.length - 1) {
        const prev = cleaned[cleaned.length - 1]!
        const next = deduped[i + 1]!
        const distPrevNext = this.getDistanceMeters(prev[0], prev[1], next[0], next[1])
        const distPrevCurr = this.getDistanceMeters(prev[0], prev[1], curr[0], curr[1])
        if (distPrevNext < 15 && distPrevCurr > 20) {
          continue
        }
      }
      cleaned.push(curr)
    }

    return cleaned
  }

  /**
   * Calculeaza lungimea totala in metri a unei polilinii
   */
  getPolylineLengthMeters(coords: [number, number][]): number {
    let total = 0
    for (let i = 1; i < coords.length; i++) {
      const a = coords[i - 1]!
      const b = coords[i]!
      total += this.getDistanceMeters(a[0], a[1], b[0], b[1])
    }
    return total
  }

  /**
   * Obtine geometria si distanta reala a drumului intre doua puncte folosind profil real pietonal sau auto.
   * Pentru pietoni foloseste routing.openstreetmap.de/routed-foot (cu alternative si selectia celei mai scurte)
   * si fallback Valhalla pedestrian (shortest: true). NU foloseste router.project-osrm.org pentru foot
   * deoarece acel server returneaza doar rute auto.
   */
  async getOsrmRouteDetails(
    fromLat: number,
    fromLon: number,
    toLat: number,
    toLon: number,
    profile: 'foot' | 'driving' = 'foot',
  ): Promise<OsrmRouteDetails | null> {
    const dist = this.getDistanceMeters(fromLat, fromLon, toLat, toLon)
    if (dist < 25) {
      return {
        path: [
          [fromLat, fromLon],
          [toLat, toLon],
        ],
        distanceMeters: Math.round(dist),
        durationSeconds: Math.max(1, Math.round(dist / 1.25)),
      }
    }

    const cacheKey = `${profile}:${fromLat.toFixed(4)},${fromLon.toFixed(4)}->${toLat.toFixed(4)},${toLon.toFixed(4)}`
    const cached = this.osrmCache.get(cacheKey)
    if (cached) {
      return cached
    }

    let result: OsrmRouteDetails | null = null
    if (profile === 'foot') {
      const footUrl =
        `https://routing.openstreetmap.de/routed-foot/route/v1/foot/` +
        `${fromLon},${fromLat};${toLon},${toLat}` +
        `?overview=full&geometries=geojson&alternatives=true`
      result = await this.fetchOsrmFootOrCar(footUrl, 5000)
      if (!result) {
        result = await this.fetchValhallaPedestrian(fromLat, fromLon, toLat, toLon)
      }
    } else {
      const carUrl =
        `https://routing.openstreetmap.de/routed-car/route/v1/driving/` +
        `${fromLon},${fromLat};${toLon},${toLat}` +
        `?overview=full&geometries=geojson`
      result = await this.fetchOsrmFootOrCar(carUrl, 5000)
      if (!result) {
        const fallbackCarUrl =
          `https://router.project-osrm.org/route/v1/driving/` +
          `${fromLon},${fromLat};${toLon},${toLat}` +
          `?overview=full&geometries=geojson`
        result = await this.fetchOsrmFootOrCar(fallbackCarUrl, 5000)
      }
    }

    if (result && result.path.length >= 2) {
      this.osrmCache.set(cacheKey, result)
      return result
    }
    return null
  }

  /**
   * Obtine geometria reala a drumului intre doua puncte folosind OSRM (pietonal sau auto).
   * Returneaza [lat, lon][] sau [] la eroare.
   */
  async getOsrmRoute(
    fromLat: number,
    fromLon: number,
    toLat: number,
    toLon: number,
    profile: 'foot' | 'driving' = 'foot',
  ): Promise<[number, number][]> {
    const details = await this.getOsrmRouteDetails(fromLat, fromLon, toLat, toLon, profile)
    return details?.path ?? []
  }

  private async fetchWithTimeout(
    url: string,
    init: RequestInit | undefined,
    timeoutMs: number,
  ): Promise<Response | null> {
    const controller = new AbortController()
    const timeoutId = setTimeout(() => controller.abort(), timeoutMs)
    try {
      return await fetch(url, { ...init, signal: controller.signal })
    } catch {
      return null
    } finally {
      clearTimeout(timeoutId)
    }
  }

  private async fetchOsrmFootOrCar(url: string, timeoutMs: number): Promise<OsrmRouteDetails | null> {
    const response = await this.fetchWithTimeout(url, undefined, timeoutMs)
    if (!response || !response.ok) {
      return null
    }
    try {
      const data = await response.json()
      const routes: Array<{
        distance?: number
        duration?: number
        geometry?: { coordinates?: [number, number][] }
      }> = Array.isArray(data?.routes) ? data.routes : []

      let best: OsrmRouteDetails | null = null
      for (const route of routes) {
        const coords = route?.geometry?.coordinates
        if (!Array.isArray(coords) || coords.length < 2) {
          continue
        }
        const path = this.cleanPolyline(
          coords.map(([lon, lat]: [number, number]) => [lat, lon] as [number, number]),
        )
        if (path.length < 2) {
          continue
        }
        const distanceMeters =
          typeof route.distance === 'number' && Number.isFinite(route.distance)
            ? route.distance
            : this.getPolylineLengthMeters(path)
        const durationSeconds =
          typeof route.duration === 'number' && Number.isFinite(route.duration)
            ? route.duration
            : Math.round(distanceMeters / 1.25)

        if (!best || distanceMeters < best.distanceMeters) {
          best = { path, distanceMeters, durationSeconds }
        }
      }
      return best
    } catch {
      return null
    }
  }

  private async fetchValhallaPedestrian(
    fromLat: number,
    fromLon: number,
    toLat: number,
    toLon: number,
  ): Promise<OsrmRouteDetails | null> {
    const response = await this.fetchWithTimeout(
      'https://valhalla1.openstreetmap.de/route',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'application/json',
        },
        body: JSON.stringify({
          locations: [
            { lat: fromLat, lon: fromLon },
            { lat: toLat, lon: toLon },
          ],
          costing: 'pedestrian',
          costing_options: {
            pedestrian: { shortest: true },
          },
          alternates: 2,
          units: 'kilometers',
        }),
      },
      5000,
    )
    if (!response || !response.ok) {
      return null
    }
    try {
      const data = await response.json()
      type ValhallaTrip = {
        legs?: Array<{ shape?: string }>
        summary?: { length?: number; time?: number }
      }
      const candidates: ValhallaTrip[] = []
      if (data?.trip) {
        candidates.push(data.trip)
      }
      if (Array.isArray(data?.alternates)) {
        for (const alt of data.alternates) {
          if (alt?.trip) {
            candidates.push(alt.trip)
          }
        }
      }

      let best: OsrmRouteDetails | null = null
      for (const trip of candidates) {
        const legs = Array.isArray(trip.legs) ? trip.legs : []
        const rawCoords: [number, number][] = []
        for (const leg of legs) {
          if (typeof leg?.shape === 'string' && leg.shape.length > 0) {
            rawCoords.push(...this.decodePolyline6(leg.shape))
          }
        }
        const path = this.cleanPolyline(rawCoords)
        if (path.length < 2) {
          continue
        }
        const distanceMeters =
          typeof trip.summary?.length === 'number' && Number.isFinite(trip.summary.length)
            ? trip.summary.length * 1000
            : this.getPolylineLengthMeters(path)
        const durationSeconds =
          typeof trip.summary?.time === 'number' && Number.isFinite(trip.summary.time)
            ? trip.summary.time
            : Math.round(distanceMeters / 1.25)

        if (!best || distanceMeters < best.distanceMeters) {
          best = { path, distanceMeters, durationSeconds }
        }
      }
      return best
    } catch {
      return null
    }
  }

  /**
   * Decodeaza un string encoded polyline cu precizie 1e6 (formatul Valhalla)
   */
  private decodePolyline6(encoded: string): [number, number][] {
    const coordinates: [number, number][] = []
    let index = 0
    let lat = 0
    let lon = 0

    while (index < encoded.length) {
      let shift = 0
      let result = 0
      let byte: number
      do {
        byte = encoded.charCodeAt(index++) - 63
        result |= (byte & 0x1f) << shift
        shift += 5
      } while (byte >= 0x20 && index < encoded.length)
      lat += result & 1 ? ~(result >> 1) : result >> 1

      shift = 0
      result = 0
      do {
        byte = encoded.charCodeAt(index++) - 63
        result |= (byte & 0x1f) << shift
        shift += 5
      } while (byte >= 0x20 && index < encoded.length)
      lon += result & 1 ? ~(result >> 1) : result >> 1

      coordinates.push([lat / 1e6, lon / 1e6])
    }

    return coordinates
  }

  /**
   * Distanta aproximativa in metri (Haversine)
   */
  getDistanceMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
    const R = 6371e3
    const p1 = (lat1 * Math.PI) / 180
    const p2 = (lat2 * Math.PI) / 180
    const dp = ((lat2 - lat1) * Math.PI) / 180
    const dl = ((lon2 - lon1) * Math.PI) / 180
    const a =
      Math.sin(dp / 2) * Math.sin(dp / 2) +
      Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2)
    const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    return R * c
  }

  /**
   * Obtine pozitia reala a utilizatorului via Geolocation API (fara locatie simulata)
   */
  async getUserLocation(): Promise<UserLocation | null> {
    if (!('geolocation' in navigator)) {
      return null
    }

    return new Promise((resolve) => {
      navigator.geolocation.getCurrentPosition(
        (position) => {
          resolve({
            latitude: position.coords.latitude,
            longitude: position.coords.longitude,
            accuracy: position.coords.accuracy,
            isSimulated: false,
          })
        },
        () => {
          resolve(null)
        },
        {
          enableHighAccuracy: false,
          timeout: 8000,
          maximumAge: 30000,
        },
      )
    })
  }

  /**
   * Urmareste locatia utilizatorului in timp real via Geolocation API.
   * Porneste rapid cu un fix de retea/Wi-Fi si trece automat la mod standard daca high-accuracy da timeout.
   */
  watchUserLocation(
    onUpdate: (loc: UserLocation) => void,
    onError?: (reason: 'denied' | 'unavailable' | 'timeout') => void,
  ): () => void {
    if (!('geolocation' in navigator)) {
      onError?.('unavailable')
      return () => {}
    }

    let isStopped = false
    let activeWatchId: number | null = null
    let fallbackStarted = false

    const emitPosition = (position: GeolocationPosition) => {
      if (isStopped) return
      onUpdate({
        latitude: position.coords.latitude,
        longitude: position.coords.longitude,
        accuracy: position.coords.accuracy,
        isSimulated: false,
      })
    }

    const startWatch = (highAccuracy: boolean) => {
      if (isStopped) return
      if (activeWatchId !== null) {
        navigator.geolocation.clearWatch(activeWatchId)
        activeWatchId = null
      }

      activeWatchId = navigator.geolocation.watchPosition(
        emitPosition,
        (err) => {
          if (isStopped) return
          console.warn('[Geolocation]', err.code, err.message)

          if (err.code === 1) {
            onError?.('denied')
            return
          }

          if (highAccuracy && !fallbackStarted && (err.code === 2 || err.code === 3)) {
            fallbackStarted = true
            startWatch(false)
            return
          }

          const reason = err.code === 3 ? 'timeout' : 'unavailable'
          onError?.(reason)
        },
        highAccuracy
          ? { enableHighAccuracy: true, maximumAge: 10000, timeout: 15000 }
          : { enableHighAccuracy: false, maximumAge: 30000, timeout: 20000 },
      )
    }

    // Fix initial rapid (Wi-Fi / retea) util mai ales pe laptop/desktop fara GPS hardware
    navigator.geolocation.getCurrentPosition(
      emitPosition,
      () => {
        // Eroarea de la fix-ul rapid este ignorata; watchPosition gestioneaza starea finala
      },
      {
        enableHighAccuracy: false,
        maximumAge: 60000,
        timeout: 10000,
      },
    )

    startWatch(true)

    return () => {
      isStopped = true
      if (activeWatchId !== null) {
        navigator.geolocation.clearWatch(activeWatchId)
        activeWatchId = null
      }
    }
  }
}

export const transitService = new TransitService()
