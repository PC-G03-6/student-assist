import type { ClujZone, FacultyId, LookingForOption } from '../types/community'

export const CLUJ_CENTER: [number, number] = [46.7712, 23.59]
export const CLUJ_DEFAULT_ZOOM = 13

export interface FacultyOption {
  id: FacultyId
  shortName: string
  name: string
}

export const FACULTY_OPTIONS: FacultyOption[] = [
  {
    id: 'fmi',
    shortName: 'UBB FMI',
    name: 'Facultatea de Matematica si Informatica',
  },
  {
    id: 'fsega',
    shortName: 'UBB FSEGA',
    name: 'Facultatea de Stiinte Economice si Gestiunea Afacerilor',
  },
  {
    id: 'drept',
    shortName: 'UBB Drept',
    name: 'Facultatea de Drept',
  },
]

export const SCHEDULE_ORIGINS = {
  hasdeu: { label: 'Hasdeu', latitude: 46.7647, longitude: 23.5762 },
  piataUnirii: { label: 'Piata Unirii', latitude: 46.7694, longitude: 23.5899 },
  marasti: { label: 'Piata Marasti', latitude: 46.7776, longitude: 23.6113 },
} as const

export type OriginKey = keyof typeof SCHEDULE_ORIGINS

export const CLUJ_ZONES: ClujZone[] = [
  { id: 'centru', label: 'Centru / Piata Unirii', latitude: 46.7695, longitude: 23.5898 },
  { id: 'hasdeu', label: 'Hasdeu / Grigorescu', latitude: 46.7623, longitude: 23.5781 },
  { id: 'gheorgheni', label: 'Gheorgheni / FSEGA', latitude: 46.7725, longitude: 23.6235 },
  { id: 'marasti', label: 'Marasti', latitude: 46.7778, longitude: 23.6115 },
  { id: 'zorilor', label: 'Zorilor', latitude: 46.7574, longitude: 23.5895 },
  { id: 'manastur', label: 'Manastur', latitude: 46.7568, longitude: 23.5565 },
  { id: 'parc', label: 'Parcul Central', latitude: 46.7691, longitude: 23.5775 },
]

export const SPOT_TAG_OPTIONS: string[] = [
  'Wi-Fi bun',
  'Reducere student',
  'Terasa',
  'Board games',
  'Buget redus',
  'Deschis tarziu',
  'Bun de studiu',
  'Priza la masa',
  'Grupuri mari',
  'Aer liber',
]

export const INTEREST_CATALOG: string[] = [
  'Coding',
  'Cafea',
  'Board games',
  'Drumetii',
  'Sala',
  'Fotografie',
  'Gaming',
  'Muzica',
  'Filme',
  'Voluntariat',
  'Startups',
  'Citit',
]

export const LOOKING_FOR_OPTIONS: LookingForOption[] = [
  'Coleg de studiu',
  'Iesit la cafea',
  'Proiecte & Hackathon',
  'Sport & Miscare',
  'Grup de iesit',
]
