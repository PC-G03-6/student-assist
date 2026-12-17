import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { SCHEDULE_ORIGINS, type OriginKey } from '../constants/uiOptions'
import { scheduleService } from '../services/scheduleService'
import { transitService } from '../services/transitService'
import type { FacultyPoi } from '../types/community'
import type {
  ClassEvent,
  CustomClassEvent,
  CustomEventSlotRequest,
  EventType,
  Frequency,
  GroupDto,
  ScheduleEventDto,
  ScheduleResponseDto,
  ScraperSyncResult,
  SpecializationDto,
} from '../types/schedule'
import type { BuildingRouteResult, UbbBuilding } from '../types/transit'
import {
  detectScheduleConflicts,
  findConflictsForCandidate,
  parseTimeRangeMinutes,
  type ScheduleConflict,
} from '../utils/scheduleConflicts'
import { useAuthStore } from './authStore'

export { SCHEDULE_ORIGINS, type OriginKey }

const STORAGE_KEY = 'student-assist:schedule:v3'
const LEGACY_V2_STORAGE_KEY = 'student-assist:schedule:v2'
const WEEKDAYS = ['Luni', 'Marti', 'Miercuri', 'Joi', 'Vineri'] as const

const DAY_INDEX_FALLBACK: Record<string, number> = {
  luni: 1,
  marti: 2,
  miercuri: 3,
  joi: 4,
  vineri: 5,
  sambata: 6,
  duminica: 7,
}

export type ClockMode = 'demo' | 'auto'

export interface NextClassRecommendation {
  classEvent: CustomClassEvent
  dayLabel: string
  isToday: boolean
  buildingPoi: FacultyPoi | null
  originLabel: string
  recommendedLine: string | null
  walkOnly: boolean
  estimatedTransitMinutes: number
  bufferMinutes: number
  leaveAtTime: string
  minutesUntilStart: number
  minutesUntilDeparture: number
  urgency: 'now' | 'soon' | 'later'
  referenceClockLabel: string
  isLiveEstimate: boolean
  hasRouteEstimate: boolean
}

export interface AddCustomClassResult {
  ok: boolean
  error: string
  conflicts: ScheduleConflict[]
}

interface PersistedScheduleState {
  isConfigured: boolean
  selectedSpecializationId: string
  selectedGroupId: string
  selectedSubgroup: string
  selectedEventIds: string[]
  customClasses: CustomClassEvent[]
  originKey: OriginKey
  clockMode: ClockMode
}

