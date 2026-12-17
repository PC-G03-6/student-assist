import type { Frequency, ScheduleEventDto } from '../types/schedule'

export interface TimeSlotEvent {
  id: string
  subject: string
  typeLabel?: string
  type: string
  day: string
  dayIndex?: number
  time: string
  frequency: Frequency
}

export interface ScheduleConflict {
  firstEventId: string
  firstSubject: string
  firstType: string
  secondEventId: string
  secondSubject: string
  secondType: string
  day: string
  firstTime: string
  secondTime: string
  message: string
}

export interface SubjectActivityGroup {
  subjectId: string
  subjectName: string
  events: ScheduleEventDto[]
}

const DAY_NAME_TO_INDEX: Record<string, number> = {
  luni: 1,
  marti: 2,
  miercuri: 3,
  joi: 4,
  vineri: 5,
  sambata: 6,
  duminica: 7,
}

function normalizeAscii(value: string | null | undefined): string {
  if (!value) return ''
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

export function normalizeWeekday(day: string): number {
  const norm = normalizeAscii(day)
  if (/^[1-7]$/.test(norm)) {
    return Number(norm)
  }
  return DAY_NAME_TO_INDEX[norm] ?? 0
}

export function parseClockToMinutes(clock: string): number | null {
  const match = clock.trim().match(/^([01]?\d|2[0-3]):([0-5]\d)$/)
  if (!match) return null
  return Number(match[1]) * 60 + Number(match[2])
}

export function parseTimeRangeMinutes(
  timeRange: string,
): { start: number; end: number } | null {
  const parts = timeRange.split('-').map((p) => p.trim())
  if (parts.length !== 2) return null
  const start = parseClockToMinutes(parts[0]!)
  const end = parseClockToMinutes(parts[1]!)
  if (start === null || end === null || start >= end) return null
  return { start, end }
}

export function frequenciesOverlap(freqA: Frequency, freqB: Frequency): boolean {
  return freqA === 'all' || freqB === 'all' || freqA === freqB
}

export function eventsConflict(a: TimeSlotEvent, b: TimeSlotEvent): boolean {
  const dayA = a.dayIndex && a.dayIndex >= 1 && a.dayIndex <= 7 ? a.dayIndex : normalizeWeekday(a.day)
  const dayB = b.dayIndex && b.dayIndex >= 1 && b.dayIndex <= 7 ? b.dayIndex : normalizeWeekday(b.day)
  if (dayA === 0 || dayB === 0 || dayA !== dayB) {
    return false
  }

  const rangeA = parseTimeRangeMinutes(a.time)
  const rangeB = parseTimeRangeMinutes(b.time)
  if (!rangeA || !rangeB) {
    return false
  }

  if (!(rangeA.start < rangeB.end && rangeB.start < rangeA.end)) {
    return false
  }

  return frequenciesOverlap(a.frequency, b.frequency)
}

function buildConflict(a: TimeSlotEvent, b: TimeSlotEvent): ScheduleConflict {
  const firstType = a.typeLabel || a.type
  const secondType = b.typeLabel || b.type
  const rangeLabel = a.time === b.time ? a.time : `${a.time} / ${b.time}`
  return {
    firstEventId: a.id,
    firstSubject: a.subject,
    firstType,
    secondEventId: b.id,
    secondSubject: b.subject,
    secondType,
    day: a.day,
    firstTime: a.time,
    secondTime: b.time,
    message: `Suprapunere ${a.day} (${rangeLabel}): ${a.subject} (${firstType}) cu ${b.subject} (${secondType})`,
  }
}

export function detectScheduleConflicts(events: TimeSlotEvent[]): ScheduleConflict[] {
  if (events.length < 2) return []
  const conflicts: ScheduleConflict[] = []
  for (let i = 0; i < events.length; i++) {
    const a = events[i]!
    for (let j = i + 1; j < events.length; j++) {
      const b = events[j]!
      if (eventsConflict(a, b)) {
        conflicts.push(buildConflict(a, b))
      }
    }
  }
  return conflicts
}

export function findConflictsForCandidate(
  candidate: TimeSlotEvent,
  existing: TimeSlotEvent[],
): ScheduleConflict[] {
  const conflicts: ScheduleConflict[] = []
  for (const item of existing) {
    if (item.id === candidate.id) continue
    if (eventsConflict(candidate, item)) {
      conflicts.push(buildConflict(candidate, item))
    }
  }
  return conflicts
}

export function scheduleDtoToTimeSlot(dto: ScheduleEventDto): TimeSlotEvent {
  return {
    id: dto.id,
    subject: dto.subject.name,
    typeLabel: dto.type,
    type: dto.type,
    day: dto.day,
    dayIndex: dto.dayIndex,
    time: `${dto.startTime} - ${dto.endTime}`,
    frequency: dto.frequency,
  }
}

export function groupEventsBySubject(
  events: ScheduleEventDto[],
): SubjectActivityGroup[] {
  const bySubject = new Map<string, SubjectActivityGroup>()
  for (const event of events) {
    const key = `${event.subject.id}::${event.subject.name}`
    let group = bySubject.get(key)
    if (!group) {
      group = {
        subjectId: event.subject.id,
        subjectName: event.subject.name,
        events: [],
      }
      bySubject.set(key, group)
    }
    group.events.push(event)
  }

  const groups = Array.from(bySubject.values())
  for (const group of groups) {
    group.events.sort((a, b) => {
      if (a.dayIndex !== b.dayIndex) return a.dayIndex - b.dayIndex
      if (a.startHour !== b.startHour) return a.startHour - b.startHour
      return a.type.localeCompare(b.type, 'ro')
    })
  }

  return groups.sort((a, b) => a.subjectName.localeCompare(b.subjectName, 'ro'))
}
