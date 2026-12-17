export type EventType = 'course' | 'seminar' | 'lab'
export type Frequency = 'all' | 'week1' | 'week2'

export interface SpecializationDto {
  id: string
  name: string
  field: string
  language: string
  degree: string
  year: number
}

export interface GroupDto {
  id: string
  name: string
  specializationId: string
  year: number
  subgroups: string[]
}

export interface ScheduleSubjectRef {
  id: string
  name: string
}

export interface ScheduleTeacherRef {
  id: string
  name: string
}

export interface ScheduleRoomRef {
  id: string
  name: string
  buildingName: string
  address: string
}

export interface ScheduleEventDto {
  id: string
  groupId: string
  subgroup: string | null
  formation: string
  day: string
  dayIndex: number
  startHour: number
  endHour: number
  startTime: string
  endTime: string
  frequency: Frequency
  frequencyLabel: string
  type: string
  subject: ScheduleSubjectRef
  teacher: ScheduleTeacherRef
  room: ScheduleRoomRef
}

export interface ScheduleSubjectDto {
  id: string
  name: string
  mandatory: boolean
  eventIds: string[]
}

export interface ScheduleResponseDto {
  group: GroupDto
  specialization: SpecializationDto
  totalEvents: number
  events: ScheduleEventDto[]
  subjects?: ScheduleSubjectDto[]
}

export interface ScraperSyncResult {
  configurationId: string
  specializationsSynced: number
  groupsSynced: number
  eventsSynced: number
  roomsSynced: number
  failedPages: string[]
}

export interface ScheduleConflictDto {
  firstEventId: string
  firstSubjectName: string
  firstType: string
  secondEventId: string
  secondSubjectName: string
  secondType: string
  day: string
  firstTimeRange: string
  secondTimeRange: string
  message: string
}

export interface CustomEventSlotRequest {
  id: string
  subjectName: string
  type: string
  day: string
  startTime: string
  endTime: string
  frequency: Frequency
}

export interface ValidateScheduleRequest {
  groupId: string
  subgroup?: string | null
  selectedEventIds: string[]
  customEvents?: CustomEventSlotRequest[]
}

export interface ScheduleValidationResponse {
  valid: boolean
  totalSelected: number
  conflicts: ScheduleConflictDto[]
}

export interface SavePersonalScheduleRequest {
  groupId: string
  subgroup?: string | null
  selectedEventIds: string[]
}

export interface PersonalScheduleResponseDto {
  configured: boolean
  group: GroupDto | null
  specialization: SpecializationDto | null
  subgroup: string | null
  selectedEventIds: string[]
  totalEvents: number
  events: ScheduleEventDto[]
}

export interface ClassEvent {
  id: string
  subjectId?: string
  day: string
  dayIndex?: number
  time: string
  type: EventType
  typeLabel: string
  subject: string
  room: string
  building: string
  roomAddress?: string
  teacher: string
  frequency: Frequency
  frequencyLabel?: string
  subgroup?: string | null
  formation?: string
}

export interface CustomClassEvent extends ClassEvent {
  isCustom?: boolean
}
