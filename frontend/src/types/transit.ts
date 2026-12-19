export interface TransitStop {
  stopId: number
  stopName: string
  stopDesc?: string | null
  stopLat: number
  stopLon: number
  locationType?: number
  stopCode?: string
  lines?: string[]
}

export interface TransitRoute {
  routeId: number
  agencyId?: number
  routeShortName: string
  routeLongName: string
  routeColor: string
  routeType: number // 0: tram, 3: bus, 11: trolleybus
  routeDesc?: string
}

export interface TransitVehicle {
  id: string
  label: string
  latitude: number
  longitude: number
  timestamp?: string
  vehicleType?: number
  bikeAccessible?: string
  wheelchairAccessible?: string
  speed?: number
  routeId?: number
  tripId?: string
  lineName?: string
  destination?: string
}

export interface BackendRouteShape {
  directionId: number
  points: [number, number][]
}

export interface BackendRouteStops {
  stopIds: number[]
}

export interface RouteShape {
  routeShortName: string
  routeLongName: string
  color: string
  type: 'bus' | 'trolleybus' | 'tram'
  coordinates: [number, number][]
  stopIds: number[]
  coordinatesOutbound?: [number, number][]
  coordinatesInbound?: [number, number][]
}

export interface UbbBuilding {
  id: number
  code: string
  name: string
  address?: string | null
  latitude: number
  longitude: number
}

export interface UserLocation {
  latitude: number
  longitude: number
  accuracy?: number
  isSimulated?: boolean
}

export interface DestinationItem {
  id: string
  type: 'building' | 'stop' | 'line' | 'poi' | 'spot'
  title: string
  subtitle: string
  latitude: number
  longitude: number
  buildingId?: number
  stopId?: number
  routeId?: number
  lineName?: string
  address?: string
  poiCategory?: string
  spotId?: string
}

export interface RouteStopRef {
  stopId?: number
  stopName: string
  latitude: number
  longitude: number
  walkMeters: number
}

export interface BuildingRouteOption {
  routeId: number
  routeShortName: string
  routeLongName: string
  routeType?: number
  directionId?: number
  headsign?: string
  boardStop: RouteStopRef
  alightStop: RouteStopRef
  walkToStopMinutes: number
  busArrivesInMinutes: number
  rideMinutes: number
  walkToBuildingMinutes: number
  totalMinutes: number
  liveEstimate: boolean
  vehicleLabel?: string | null
  path: { latitude: number; longitude: number }[]
}

export interface BuildingRouteResult {
  building: UbbBuilding
  origin: { latitude: number; longitude: number }
  directDistanceMeters: number
  walkOnlyMinutes: number
  options: BuildingRouteOption[]
}

export interface TransitRouteResult {
  origin: { latitude: number; longitude: number }
  destination: { latitude: number; longitude: number }
  directDistanceMeters: number
  walkOnlyMinutes: number
  options: BuildingRouteOption[]
}

export interface OsrmRouteDetails {
  path: [number, number][]
  distanceMeters: number
  durationSeconds: number
}

export interface RenderedRouteData {
  mode: 'transit' | 'walk'
  lineName?: string
  lineColor?: string
  routeType?: number
  vehicleLabel?: string | null
  boardStop?: RouteStopRef
  alightStop?: RouteStopRef
  walkToStopPath: [number, number][]
  transitPath: [number, number][]
  walkToDestinationPath: [number, number][]
  walkOnlyPath?: [number, number][]
}

export interface AlternativeRouteOverlay {
  index: number
  lineName: string
  totalMinutes: number
  path: [number, number][]
}



