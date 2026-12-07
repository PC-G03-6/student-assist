import type {
  TransitStop,
  TransitRoute,
  TransitVehicle,
  RouteShape,
  UbbBuilding,
  UserLocation,
  DestinationItem,
  BuildingRouteResult,
  BuildingRouteOption,
} from '../types/transit'
import {
  CLUJ_CENTER,
  CLUJ_FALLBACK_ROUTES,
  CLUJ_FALLBACK_STOPS,
  CLUJ_FALLBACK_VEHICLES,
  CLUJ_ROUTE_SHAPES,
  UBB_BUILDINGS,
} from './transitData'

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api'

export class TransitService {
  private routesCache: TransitRoute[] | null = null
  private routesPromise: Promise<TransitRoute[]> | null = null

  private stopsCache: TransitStop[] | null = null
  private stopsPromise: Promise<TransitStop[]> | null = null

  private buildingsCache: UbbBuilding[] | null = null
  private buildingsPromise: Promise<UbbBuilding[]> | null = null

  private osrmCache = new Map<string, [number, number][]>()
  private routeCache = new Map<string, { data: BuildingRouteResult; timestamp: number }>()
  private static readonly ROUTE_CACHE_TTL_MS = 20_000

  /**
   * Preluare rute de tranzit din backend cu cache in memorie si fallback la rutele locale
   */
  async getRoutes(): Promise<TransitRoute[]> {
    if (this.routesCache) return this.routesCache
    if (this.routesPromise) return this.routesPromise

    this.routesPromise = (async () => {
      try {
        const response = await fetch(`${API_BASE}/transit/routes`, {
          headers: { Accept: 'application/json' },
        })
        if (!response.ok) throw new Error(`HTTP error ${response.status}`)
        const data = await response.json()
        if (Array.isArray(data) && data.length > 0) {
          this.routesCache = data
          return data
        }
      } catch {
        // Backend inaccesibil sau fara date -> fallback
      }
      this.routesCache = CLUJ_FALLBACK_ROUTES
      return CLUJ_FALLBACK_ROUTES
    })().finally(() => {
      this.routesPromise = null
    })

    return this.routesPromise
  }

  /**
   * Preluare statii de tranzit din backend cu cache in memorie si fallback
   */
  async getStops(): Promise<TransitStop[]> {
    if (this.stopsCache) return this.stopsCache
    if (this.stopsPromise) return this.stopsPromise

    this.stopsPromise = (async () => {
      try {
        const response = await fetch(`${API_BASE}/transit/stops`, {
          headers: { Accept: 'application/json' },
        })
        if (!response.ok) throw new Error(`HTTP error ${response.status}`)
        const data = await response.json()
        if (Array.isArray(data) && data.length > 0) {
          const normalized = data.map((s: TransitStop) => {
            const fallback = CLUJ_FALLBACK_STOPS.find(
              (fb) =>
                fb.stopId === s.stopId ||
                fb.stopName.toLowerCase() === s.stopName.toLowerCase(),
            )
            return {
              ...s,
              lines: s.lines || fallback?.lines || [],
            }
          })
          this.stopsCache = normalized
          return normalized
        }
      } catch {
        // Fallback
      }
      this.stopsCache = CLUJ_FALLBACK_STOPS
      return CLUJ_FALLBACK_STOPS
    })().finally(() => {
      this.stopsPromise = null
    })

    return this.stopsPromise
  }

  /**
   * Preluare vehicule live active din backend cu fallback
   */
  async getActiveVehicles(): Promise<TransitVehicle[]> {
    try {
      const response = await fetch(`${API_BASE}/transit/vehicles?activeOnly=true`, {
        headers: { Accept: 'application/json' },
      })
      if (!response.ok) throw new Error(`HTTP error ${response.status}`)
      const data = await response.json()
      if (Array.isArray(data) && data.length > 0) {
        return data
      }
    } catch {
      // Fallback
    }
    return CLUJ_FALLBACK_VEHICLES
  }

  /**
   * Preluare cladiri UBB cu coordonate (cu cache in memorie)
   */
  async getBuildings(): Promise<UbbBuilding[]> {
    if (this.buildingsCache) return this.buildingsCache
    if (this.buildingsPromise) return this.buildingsPromise

    this.buildingsPromise = (async () => {
      try {
        const response = await fetch(`${API_BASE}/buildings`, {
          headers: { Accept: 'application/json' },
        })
        if (!response.ok) throw new Error(`HTTP error ${response.status}`)
        const data = await response.json()
        if (Array.isArray(data) && data.length > 0) {
          this.buildingsCache = data
          return data
        }
      } catch {
        // Fallback
      }
      this.buildingsCache = UBB_BUILDINGS
      return UBB_BUILDINGS
    })().finally(() => {
      this.buildingsPromise = null
    })

    return this.buildingsPromise
  }

