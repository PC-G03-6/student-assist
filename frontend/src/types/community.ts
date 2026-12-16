import type { ClassEvent } from '../data/demoData'

export type FacultyId = 'fmi' | 'fsega' | 'drept'

export type PoiCategory = 'building' | 'library' | 'canteen' | 'dorm' | 'secretariat'

export interface FacultyPoi {
  id: string
  facultyIds: FacultyId[]
  category: PoiCategory
  categoryLabel: string
  name: string
  shortName: string
  address: string
  latitude: number
  longitude: number
  buildingCode?: string
  buildingId?: number
  hours: string
  description: string
  rooms?: string[]
  classCount?: number
}

export interface FacultyGroup {
  id: string
  label: string
  specialization: string
  classes: ClassEvent[]
}

export interface FacultyInfo {
  id: FacultyId
  shortName: string
  name: string
  groups: FacultyGroup[]
}

export interface CustomClassEvent extends ClassEvent {
  isCustom?: boolean
}

export type SpotCategory = 'cafe' | 'pub' | 'food' | 'study' | 'chill'

export type SpotPriceLevel = 'Gratis' | '$' | '$$' | '$$$'

export interface SpotComment {
  id: string
  author: string
  faculty: string
  text: string
  createdAt: string
}

export interface StudentSpot {
  id: string
  name: string
  category: SpotCategory
  categoryLabel: string
  neighborhood: string
  address: string
  latitude: number
  longitude: number
  priceLevel: SpotPriceLevel
  description: string
  studentTip: string
  tags: string[]
  recommendedBy: string
  recommendedFaculty: string
  createdAt: string
  upvotes: number
  upvotedByMe: boolean
  saved: boolean
  comments: SpotComment[]
}

export interface ClujZone {
  id: string
  label: string
  latitude: number
  longitude: number
}

export type LookingForOption =
  | 'Coleg de studiu'
  | 'Iesit la cafea'
  | 'Proiecte & Hackathon'
  | 'Sport & Miscare'
  | 'Grup de iesit'

export type ConnectionStatus = 'none' | 'pending' | 'incoming' | 'connected'

export interface StudentProfile {
  name: string
  facultyId: FacultyId
  facultyLabel: string
  specialization: string
  year: string
  group: string
  bio: string
  lookingFor: LookingForOption
  interests: string[]
  compatiblePeersCount?: number
}

export interface StudentPeer {
  id: string
  name: string
  initials: string
  avatarBg: string
  avatarColor: string
  facultyId: FacultyId | 'other'
  facultyLabel: string
  specialization: string
  year: string
  bio: string
  lookingFor: LookingForOption
  interests: string[]
  commonInterests?: string[]
  matchScore?: number
  favoriteSpot: string
  status: ConnectionStatus
}

export interface ConnectionsSummary {
  incoming: StudentPeer[]
  connected: StudentPeer[]
  pending: StudentPeer[]
}

export interface DirectMessage {
  id: string
  sender: 'me' | 'peer'
  text: string
  timestamp: string
}

export interface AddSpotInput {
  name: string
  category: SpotCategory
  neighborhood: string
  address: string
  latitude: number
  longitude: number
  priceLevel: SpotPriceLevel
  description: string
  studentTip: string
  tags: string[]
  recommendedBy: string
  recommendedFaculty: string
}

export interface UpdateStudentProfileInput {
  name: string
  facultyId: FacultyId
  facultyLabel?: string
  specialization: string
  year: string
  group?: string
  bio?: string
  lookingFor: LookingForOption
  interests: string[]
}
