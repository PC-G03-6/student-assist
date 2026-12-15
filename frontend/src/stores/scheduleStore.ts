import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import type {
  CustomClassEvent,
  FacultyGroup,
  FacultyId,
  FacultyInfo,
  FacultyPoi,
} from '../types/community'
import {
  MOCK_FACULTIES,
  MOCK_FACULTY_IMPORT_PRESET,
  MOCK_FACULTY_POIS,
} from '../data/mockAppData'
import { transitService } from '../services/transitService'

const STORAGE_KEY = 'student-assist:schedule:v1'
const WEEKDAYS = ['Luni', 'Marti', 'Miercuri', 'Joi', 'Vineri'] as const

export type OriginKey = 'hasdeu' | 'piataUnirii' | 'marasti'
export type ClockMode = 'demo' | 'auto'

export const SCHEDULE_ORIGINS: Record<
  OriginKey,
  { label: string; latitude: number; longitude: number }
> = {
  hasdeu: { label: 'Hasdeu', latitude: 46.7647, longitude: 23.5762 },
  piataUnirii: { label: 'Piata Unirii', latitude: 46.7694, longitude: 23.5899 },
  marasti: { label: 'Piata Marasti', latitude: 46.7776, longitude: 23.6113 },
}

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
}

interface PersistedScheduleState {
  selectedFacultyId: FacultyId
  selectedGroupId: string
  customClasses: CustomClassEvent[]
  originKey: OriginKey
  clockMode: ClockMode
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

function loadPersistedState(): Partial<PersistedScheduleState> {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return {}
    return JSON.parse(raw) as Partial<PersistedScheduleState>
  } catch {
    return {}
  }
}