  /**
   * Returneaza forma geometrica (puncte lat/lon) pentru o linie de transport
   */
  getRouteShapes(): Record<string, RouteShape> {
    return CLUJ_ROUTE_SHAPES
  }

  /**
   * Cautare destinatii (cladiri UBB, statii CTP, linii de transport)
   */
  async searchDestinations(rawQuery: string): Promise<DestinationItem[]> {
    const q = rawQuery.trim().toLowerCase()
    const [buildings, stops, routes] = await Promise.all([
      this.getBuildings(),
      this.getStops(),
      this.getRoutes(),
    ])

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
        const shape = CLUJ_ROUTE_SHAPES[r.routeShortName]
        const firstCoord = shape?.coordinates[0] || [CLUJ_CENTER[0], CLUJ_CENTER[1]]
        results.push({
          id: `route-${r.routeId}`,
          type: 'line',
          title: `Linia ${r.routeShortName}`,
          subtitle: r.routeLongName,
          latitude: firstCoord[0],
          longitude: firstCoord[1],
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
   * Calculeaza ruta de transport catre o cladire (din backend cu cache scurt si timeout, sau calcul local fallback)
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
      if (response.ok) {
        const raw = await response.json()
        if (raw && Array.isArray(raw.options)) {
          const normalizedOptions: BuildingRouteOption[] = raw.options.map(
            (
              opt: Omit<BuildingRouteOption, 'path'> & {
                path?: Array<{ latitude?: number; longitude?: number; lat?: number; lon?: number }>
              },
            ) => ({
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
            }),
          )
          const result: BuildingRouteResult = {
            ...raw,
            options: normalizedOptions,
          }
          this.routeCache.set(cacheKey, { data: result, timestamp: Date.now() })
          return result
        }
      }
    } catch {
      // Backend indisponibil sau timeout -> fallback local
    } finally {
      clearTimeout(timeoutId)
    }

    const buildings = await this.getBuildings()
    const targetBuilding: UbbBuilding =
      buildings.find((b) => b.id === buildingId) ||
      buildings[0] ||
      UBB_BUILDINGS[0]!
    const directDist = Math.round(
      this.getDistanceMeters(fromLat, fromLon, targetBuilding.latitude, targetBuilding.longitude),
    )
    const walkMins = Math.max(1, Math.ceil((directDist * 1.3) / 75))

    const options =
      directDist < 400
        ? []
        : this.findTransitRoutes(
            fromLat,
            fromLon,
            targetBuilding.latitude,
            targetBuilding.longitude,
            targetBuilding.name,
          )

    return {
      building: targetBuilding,
      origin: { latitude: fromLat, longitude: fromLon },
      directDistanceMeters: directDist,
      walkOnlyMinutes: walkMins,
      options,
    }
  }

  /**
   * Gaseste pana la `maxOptions` rute alternative de transport in comun, sortate dupa durata totala.
   */
  findTransitRoutes(
    fromLat: number,
    fromLon: number,
    destLat: number,
    destLon: number,
    hint?: string,
    maxOptions = 3,
  ): BuildingRouteOption[] {
    const directDist = this.getDistanceMeters(fromLat, fromLon, destLat, destLon)
    if (directDist < 400) {
      return []
    }

    const shapes = CLUJ_ROUTE_SHAPES
    const stops = CLUJ_FALLBACK_STOPS

    interface ScoredOption {
      option: BuildingRouteOption
      tieScore: number
    }

    const candidates: ScoredOption[] = []

    for (const line of Object.keys(shapes)) {
      const shape = shapes[line]
      if (!shape) continue

      const lineStops = stops.filter((s) => s.lines && s.lines.includes(line))
      if (lineStops.length < 2) continue

      let nearestBoard = lineStops[0]!
      let minBoardDist = Infinity
      for (const s of lineStops) {
        const d = this.getDistanceMeters(fromLat, fromLon, s.stopLat, s.stopLon)
        if (d < minBoardDist) {
          minBoardDist = d
          nearestBoard = s
        }
      }

      let nearestAlight = lineStops[0]!
      let minAlightDist = Infinity
      for (const s of lineStops) {
        const d = this.getDistanceMeters(destLat, destLon, s.stopLat, s.stopLon)
        if (d < minAlightDist) {
          minAlightDist = d
          nearestAlight = s
        }
      }

      if (nearestBoard.stopId === nearestAlight.stopId) {
        continue
      }

      if (minBoardDist + minAlightDist >= directDist * 1.15) {
        continue
      }

      const rawSliced = this.sliceRouteShape(
        shape,
        [nearestBoard.stopLat, nearestBoard.stopLon],
        [nearestAlight.stopLat, nearestAlight.stopLon],
      )
      const slicedCoords = this.cleanPolyline(rawSliced)
      if (slicedCoords.length < 2) {
        continue
      }

      const rideMeters = this.getPolylineLengthMeters(slicedCoords)
      if (rideMeters < 200) {
        continue
      }

      let prefBonus = 0
      if (hint) {
        const h = hint.toLowerCase()
        if (h.includes(line.toLowerCase()) || line.toLowerCase() === h) {
          prefBonus -= 2500
        }
        if (h.includes('fsega') || h.includes('iulius')) {
          if (line === '24B') prefBonus -= 3000
        }
        if (h.includes('gara')) {
          if (line === '4' || line === '35') prefBonus -= 3000
        }
        if (h.includes('zorilor')) {
          if (line === '35') prefBonus -= 3000
        }
        if (h.includes('bucium') || h.includes('manastur') || h.includes('snagov')) {
          if (line === '25') prefBonus -= 3000
        }
      }

      const walkToStopDist = Math.round(minBoardDist)
      const walkToDestDist = Math.round(minAlightDist)
      const walkToStopMins = Math.max(1, Math.ceil((walkToStopDist * 1.3) / 75))
      const walkToDestMins = Math.max(1, Math.ceil((walkToDestDist * 1.3) / 75))
      const rideMins = Math.max(1, Math.ceil(rideMeters / 300))
      const waitMins = 3

      const option: BuildingRouteOption = {
        routeId: line === '24B' ? 13 : line === '25' ? 14 : line === '4' ? 36 : 29,
        routeShortName: line,
        routeLongName: shape.routeLongName,
        routeType: shape.type === 'trolleybus' ? 11 : 3,
        directionId: 0,
        headsign: `Spre ${nearestAlight.stopName}`,
        boardStop: {
          stopId: nearestBoard.stopId,
          stopName: nearestBoard.stopName,
          latitude: nearestBoard.stopLat,
          longitude: nearestBoard.stopLon,
          walkMeters: walkToStopDist,
        },
        alightStop: {
          stopId: nearestAlight.stopId,
          stopName: nearestAlight.stopName,
          latitude: nearestAlight.stopLat,
          longitude: nearestAlight.stopLon,
          walkMeters: walkToDestDist,
        },
        walkToStopMinutes: walkToStopMins,
        busArrivesInMinutes: waitMins,
        rideMinutes: rideMins,
        walkToBuildingMinutes: walkToDestMins,
        totalMinutes: walkToStopMins + waitMins + rideMins + walkToDestMins,
        liveEstimate: false,
        vehicleLabel: null,
        path: slicedCoords.map((c) => ({ latitude: c[0], longitude: c[1] })),
      }

      candidates.push({
        option,
        tieScore: minBoardDist + minAlightDist + prefBonus,
      })
    }

    candidates.sort((a, b) => {
      if (a.option.totalMinutes !== b.option.totalMinutes) {
        return a.option.totalMinutes - b.option.totalMinutes
      }
      return a.tieScore - b.tieScore
    })

    return candidates.slice(0, maxOptions).map((c) => c.option)
  }

  /**
   * Gaseste cea mai buna ruta de autobuz strict de la statia de urcare pana la statia de coborare.
   */
  findTransitRoute(
    fromLat: number,
    fromLon: number,
    destLat: number,
    destLon: number,
    hint?: string,
  ): BuildingRouteOption | null {
    return this.findTransitRoutes(fromLat, fromLon, destLat, destLon, hint, 1)[0] ?? null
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
   * Scurteaza forma geometrica a liniei pe directia corecta de mers (outbound sau inbound).
   */
  sliceRouteShape(
    shape: RouteShape,
    pointA: [number, number],
    pointB: [number, number],
  ): [number, number][] {
    const outbound = shape.coordinatesOutbound || shape.coordinates
    const inbound = shape.coordinatesInbound

    if (!inbound || inbound.length === 0) {
      return this.sliceShapeBetweenPoints(outbound, pointA, pointB)
    }

    const outA = this.findNearestIndex(outbound, pointA)
    const outB = this.findNearestIndex(outbound, pointB)
    const inA = this.findNearestIndex(inbound, pointA)
    const inB = this.findNearestIndex(inbound, pointB)

    if (outA < outB && inA >= inB) {
      return outbound.slice(outA, outB + 1)
    }

    if (inA < inB && outA >= outB) {
      return inbound.slice(inA, inB + 1)
    }

    if (outA < outB && inA < inB) {
      const distOut =
        this.getDistanceMeters(pointA[0], pointA[1], outbound[outA]![0], outbound[outA]![1]) +
        this.getDistanceMeters(pointB[0], pointB[1], outbound[outB]![0], outbound[outB]![1])
      const distIn =
        this.getDistanceMeters(pointA[0], pointA[1], inbound[inA]![0], inbound[inA]![1]) +
        this.getDistanceMeters(pointB[0], pointB[1], inbound[inB]![0], inbound[inB]![1])
      return distOut <= distIn ? outbound.slice(outA, outB + 1) : inbound.slice(inA, inB + 1)
    }

    return this.sliceShapeBetweenPoints(outbound, pointA, pointB)
  }

  findNearestIndex(coords: [number, number][], pt: [number, number]): number {
    let bestIdx = 0
    let bestDist = Infinity
    for (let i = 0; i < coords.length; i++) {
      const c = coords[i]
      if (!c) continue
      const dist = this.getDistanceMeters(pt[0], pt[1], c[0], c[1])
      if (dist < bestDist) {
        bestDist = dist
        bestIdx = i
      }
    }
    return bestIdx
  }

  /**
   * Extrage segmentul de coordonate de pe traseul liniei intre statia de urcare si coborare
   */
  sliceShapeBetweenPoints(
    coordinates: [number, number][],
    pointA: [number, number],
    pointB: [number, number],
  ): [number, number][] {
    if (!coordinates || coordinates.length === 0) {
      return []
    }

    let bestIdxA = 0
    let bestDistA = Infinity
    let bestIdxB = 0
    let bestDistB = Infinity

    for (let i = 0; i < coordinates.length; i++) {
      const coord = coordinates[i]
      if (!coord) continue
      const distA = this.getDistanceMeters(pointA[0], pointA[1], coord[0], coord[1])
      if (distA < bestDistA) {
        bestDistA = distA
        bestIdxA = i
      }

      const distB = this.getDistanceMeters(pointB[0], pointB[1], coord[0], coord[1])
      if (distB < bestDistB) {
        bestDistB = distB
        bestIdxB = i
      }
    }

    if (bestIdxA < bestIdxB) {
      return coordinates.slice(bestIdxA, bestIdxB + 1)
    } else if (bestIdxA > bestIdxB) {
      return coordinates.slice(bestIdxB, bestIdxA + 1).reverse()
    } else {
      if (bestIdxA < coordinates.length - 1) {
        return coordinates.slice(bestIdxA, bestIdxA + 2)
      } else if (bestIdxA > 0) {
        return coordinates.slice(bestIdxA - 1, bestIdxA + 1)
      }
      return [coordinates[bestIdxA]!]
    }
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
    const dist = this.getDistanceMeters(fromLat, fromLon, toLat, toLon)
    if (dist < 25) {
      return [
        [fromLat, fromLon],
        [toLat, toLon],
      ]
    }

    const cacheKey = `${profile}:${fromLat.toFixed(4)},${fromLon.toFixed(4)}->${toLat.toFixed(4)},${toLon.toFixed(4)}`
    const cached = this.osrmCache.get(cacheKey)
    if (cached) {
      return cached
    }

    const url =
      `https://router.project-osrm.org/route/v1/${profile}/` +
      `${fromLon},${fromLat};${toLon},${toLat}` +
      `?overview=full&geometries=geojson`

    const timeout = new Promise<null>((resolve) => setTimeout(() => resolve(null), 2000))
    try {
      const result = await Promise.race([fetch(url), timeout])
      if (!result || !(result instanceof Response) || !result.ok) {
        return []
      }
      const data = await result.json()
      const coords: [number, number][] = data?.routes?.[0]?.geometry?.coordinates
      if (!coords || coords.length < 2) {
        return []
      }
      const path = this.cleanPolyline(
        coords.map(([lon, lat]: [number, number]) => [lat, lon] as [number, number]),
      )
      if (path.length >= 2) {
        this.osrmCache.set(cacheKey, path)
      }
      return path
    } catch {
      return []
    }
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
