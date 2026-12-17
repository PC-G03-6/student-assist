import type { FacultyId } from './community'

export interface AuthUser {
  userId: string
  email: string
  name: string
  facultyId: FacultyId
  facultyLabel: string
  specialization: string
  year: string
  group: string
}

export interface LoginInput {
  email: string
  password: string
}

export interface RegisterInput {
  name: string
  email: string
  password: string
  facultyId: FacultyId
  specialization: string
  year: string
  group: string
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  accessTokenExpiresAt: number
  refreshTokenExpiresAt: number
  user: AuthUser
}