function normalizeAscii(value: string | null | undefined): string {
  if (!value) return ''
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

function parseStartMinutes(timeRange: string): number {
  const startPart = timeRange.split('-')[0]?.trim() ?? '08:00'
  const [hhStr, mmStr] = startPart.split(':')
  const hh = Number(hhStr)
  const mm = Number(mmStr)
  if (!Number.isFinite(hh) || !Number.isFinite(mm)) return 8 * 60
  return hh * 60 + mm
}

function formatMinutesToClock(totalMinutes: number): string {
  const wrapped = ((totalMinutes % (24 * 60)) + 24 * 60) % (24 * 60)
  const hh = Math.floor(wrapped / 60)
  const mm = wrapped % 60
  return `${String(hh).padStart(2, '0')}:${String(mm).padStart(2, '0')}`
}

function mapEventType(rawType: string): EventType {
  const normalized = normalizeAscii(rawType)
  if (normalized.includes('seminar')) return 'seminar'
  if (normalized.includes('lab')) return 'lab'
  return 'course'
}

function mapFrequency(rawFreq: string): Frequency {
  if (rawFreq === 'week1' || rawFreq === 'week2') return rawFreq
  return 'all'
}

export function mapEventDtoToClassEvent(dto: ScheduleEventDto): ClassEvent {
  return {
    id: dto.id,
    subjectId: dto.subject.id,
    day: dto.day,
    dayIndex: dto.dayIndex,
    time: `${dto.startTime} - ${dto.endTime}`,
    type: mapEventType(dto.type),
    typeLabel: dto.type,
    subject: dto.subject.name,
    room: dto.room.name,
    building: dto.room.buildingName,
    roomAddress: dto.room.address,
    teacher: dto.teacher.name,
    frequency: mapFrequency(dto.frequency),
    frequencyLabel: dto.frequencyLabel,
    subgroup: dto.subgroup,
    formation: dto.formation,
  }
}

function toCustomSlotRequest(c: CustomClassEvent): CustomEventSlotRequest {
  const parts = c.time.split('-').map((p) => p.trim())
  return {
    id: c.id,
    subjectName: c.subject,
    type: c.typeLabel || c.type,
    day: c.day,
    startTime: parts[0] || '08:00',
    endTime: parts[1] || '10:00',
    frequency: c.frequency,
  }
}

function shortenBuildingName(name: string): string {
  return name
    .replace(/^Cladirea\s+/i, '')
    .replace(/^Facultatea\s+de\s+/i, '')
    .replace(/^Facultatea\s+/i, '')
    .trim()
}

function buildingToPoi(building: UbbBuilding, classCount?: number): FacultyPoi {
  return {
    id: `poi-bld-${building.id}`,
    category: 'building',
    categoryLabel: 'Cladire cursuri',
    name: building.name,
    shortName: shortenBuildingName(building.name) || building.code,
    address: building.address || 'Cluj-Napoca',
    latitude: building.latitude,
    longitude: building.longitude,
    buildingCode: building.code,
    buildingId: building.id,
    hours: '07:30 - 21:00',
    description: building.address || building.name,
    classCount,
  }
}

function loadPersistedState(): Partial<PersistedScheduleState> {
  try {
    const rawV3 = localStorage.getItem(STORAGE_KEY)
    if (rawV3) {
      const parsed = JSON.parse(rawV3) as Partial<PersistedScheduleState>
      if (Array.isArray(parsed.customClasses)) {
        parsed.customClasses = parsed.customClasses.map((c) => ({
          ...c,
          id: String(c.id),
          isCustom: true,
        }))
      }
      if (Array.isArray(parsed.selectedEventIds)) {
        parsed.selectedEventIds = parsed.selectedEventIds.map((id) => String(id))
      }
      return parsed
    }

    // Migrare din v2: pastram preferintele de origine, ceas si ore custom,
    // dar lasam isConfigured=false pentru ca utilizatorul sa parcurga onboarding-ul.
    const rawV2 = localStorage.getItem(LEGACY_V2_STORAGE_KEY)
    if (!rawV2) return {}
    const parsedV2 = JSON.parse(rawV2) as Partial<PersistedScheduleState>
    return {
      isConfigured: false,
      selectedSpecializationId: parsedV2.selectedSpecializationId ?? '',
      selectedGroupId: parsedV2.selectedGroupId ?? '',
      selectedSubgroup: parsedV2.selectedSubgroup ?? '',
      selectedEventIds: [],
      customClasses: Array.isArray(parsedV2.customClasses)
        ? parsedV2.customClasses.map((c) => ({ ...c, id: String(c.id), isCustom: true }))
        : [],
      originKey: parsedV2.originKey,
      clockMode: parsedV2.clockMode,
    }
  } catch {
    return {}
  }
}

export const useScheduleStore = defineStore('schedule', () => {
  const initial = loadPersistedState()

  const specializations = ref<SpecializationDto[]>([])
  const groups = ref<GroupDto[]>([])
  const buildings = ref<UbbBuilding[]>([])
  const activeSchedule = ref<ScheduleResponseDto | null>(null)

  const isConfigured = ref<boolean>(Boolean(initial.isConfigured))
  const selectedSpecializationId = ref<string>(initial.selectedSpecializationId ?? '')
  const selectedGroupId = ref<string>(initial.selectedGroupId ?? '')
  const selectedSubgroup = ref<string>(initial.selectedSubgroup ?? '')
  const selectedEventIds = ref<string[]>(
    Array.isArray(initial.selectedEventIds) ? initial.selectedEventIds : [],
  )

  const customClasses = ref<CustomClassEvent[]>(
    Array.isArray(initial.customClasses) ? initial.customClasses : [],
  )
  const originKey = ref<OriginKey>(
    initial.originKey && initial.originKey in SCHEDULE_ORIGINS ? initial.originKey : 'hasdeu',
  )
  const clockMode = ref<ClockMode>(initial.clockMode === 'demo' ? 'demo' : 'auto')

  const isLoading = ref(false)
  const isLoaded = ref(false)
  const isSyncing = ref(false)
  const error = ref<string | null>(null)

  const nextClassRoute = ref<BuildingRouteResult | null>(null)
  const isLoadingNextRoute = ref(false)

  let catalogPromise: Promise<void> | null = null
  let scheduleRequestId = 0
  let nextRouteRequestId = 0

  watch(
    [
      isConfigured,
      selectedSpecializationId,
      selectedGroupId,
      selectedSubgroup,
      selectedEventIds,
      customClasses,
      originKey,
      clockMode,
    ],
    () => {
      try {
        const payload: PersistedScheduleState = {
          isConfigured: isConfigured.value,
          selectedSpecializationId: selectedSpecializationId.value,
          selectedGroupId: selectedGroupId.value,
          selectedSubgroup: selectedSubgroup.value,
          selectedEventIds: selectedEventIds.value,
          customClasses: customClasses.value,
          originKey: originKey.value,
          clockMode: clockMode.value,
        }
        localStorage.setItem(STORAGE_KEY, JSON.stringify(payload))
      } catch {
        // Ignoram erorile de stocare (ex: private mode)
      }
    },
    { deep: true },
  )

  const currentSpecialization = computed<SpecializationDto | null>(
    () =>
      activeSchedule.value?.specialization ??
      specializations.value.find((s) => s.id === selectedSpecializationId.value) ??
      null,
  )

  const currentGroup = computed<GroupDto | null>(
    () =>
      activeSchedule.value?.group ??
      groups.value.find((g) => g.id === selectedGroupId.value) ??
      null,
  )

  const groupsForSelectedSpecialization = computed<GroupDto[]>(() => {
    if (!selectedSpecializationId.value) return groups.value
    const filtered = groups.value.filter(
      (g) => g.specializationId === selectedSpecializationId.value,
    )
    return filtered.length > 0 ? filtered : groups.value
  })

  const availableSubgroups = computed<string[]>(
    () => currentGroup.value?.subgroups ?? [],
  )

  const selectedOfficialClasses = computed<CustomClassEvent[]>(() => {
    if (!isConfigured.value || !activeSchedule.value) return []
    const allowedIds = new Set(selectedEventIds.value)
    return activeSchedule.value.events
      .filter((e) => allowedIds.has(e.id))
      .map((e) => ({
        ...mapEventDtoToClassEvent(e),
        isCustom: false,
      }))
  })

  const allClasses = computed<CustomClassEvent[]>(() => {
    const merged = [...selectedOfficialClasses.value, ...customClasses.value]
    return merged.sort((a, b) => {
      const dayA = a.dayIndex ?? DAY_INDEX_FALLBACK[normalizeAscii(a.day)] ?? 99
      const dayB = b.dayIndex ?? DAY_INDEX_FALLBACK[normalizeAscii(b.day)] ?? 99
      if (dayA !== dayB) return dayA - dayB
      return parseStartMinutes(a.time) - parseStartMinutes(b.time)
    })
  })

  const activeConflicts = computed<ScheduleConflict[]>(() =>
    detectScheduleConflicts(allClasses.value),
  )

  const hasConflicts = computed<boolean>(() => activeConflicts.value.length > 0)

  function matchBuilding(buildingNameOrCode: string, address?: string): UbbBuilding | null {
    if (buildings.value.length === 0) return null
    const normName = normalizeAscii(buildingNameOrCode)
    const normAddr = normalizeAscii(address)
    if (!normName && !normAddr) return null

    const direct = buildings.value.find(
      (b) =>
        normalizeAscii(b.code) === normName ||
        normalizeAscii(b.name) === normName ||
        shortenBuildingName(b.name).toLowerCase() === normName,
    )
    if (direct) return direct

    const combined = `${normName} ${normAddr}`
    let targetCode: string | null = null
    if (
      combined.includes('centrala') ||
      combined.includes('kogalniceanu') ||
      combined.includes('fizica')
    ) {
      targetCode = 'CENTRAL'
    } else if (
      combined.includes('cantemir') ||
      combined.includes('mihali, nr. 56') ||
      combined.includes('mihali 56')
    ) {
      targetCode = 'DIMITRIE_CANTEMIR'
    } else if (combined.includes('fsega') || combined.includes('teodor mihali')) {
      targetCode = 'FSEGA'
    } else if (combined.includes('mathematica') || combined.includes('ploiesti')) {
      targetCode = 'MATHEMATICA'
    } else if (combined.includes('avram iancu')) {
      targetCode = 'AVRAM_IANCU'
    } else if (combined.includes('drept') || combined.includes('mosoiu')) {
      targetCode = 'DREPT'
    }

    if (targetCode) {
      return buildings.value.find((b) => b.code === targetCode) ?? null
    }
    return null
  }

  const facultyPois = computed<FacultyPoi[]>(() => {
    const classCounts = new Map<number, number>()
    for (const c of allClasses.value) {
      const matched = matchBuilding(c.building, c.roomAddress)
      if (matched) {
        classCounts.set(matched.id, (classCounts.get(matched.id) ?? 0) + 1)
      }
    }

    return buildings.value.map((b) => buildingToPoi(b, classCounts.get(b.id) ?? 0))
  })

  const nextClassCandidate = computed(() => {
    if (!isConfigured.value) return null
    const classes = allClasses.value
    if (classes.length === 0) return null

    let currentDayIndex = 1 // Marti
    let currentMinutes = 11 * 60 + 15
    let referenceClockLabel = 'Demo: Marti 11:15'

    if (clockMode.value === 'auto') {
      const now = new Date()
      const jsDay = now.getDay() // 0 Dum .. 6 Sam
      currentMinutes = now.getHours() * 60 + now.getMinutes()
      if (jsDay >= 1 && jsDay <= 5) {
        currentDayIndex = jsDay - 1
      } else {
        currentDayIndex = 0
        currentMinutes = 7 * 60 + 30
      }
      const dayName = WEEKDAYS[currentDayIndex] ?? 'Luni'
      referenceClockLabel = `Acum: ${dayName} ${formatMinutesToClock(currentMinutes)}`
    }

    let chosenEvent: CustomClassEvent | null = null
    let isToday = false
    let dayOffset = 0

    for (let offset = 0; offset < 5; offset++) {
      const idx = (currentDayIndex + offset) % 5
      const dayName = WEEKDAYS[idx]!
      const dayClasses = classes.filter((c) => normalizeAscii(c.day) === normalizeAscii(dayName))
      const candidate =
        offset === 0
          ? dayClasses.find((c) => parseStartMinutes(c.time) > currentMinutes)
          : dayClasses[0]
      if (candidate) {
        chosenEvent = candidate
        isToday = offset === 0
        dayOffset = offset
        break
      }
    }

    if (!chosenEvent) return null

    const matchedBuilding = matchBuilding(chosenEvent.building, chosenEvent.roomAddress)
    return {
      chosenEvent,
      isToday,
      dayOffset,
      currentMinutes,
      referenceClockLabel,
      matchedBuilding,
    }
  })

  watch(
    [nextClassCandidate, originKey],
    async ([candidate, originId]) => {
      const reqId = ++nextRouteRequestId
      const building = candidate?.matchedBuilding
      if (!building) {
        nextClassRoute.value = null
        isLoadingNextRoute.value = false
        return
      }

      const origin = SCHEDULE_ORIGINS[originId]
      isLoadingNextRoute.value = true
      try {
        const result = await transitService.getRouteToBuilding(
          building.id,
          origin.latitude,
          origin.longitude,
        )
        if (reqId === nextRouteRequestId) {
          nextClassRoute.value = result
        }
      } catch {
        if (reqId === nextRouteRequestId) {
          nextClassRoute.value = null
        }
      } finally {
        if (reqId === nextRouteRequestId) {
          isLoadingNextRoute.value = false
        }
      }
    },
    { immediate: true },
  )

  const nextClassRecommendation = computed<NextClassRecommendation | null>(() => {
    const candidate = nextClassCandidate.value
    if (!candidate) return null

    const {
      chosenEvent,
      isToday,
      dayOffset,
      currentMinutes,
      referenceClockLabel,
      matchedBuilding,
    } = candidate
    const origin = SCHEDULE_ORIGINS[originKey.value]
    const bufferMinutes = 9

    const buildingPoi = matchedBuilding ? buildingToPoi(matchedBuilding) : null
    const route =
      nextClassRoute.value &&
      matchedBuilding &&
      nextClassRoute.value.building.id === matchedBuilding.id
        ? nextClassRoute.value
        : null

    let estimatedTransitMinutes = 15
    let recommendedLine: string | null = null
    let walkOnly = true
    let isLiveEstimate = false
    let hasRouteEstimate = false

    if (route) {
      hasRouteEstimate = true
      const bestOption = route.options[0]
      if (bestOption) {
        walkOnly = false
        recommendedLine = bestOption.routeShortName
        estimatedTransitMinutes = bestOption.totalMinutes
        isLiveEstimate = Boolean(bestOption.liveEstimate)
      } else {
        walkOnly = true
        recommendedLine = null
        estimatedTransitMinutes = route.walkOnlyMinutes
      }
    } else if (matchedBuilding) {
      const directDist = transitService.getDistanceMeters(
        origin.latitude,
        origin.longitude,
        matchedBuilding.latitude,
        matchedBuilding.longitude,
      )
      walkOnly = true
      recommendedLine = null
      estimatedTransitMinutes = Math.max(3, Math.ceil((directDist * 1.3) / 75))
    }

    const startMinutes = parseStartMinutes(chosenEvent.time)
    const leaveAtMinutes = startMinutes - estimatedTransitMinutes - bufferMinutes
    const minutesUntilStart = dayOffset * 24 * 60 + (startMinutes - currentMinutes)
    const minutesUntilDeparture = dayOffset * 24 * 60 + (leaveAtMinutes - currentMinutes)

    let urgency: 'now' | 'soon' | 'later' = 'later'
    if (isToday && minutesUntilDeparture <= 15) {
      urgency = 'now'
    } else if (isToday && minutesUntilDeparture <= 60) {
      urgency = 'soon'
    }

    return {
      classEvent: chosenEvent,
      dayLabel: chosenEvent.day,
      isToday,
      buildingPoi,
      originLabel: origin.label,
      recommendedLine,
      walkOnly,
      estimatedTransitMinutes,
      bufferMinutes,
      leaveAtTime: formatMinutesToClock(leaveAtMinutes),
      minutesUntilStart,
      minutesUntilDeparture,
      urgency,
      referenceClockLabel,
      isLiveEstimate,
      hasRouteEstimate,
    }
  })

  async function loadCandidateSchedule(
    groupId: string,
    subgroup?: string,
  ): Promise<ScheduleResponseDto> {
    return scheduleService.getSchedule({
      group: groupId,
      subgroup: subgroup || undefined,
    })
  }

  async function fetchScheduleForCurrentGroup(): Promise<void> {
    if (!selectedGroupId.value) {
      activeSchedule.value = null
      return
    }
    const reqId = ++scheduleRequestId
    isLoading.value = true
    error.value = null
    try {
      const response = await scheduleService.getSchedule({
        group: selectedGroupId.value,
        subgroup: selectedSubgroup.value || undefined,
      })
      if (reqId !== scheduleRequestId) return
      activeSchedule.value = response
      selectedSpecializationId.value = response.specialization.id
      selectedGroupId.value = response.group.id
      if (
        selectedSubgroup.value &&
        !response.group.subgroups.includes(selectedSubgroup.value)
      ) {
        selectedSubgroup.value = ''
      }

      if (isConfigured.value && selectedEventIds.value.length > 0) {
        const validIds = new Set(response.events.map((e) => e.id))
        const pruned = selectedEventIds.value.filter((id) => validIds.has(id))
        if (pruned.length !== selectedEventIds.value.length) {
          selectedEventIds.value = pruned
        }
      }
    } catch (err) {
      if (reqId === scheduleRequestId) {
        error.value =
          err instanceof Error ? err.message : 'Nu s-a putut incarca orarul grupei.'
      }
    } finally {
      if (reqId === scheduleRequestId) {
        isLoading.value = false
      }
    }
  }

  async function syncPersonalScheduleFromBackend(): Promise<void> {
    if (!useAuthStore().isAuthenticated) return
    try {
      const personal = await scheduleService.getPersonalSchedule()
      if (personal.configured && personal.group && personal.specialization) {
        selectedSpecializationId.value = personal.specialization.id
        selectedGroupId.value = personal.group.id
        selectedSubgroup.value = personal.subgroup ?? ''
        selectedEventIds.value = personal.selectedEventIds
        isConfigured.value = true
        await fetchScheduleForCurrentGroup()
      }
    } catch {
      // Daca serverul nu raspunde temporar, pastram starea locala
    }
  }

  async function fetchCatalog(force = false): Promise<void> {
    if (isLoaded.value && !force) return
    if (catalogPromise && !force) return catalogPromise

    catalogPromise = (async () => {
      isLoading.value = true
      error.value = null
      try {
        const [fetchedSpecs, fetchedGroups, fetchedBuildings] = await Promise.all([
          scheduleService.getSpecializations(),
          scheduleService.getGroups(),
          transitService.getBuildings().catch(() => [] as UbbBuilding[]),
        ])

        specializations.value = fetchedSpecs
        groups.value = fetchedGroups
        if (fetchedBuildings.length > 0) {
          buildings.value = fetchedBuildings
        }

        if (useAuthStore().isAuthenticated) {
          await syncPersonalScheduleFromBackend()
        }

        if (isConfigured.value && selectedGroupId.value) {
          const exists = fetchedGroups.some((g) => g.id === selectedGroupId.value)
          if (exists) {
            await fetchScheduleForCurrentGroup()
          } else {
            isConfigured.value = false
            selectedEventIds.value = []
            activeSchedule.value = null
          }
        }

        isLoaded.value = true
      } catch (err) {
        error.value =
          err instanceof Error ? err.message : 'Nu s-au putut incarca datele orarului.'
      } finally {
        isLoading.value = false
        catalogPromise = null
      }
    })()

    return catalogPromise
  }

  async function ensureLoaded(): Promise<void> {
    if (!isLoaded.value) {
      await fetchCatalog(false)
    }
  }

  async function saveScheduleSelection(input: {
    specializationId: string
    groupId: string
    subgroup: string
    selectedEventIds: string[]
    candidateSchedule?: ScheduleResponseDto
  }): Promise<void> {
    const cleanIds = Array.from(
      new Set(input.selectedEventIds.map((id) => id.trim()).filter(Boolean)),
    )
    if (cleanIds.length === 0) {
      throw new Error('Selecteaza cel putin o activitate din orar.')
    }

    const scheduleData =
      input.candidateSchedule ??
      (await loadCandidateSchedule(input.groupId, input.subgroup || undefined))

    const allowedSet = new Set(cleanIds)
    const selectedOfficial = scheduleData.events
      .filter((e) => allowedSet.has(e.id))
      .map(mapEventDtoToClassEvent)

    if (selectedOfficial.length === 0) {
      throw new Error('Activitatile selectate nu apartin grupei alese.')
    }

    const localConflicts = detectScheduleConflicts([
      ...selectedOfficial,
      ...customClasses.value,
    ])
    if (localConflicts.length > 0) {
      const first = localConflicts[0]!.message
      throw new Error(
        localConflicts.length === 1
          ? first
          : `${first} (+${localConflicts.length - 1} alte suprapuneri)`,
      )
    }

    const validation = await scheduleService.validateSchedule({
      groupId: scheduleData.group.id,
      subgroup: input.subgroup || null,
      selectedEventIds: cleanIds,
      customEvents: customClasses.value.map(toCustomSlotRequest),
    })

    if (!validation.valid) {
      const firstMsg =
        validation.conflicts[0]?.message || 'Orarul selectat contine suprapuneri de timp.'
      throw new Error(firstMsg)
    }

    if (useAuthStore().isAuthenticated) {
      await scheduleService.savePersonalSchedule({
        groupId: scheduleData.group.id,
        subgroup: input.subgroup || null,
        selectedEventIds: cleanIds,
      })
    }

    selectedSpecializationId.value = scheduleData.specialization.id || input.specializationId
    selectedGroupId.value = scheduleData.group.id
    selectedSubgroup.value = input.subgroup
    selectedEventIds.value = cleanIds
    activeSchedule.value = scheduleData
    isConfigured.value = true
  }

  async function preselectGroupForOnboarding(groupId: string): Promise<void> {
    const trimmed = groupId.trim()
    if (!trimmed) return
    await ensureLoaded()
    const grp = groups.value.find((g) => g.id.toLowerCase() === trimmed.toLowerCase())
    if (!grp) return
    if (!isConfigured.value) {
      selectedGroupId.value = grp.id
      selectedSpecializationId.value = grp.specializationId
    }
  }

  async function syncOfficialSchedule(
    specializationIds?: string[],
  ): Promise<ScraperSyncResult> {
    isSyncing.value = true
    error.value = null
    try {
      const result = await scheduleService.syncSchedule(specializationIds)
      await fetchCatalog(true)
      return result
    } finally {
      isSyncing.value = false
    }
  }

  function addCustomClass(
    input: Omit<CustomClassEvent, 'id' | 'isCustom'>,
  ): AddCustomClassResult {
    const range = parseTimeRangeMinutes(input.time)
    if (!range) {
      return {
        ok: false,
        error: 'Ora de final trebuie sa fie dupa ora de start.',
        conflicts: [],
      }
    }

    const nextId = `custom-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
    const candidate: CustomClassEvent = {
      ...input,
      id: nextId,
      dayIndex: DAY_INDEX_FALLBACK[normalizeAscii(input.day)] ?? 1,
      isCustom: true,
    }

    const conflicts = findConflictsForCandidate(candidate, allClasses.value)
    if (conflicts.length > 0) {
      return {
        ok: false,
        error: conflicts[0]!.message,
        conflicts,
      }
    }

    customClasses.value = [...customClasses.value, candidate]
    return { ok: true, error: '', conflicts: [] }
  }

  function updateCustomClass(
    id: string,
    input: Omit<CustomClassEvent, 'id' | 'isCustom'>,
  ): AddCustomClassResult {
    const existingIndex = customClasses.value.findIndex((c) => c.id === id)
    if (existingIndex === -1) {
      return {
        ok: false,
        error: 'Ora personalizata nu mai exista.',
        conflicts: [],
      }
    }

    const range = parseTimeRangeMinutes(input.time)
    if (!range) {
      return {
        ok: false,
        error: 'Ora de final trebuie sa fie dupa ora de start.',
        conflicts: [],
      }
    }

    const updated: CustomClassEvent = {
      ...input,
      id,
      dayIndex: DAY_INDEX_FALLBACK[normalizeAscii(input.day)] ?? 1,
      isCustom: true,
    }

    const conflicts = findConflictsForCandidate(updated, allClasses.value)
    if (conflicts.length > 0) {
      return {
        ok: false,
        error: conflicts[0]!.message,
        conflicts,
      }
    }

    customClasses.value = customClasses.value.map((c) => (c.id === id ? updated : c))
    return { ok: true, error: '', conflicts: [] }
  }

  function removeCustomClass(id: string) {
    customClasses.value = customClasses.value.filter((c) => c.id !== id)
  }

  async function resetPersonalSchedule(): Promise<void> {
    isConfigured.value = false
    selectedEventIds.value = []
    activeSchedule.value = null
    if (useAuthStore().isAuthenticated) {
      await scheduleService.deletePersonalSchedule().catch(() => {})
    }
  }

  function setOriginKey(key: OriginKey) {
    originKey.value = key
  }

  function setClockMode(mode: ClockMode) {
    clockMode.value = mode
  }

  return {
    specializations,
    groups,
    buildings,
    activeSchedule,
    isConfigured,
    selectedSpecializationId,
    selectedGroupId,
    selectedSubgroup,
    selectedEventIds,
    customClasses,
    originKey,
    clockMode,
    isLoading,
    isLoaded,
    isSyncing,
    error,
    isLoadingNextRoute,
    currentSpecialization,
    currentGroup,
    groupsForSelectedSpecialization,
    availableSubgroups,
    selectedOfficialClasses,
    allClasses,
    activeConflicts,
    hasConflicts,
    facultyPois,
    nextClassRecommendation,
    matchBuilding,
    ensureLoaded,
    fetchCatalog,
    fetchScheduleForCurrentGroup,
    loadCandidateSchedule,
    saveScheduleSelection,
    syncPersonalScheduleFromBackend,
    preselectGroupForOnboarding,
    syncOfficialSchedule,
    addCustomClass,
    updateCustomClass,
    removeCustomClass,
    resetPersonalSchedule,
    setOriginKey,
    setClockMode,
  }
})
