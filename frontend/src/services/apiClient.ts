import type { AuthResponse } from '../types/auth'
import {
  clearAuthSession,
  getStoredAccessExpiresAt,
  getStoredAccessToken,
  getStoredRefreshToken,
  normalizeAuthResponse,
  saveAuthSession,
} from './authToken'

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api'
const PROACTIVE_REFRESH_MARGIN_MS = 60_000

export class ApiError extends Error {
  readonly status: number

  constructor(message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

interface AuthCallbacks {
  onSessionUpdated?: (session: AuthResponse) => void
  onSessionExpired?: () => void
}

let callbacks: AuthCallbacks = {}
let refreshInFlight: Promise<AuthResponse | null> | null = null

export function registerAuthCallbacks(nextCallbacks: AuthCallbacks): void {
  callbacks = nextCallbacks
}

function buildUrl(path: string): string {
  return path.startsWith('http') ? path : `${API_BASE}${path}`
}

async function parseErrorMessage(response: Response): Promise<string> {
  let message = `Eroare server (${response.status})`
  try {
    const data = (await response.json()) as { detail?: string; message?: string }
    if (data.detail) message = data.detail
    else if (data.message) message = data.message
  } catch {
    // Ignoram erorile de parsare a corpului de eroare
  }
  return message
}

/**
 * Reimprospateaza sesiunea folosind refresh token-ul, cu blocare single-flight
 * astfel incat cererile simultane sa imparta acelasi call de rotatie.
 */
export async function refreshSessionOnce(): Promise<AuthResponse | null> {
  if (refreshInFlight) {
    return refreshInFlight
  }

  refreshInFlight = (async () => {
    const refreshToken = getStoredRefreshToken()
    if (!refreshToken) {
      return null
    }

    let response: Response
    try {
      response = await fetch(buildUrl('/auth/refresh'), {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'application/json',
        },
        body: JSON.stringify({ refreshToken }),
      })
    } catch {
      throw new ApiError('Serverul nu raspunde momentan.', 0)
    }

    if (response.status === 401 || response.status === 400) {
      clearAuthSession()
      callbacks.onSessionExpired?.()
      return null
    }

    if (!response.ok) {
      throw new ApiError(await parseErrorMessage(response), response.status)
    }

    const session = normalizeAuthResponse(await response.json())
    if (!session) {
      throw new ApiError('Raspuns invalid la reimprospatarea sesiunii.', 500)
    }
    saveAuthSession(session)
    callbacks.onSessionUpdated?.(session)
    return session
  })().finally(() => {
    refreshInFlight = null
  })

  return refreshInFlight
}

export interface ApiFetchOptions extends RequestInit {
  skipAuth?: boolean
  skipRetry?: boolean
}

/**
 * Executa o cerere HTTP cu atasare automata a access token-ului,
 * refresh proactiv inainte de expirare si retry unic pe 401.
 */
export async function apiFetch(
  path: string,
  options: ApiFetchOptions = {},
): Promise<Response> {
  const { skipAuth = false, skipRetry = false, headers: rawHeaders, ...rest } = options

  if (!skipAuth) {
    const refreshToken = getStoredRefreshToken()
    const expiresAt = getStoredAccessExpiresAt()
    const needsProactiveRefresh =
      Boolean(refreshToken) &&
      (!getStoredAccessToken() ||
        expiresAt <= 0 ||
        expiresAt - Date.now() <= PROACTIVE_REFRESH_MARGIN_MS)

    if (needsProactiveRefresh) {
      try {
        await refreshSessionOnce()
      } catch {
        // Erorile temporare de retea nu trebuie sa blocheze cererea daca access token-ul mai e valid
      }
    }
  }

  const executeFetch = async (): Promise<Response> => {
    const headers = new Headers(rawHeaders)
    if (!skipAuth) {
      const accessToken = getStoredAccessToken()
      if (accessToken && !headers.has('Authorization')) {
        headers.set('Authorization', `Bearer ${accessToken}`)
      }
    }
    try {
      return await fetch(buildUrl(path), { ...rest, headers })
    } catch {
      throw new ApiError('Nu ne-am putut conecta la server.', 0)
    }
  }

  let response = await executeFetch()

  if (response.status === 401 && !skipAuth && !skipRetry) {
    if (getStoredRefreshToken()) {
      try {
        const refreshed = await refreshSessionOnce()
        if (refreshed) {
          response = await executeFetch()
        }
      } catch (err) {
        if (
          err instanceof ApiError &&
          (err.status === 404 || err.status === 400 || err.status === 401)
        ) {
          clearAuthSession()
          callbacks.onSessionExpired?.()
        } else {
          throw err
        }
      }
    } else if (getStoredAccessToken()) {
      clearAuthSession()
      callbacks.onSessionExpired?.()
    }
  }

  return response
}

export async function apiJson<T>(path: string, options: ApiFetchOptions = {}): Promise<T> {
  const headers = new Headers(options.headers)
  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json')
  }
  const response = await apiFetch(path, { ...options, headers })
  if (!response.ok) {
    throw new ApiError(await parseErrorMessage(response), response.status)
  }
  return (await response.json()) as T
}