export const useScheduleStore = defineStore('schedule', () => {
  const initial = loadPersistedState()

  const fallbackFaculty: FacultyInfo = MOCK_FACULTIES[0]!
  const validFaculty = MOCK_FACULTIES.find((f) => f.id === initial.selectedFacultyId) ?? fallbackFaculty

  const selectedFacultyId = ref<FacultyId>(validFaculty.id)
  const validGroup =
    validFaculty.groups.find((g) => g.id === initial.selectedGroupId) ?? validFaculty.groups[0]!
  const selectedGroupId = ref<string>(validGroup.id)

  const customClasses = ref<CustomClassEvent[]>(
    Array.isArray(initial.customClasses) ? initial.customClasses : [],
  )
  const originKey = ref<OriginKey>(
    initial.originKey && initial.originKey in SCHEDULE_ORIGINS ? initial.originKey : 'hasdeu',
  )
  const clockMode = ref<ClockMode>(initial.clockMode === 'auto' ? 'auto' : 'demo')

  watch(
    [selectedFacultyId, selectedGroupId, customClasses, originKey, clockMode],
    () => {
      try {
        const payload: PersistedScheduleState = {
          selectedFacultyId: selectedFacultyId.value,
          selectedGroupId: selectedGroupId.value,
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

  const currentFaculty = computed<FacultyInfo>(
    () => MOCK_FACULTIES.find((f) => f.id === selectedFacultyId.value) ?? MOCK_FACULTIES[0]!,
  )

  const currentGroup = computed<FacultyGroup>(
    () =>
      currentFaculty.value.groups.find((g) => g.id === selectedGroupId.value) ??
      currentFaculty.value.groups[0]!,
  )

  const allClasses = computed<CustomClassEvent[]>(() => {
    const base: CustomClassEvent[] = currentGroup.value.classes.map((c) => ({ ...c, isCustom: false }))
    const merged = [...base, ...customClasses.value]
    return merged.sort((a, b) => parseStartMinutes(a.time) - parseStartMinutes(b.time))
  })

  const facultyPois = computed<FacultyPoi[]>(() => {
    const classCounts = new Map<string, number>()
    for (const c of allClasses.value) {
      classCounts.set(c.building, (classCounts.get(c.building) ?? 0) + 1)
    }

    return MOCK_FACULTY_POIS.filter((poi) => poi.facultyIds.includes(selectedFacultyId.value)).map(
      (poi) => ({
        ...poi,
        classCount:
          poi.category === 'building' ? (classCounts.get(poi.name) ?? 0) : undefined,
      }),
    )
  })

  const nextClassRecommendation = computed<NextClassRecommendation | null>(() => {
    const classes = allClasses.value
    if (classes.length === 0) return null

    // In modul demo folosim Marti 11:15 (aliniaza cu docs/demo.md: LFTC 12:00 la FSEGA)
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
      const dayClasses = classes.filter((c) => c.day === dayName)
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

    const buildingPoi =
      MOCK_FACULTY_POIS.find(
        (p) =>
          p.category === 'building' &&
          (p.name.toLowerCase() === chosenEvent!.building.toLowerCase() ||
            p.buildingCode?.toLowerCase() === chosenEvent!.building.toLowerCase()),
      ) ?? null

    const origin = SCHEDULE_ORIGINS[originKey.value]
    const bufferMinutes = 9
    let estimatedTransitMinutes = 20
    let recommendedLine: string | null = '24B'
    let walkOnly = false

    if (buildingPoi) {
      const directDist = transitService.getDistanceMeters(
        origin.latitude,
        origin.longitude,
        buildingPoi.latitude,
        buildingPoi.longitude,
      )
      if (directDist < 450) {
        walkOnly = true
        recommendedLine = null
        estimatedTransitMinutes = Math.max(3, Math.ceil((directDist * 1.3) / 75))
      } else {
        const option = transitService.findTransitRoute(
          origin.latitude,
          origin.longitude,
          buildingPoi.latitude,
          buildingPoi.longitude,
          buildingPoi.name,
        )
        if (option) {
          estimatedTransitMinutes = option.totalMinutes
          recommendedLine = option.routeShortName
        } else {
          walkOnly = true
          recommendedLine = null
          estimatedTransitMinutes = Math.max(5, Math.ceil((directDist * 1.3) / 75))
        }
      }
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
    }
  })

  function setFaculty(facultyId: FacultyId) {
    const faculty = MOCK_FACULTIES.find((f) => f.id === facultyId)
    if (!faculty) return
    selectedFacultyId.value = faculty.id
    const firstGroup = faculty.groups[0]
    if (firstGroup) {
      selectedGroupId.value = firstGroup.id
    }
  }

  function setGroup(groupId: string) {
    const exists = currentFaculty.value.groups.some((g) => g.id === groupId)
    if (exists) {
      selectedGroupId.value = groupId
    }
  }

  function addCustomClass(input: Omit<CustomClassEvent, 'id' | 'isCustom'>) {
    const nextId = Date.now()
    customClasses.value = [
      ...customClasses.value,
      {
        ...input,
        id: nextId,
        isCustom: true,
      },
    ]
  }

  function removeCustomClass(id: number) {
    customClasses.value = customClasses.value.filter((c) => c.id !== id)
  }

  function importMockFacultyUpdate(): number {
    let added = 0
    for (const item of MOCK_FACULTY_IMPORT_PRESET) {
      const alreadyPresent = allClasses.value.some(
        (c) => c.subject === item.subject && c.day === item.day && c.time === item.time,
      )
      if (!alreadyPresent) {
        addCustomClass(item)
        added++
      }
    }
    return added
  }

  function setOriginKey(key: OriginKey) {
    originKey.value = key
  }

  function setClockMode(mode: ClockMode) {
    clockMode.value = mode
  }

  return {
    selectedFacultyId,
    selectedGroupId,
    customClasses,
    originKey,
    clockMode,
    currentFaculty,
    currentGroup,
    allClasses,
    facultyPois,
    nextClassRecommendation,
    setFaculty,
    setGroup,
    addCustomClass,
    removeCustomClass,
    importMockFacultyUpdate,
    setOriginKey,
    setClockMode,
  }
})
