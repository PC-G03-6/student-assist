import type { AuthResponse, AuthUser, LoginInput, RegisterInput } from '../types/auth'
import { ApiError, apiFetch, apiJson, refreshSessionOnce } from './apiClient'
import { getStoredRefreshToken, normalizeAuthResponse } from './authToken'

export const authService = {
  async login(payload: LoginInput): Promise<AuthResponse> {
    const raw = await apiJson<unknown>('/auth/login', {
      method: 'POST',
      skipAuth: true,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    const normalized = normalizeAuthResponse(raw)
    if (!normalized) {
      throw new ApiError(
        'Raspuns invalid de autentificare de la server. Reporneste backend-ul si incearca din nou.',
        500,
      )
    }
    return normalized
  },

  async register(payload: RegisterInput): Promise<AuthResponse> {
    const raw = await apiJson<unknown>('/auth/register', {
      method: 'POST',
      skipAuth: true,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    const normalized = normalizeAuthResponse(raw)
    if (!normalized) {
      throw new ApiError(
        'Raspuns invalid de autentificare de la server. Reporneste backend-ul si incearca din nou.',
        500,
      )
    }
    return normalized
  },

  async refresh(): Promise<AuthResponse | null> {
    return refreshSessionOnce()
  },

  async logout(): Promise<void> {
    const refreshToken = getStoredRefreshToken()
    await apiFetch('/auth/logout', {
      method: 'POST',
      skipRetry: true,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    })
  },

  async logoutAll(): Promise<void> {
    await apiFetch('/auth/logout-all', {
      method: 'POST',
    })
  },

  async me(): Promise<AuthUser> {
    return apiJson<AuthUser>('/auth/me')
  },
}
