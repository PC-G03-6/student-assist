import type { AuthResponse, AuthUser } from '../types/auth'

export const AUTH_STORAGE_KEYS = {
  accessToken: 'student-assist:access-token',
  refreshToken: 'student-assist:refresh-token',
  accessExpiresAt: 'student-assist:access-expires-at',
  user: 'student-assist:auth-user',
  legacyToken: 'student-assist:auth-token',
} as const

function readValidToken(key: string): string | null {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return null
    const trimmed = raw.trim()
    if (!trimmed || trimmed === 'undefined' || trimmed === 'null') {
      localStorage.removeItem(key)
      return null
    }
    return trimmed
  } catch {
    return null
  }
}

function extractValidToken(value: unknown): string | null {
  if (typeof value !== 'string') return null
  const trimmed = value.trim()
  if (!trimmed || trimmed === 'undefined' || trimmed === 'null') return null
  return trimmed
}

export function getStoredAccessToken(): string | null {
  return readValidToken(AUTH_STORAGE_KEYS.accessToken)
}

export function getStoredRefreshToken(): string | null {
  return readValidToken(AUTH_STORAGE_KEYS.refreshToken)
}

export function getStoredAccessExpiresAt(): number {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEYS.accessExpiresAt)
    if (!raw) return 0
    const parsed = Number(raw)
    return Number.isFinite(parsed) ? parsed : 0
  } catch {
    return 0
  }
}

export function getStoredUser(): AuthUser | null {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEYS.user)
    if (!raw) return null
    const parsed: unknown = JSON.parse(raw)
    if (
      typeof parsed !== 'object' ||
      parsed === null ||
      typeof (parsed as Record<string, unknown>).userId !== 'string' ||
      !((parsed as Record<string, unknown>).userId as string).trim()
    ) {
      localStorage.removeItem(AUTH_STORAGE_KEYS.user)
      return null
    }
    return parsed as AuthUser
  } catch {
    return null
  }
}

export function normalizeAuthResponse(raw: unknown): AuthResponse | null {
  if (typeof raw !== 'object' || raw === null) return null
  const record = raw as Record<string, unknown>

  const accessToken =
    extractValidToken(record.accessToken) ?? extractValidToken(record.token)
  if (!accessToken) return null

  const refreshToken = extractValidToken(record.refreshToken) ?? ''
  const accessTokenExpiresAt =
    typeof record.accessTokenExpiresAt === 'number' &&
    Number.isFinite(record.accessTokenExpiresAt) &&
    record.accessTokenExpiresAt > 0
      ? record.accessTokenExpiresAt
      : 0
  const refreshTokenExpiresAt =
    typeof record.refreshTokenExpiresAt === 'number' &&
    Number.isFinite(record.refreshTokenExpiresAt) &&
    record.refreshTokenExpiresAt > 0
      ? record.refreshTokenExpiresAt
      : 0

  const rawUser = record.user
  if (typeof rawUser !== 'object' || rawUser === null) return null
  const userRecord = rawUser as Record<string, unknown>
  if (
    typeof userRecord.userId !== 'string' ||
    !userRecord.userId.trim() ||
    typeof userRecord.email !== 'string' ||
    !userRecord.email.trim()
  ) {
    return null
  }

  return {
    accessToken,
    refreshToken,
    accessTokenExpiresAt,
    refreshTokenExpiresAt,
    user: rawUser as AuthUser,
  }
}

export function saveAuthSession(session: AuthResponse): void {
  try {
    const cleanAccess = extractValidToken(session.accessToken)
    if (cleanAccess) {
      localStorage.setItem(AUTH_STORAGE_KEYS.accessToken, cleanAccess)
    } else {
      localStorage.removeItem(AUTH_STORAGE_KEYS.accessToken)
    }

    const cleanRefresh = extractValidToken(session.refreshToken)
    if (cleanRefresh) {
      localStorage.setItem(AUTH_STORAGE_KEYS.refreshToken, cleanRefresh)
    } else {
      localStorage.removeItem(AUTH_STORAGE_KEYS.refreshToken)
    }

    if (Number.isFinite(session.accessTokenExpiresAt) && session.accessTokenExpiresAt > 0) {
      localStorage.setItem(
        AUTH_STORAGE_KEYS.accessExpiresAt,
        String(session.accessTokenExpiresAt),
      )
    } else {
      localStorage.removeItem(AUTH_STORAGE_KEYS.accessExpiresAt)
    }

    if (session.user) {
      localStorage.setItem(AUTH_STORAGE_KEYS.user, JSON.stringify(session.user))
    }
    localStorage.removeItem(AUTH_STORAGE_KEYS.legacyToken)
  } catch {
    // Ignoram erorile de stocare locala
  }
}

export function saveStoredUser(user: AuthUser): void {
  try {
    localStorage.setItem(AUTH_STORAGE_KEYS.user, JSON.stringify(user))
  } catch {
    // Ignoram erorile de stocare locala
  }
}

export function clearAuthSession(): void {
  try {
    localStorage.removeItem(AUTH_STORAGE_KEYS.accessToken)
    localStorage.removeItem(AUTH_STORAGE_KEYS.refreshToken)
    localStorage.removeItem(AUTH_STORAGE_KEYS.accessExpiresAt)
    localStorage.removeItem(AUTH_STORAGE_KEYS.user)
    localStorage.removeItem(AUTH_STORAGE_KEYS.legacyToken)
  } catch {
    // Ignoram erorile de stocare locala
  }
}

export function getAuthHeaders(): Record<string, string> {
  const token = getStoredAccessToken()
  return token ? { Authorization: `Bearer ${token}` } : {}
}
