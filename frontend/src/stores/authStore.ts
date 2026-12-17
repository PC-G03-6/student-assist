import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  ApiError,
  refreshSessionOnce,
  registerAuthCallbacks,
} from '../services/apiClient'
import { authService } from '../services/authService'
import {
  AUTH_STORAGE_KEYS,
  clearAuthSession,
  getStoredAccessExpiresAt,
  getStoredAccessToken,
  getStoredRefreshToken,
  getStoredUser,
  saveAuthSession,
  saveStoredUser,
} from '../services/authToken'
import type { AuthResponse, AuthUser, LoginInput, RegisterInput } from '../types/auth'
import type { StudentProfile } from '../types/community'
import { useCommunityStore } from './communityStore'
import { useScheduleStore } from './scheduleStore'

const PROACTIVE_REFRESH_MARGIN_MS = 60_000
const MIN_REFRESH_DELAY_MS = 10_000

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(getStoredAccessToken())
  const refreshToken = ref<string | null>(getStoredRefreshToken())
  const accessTokenExpiresAt = ref<number>(getStoredAccessExpiresAt())
  const user = ref<AuthUser | null>(getStoredUser())
  const isInitialized = ref(false)
  const isLoading = ref(false)

  let initPromise: Promise<void> | null = null
  let refreshTimer: ReturnType<typeof setTimeout> | null = null
  let listenersAttached = false

  const isAuthenticated = computed(() =>
    Boolean((accessToken.value || refreshToken.value) && user.value),
  )

  function clearRefreshTimer() {
    if (refreshTimer !== null) {
      clearTimeout(refreshTimer)
      refreshTimer = null
    }
  }

  function scheduleProactiveRefresh() {
    clearRefreshTimer()
    if (!refreshToken.value || accessTokenExpiresAt.value <= 0) {
      return
    }
    const rawDelay = accessTokenExpiresAt.value - Date.now() - PROACTIVE_REFRESH_MARGIN_MS
    const delay = Math.max(MIN_REFRESH_DELAY_MS, rawDelay)
    refreshTimer = setTimeout(() => {
      if (!refreshToken.value) return
      refreshSessionOnce().catch(() => {
        // Reincercam mai tarziu sau la urmatorul request fara sa delogam utilizatorul
        scheduleProactiveRefresh()
      })
    }, delay)
  }

  function syncScheduleWithUser(authUser: AuthUser) {
    const scheduleStore = useScheduleStore()
    void scheduleStore.syncPersonalScheduleFromBackend()
    if (authUser.group) {
      void scheduleStore.preselectGroupForOnboarding(authUser.group)
    }
  }

  function applySessionLocally(session: AuthResponse) {
    const previousUserId = user.value?.userId
    accessToken.value = session.accessToken || null
    refreshToken.value = session.refreshToken || null
    accessTokenExpiresAt.value = session.accessTokenExpiresAt || 0
    user.value = session.user
    isInitialized.value = true
    if (previousUserId !== session.user.userId) {
      useCommunityStore().reset()
    }
    scheduleProactiveRefresh()
  }

  function clearSessionLocally() {
    clearRefreshTimer()
    accessToken.value = null
    refreshToken.value = null
    accessTokenExpiresAt.value = 0
    user.value = null
    isInitialized.value = true
    useCommunityStore().reset()
  }

  function attachBrowserListeners() {
    if (listenersAttached || typeof window === 'undefined') return
    listenersAttached = true

    registerAuthCallbacks({
      onSessionUpdated: (session) => {
        applySessionLocally(session)
      },
      onSessionExpired: () => {
        clearSessionLocally()
      },
    })

    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState !== 'visible') return
      if (!refreshToken.value) return
      if (accessTokenExpiresAt.value - Date.now() <= PROACTIVE_REFRESH_MARGIN_MS) {
        refreshSessionOnce().catch(() => {})
      }
    })

    window.addEventListener('storage', (event) => {
      const watched = new Set<string>([
        AUTH_STORAGE_KEYS.accessToken,
        AUTH_STORAGE_KEYS.refreshToken,
        AUTH_STORAGE_KEYS.accessExpiresAt,
        AUTH_STORAGE_KEYS.user,
      ])
      if (event.key && !watched.has(event.key)) return

      const nextAccess = getStoredAccessToken()
      const nextRefresh = getStoredRefreshToken()
      const nextExpires = getStoredAccessExpiresAt()
      const nextUser = getStoredUser()

      if (!nextRefresh && !nextAccess) {
        clearSessionLocally()
        return
      }

      const prevUserId = user.value?.userId
      accessToken.value = nextAccess
      refreshToken.value = nextRefresh
      accessTokenExpiresAt.value = nextExpires
      user.value = nextUser
      if (prevUserId && nextUser && prevUserId !== nextUser.userId) {
        useCommunityStore().reset()
      }
      scheduleProactiveRefresh()
    })
  }

  attachBrowserListeners()

  async function initialize(): Promise<void> {
    if (isInitialized.value) return
    if (initPromise) return initPromise

    initPromise = (async () => {
      const existingAccess = getStoredAccessToken()
      const existingRefresh = getStoredRefreshToken()
      if (!existingAccess && !existingRefresh) {
        clearAuthSession()
        clearSessionLocally()
        return
      }

      accessToken.value = existingAccess
      refreshToken.value = existingRefresh
      accessTokenExpiresAt.value = getStoredAccessExpiresAt()
      user.value = getStoredUser()
      isLoading.value = true

      try {
        // apiClient reimprospateaza automat access token-ul daca a expirat intre sesiuni
        const me = await authService.me()
        user.value = me
        saveStoredUser(me)
        accessToken.value = getStoredAccessToken()
        refreshToken.value = getStoredRefreshToken()
        accessTokenExpiresAt.value = getStoredAccessExpiresAt()
        scheduleProactiveRefresh()
        void useScheduleStore().syncPersonalScheduleFromBackend()
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          clearAuthSession()
          clearSessionLocally()
        } else {
          // Eroare temporara de retea sau server oprit: pastram sesiunea locala
          scheduleProactiveRefresh()
        }
      } finally {
        isLoading.value = false
        isInitialized.value = true
        initPromise = null
      }
    })()

    return initPromise
  }

  async function login(input: LoginInput): Promise<AuthUser> {
    isLoading.value = true
    try {
      const response = await authService.login(input)
      saveAuthSession(response)
      applySessionLocally(response)
      useCommunityStore().reset()
      syncScheduleWithUser(response.user)
      return response.user
    } finally {
      isLoading.value = false
    }
  }

  async function register(input: RegisterInput): Promise<AuthUser> {
    isLoading.value = true
    try {
      const response = await authService.register(input)
      saveAuthSession(response)
      applySessionLocally(response)
      useCommunityStore().reset()
      syncScheduleWithUser(response.user)
      return response.user
    } finally {
      isLoading.value = false
    }
  }

  async function logout(): Promise<void> {
    try {
      if (accessToken.value || refreshToken.value) {
        await authService.logout()
      }
    } catch {
      // Stergem sesiunea locala chiar daca serverul nu raspunde
    } finally {
      clearAuthSession()
      clearSessionLocally()
    }
  }

  async function logoutAll(): Promise<void> {
    try {
      if (accessToken.value || refreshToken.value) {
        await authService.logoutAll()
      }
    } finally {
      clearAuthSession()
      clearSessionLocally()
    }
  }

  function syncUserFromProfile(profile: StudentProfile): void {
    if (!user.value) return
    const updated: AuthUser = {
      ...user.value,
      name: profile.name,
      facultyId: profile.facultyId,
      facultyLabel: profile.facultyLabel,
      specialization: profile.specialization,
      year: profile.year,
      group: profile.group,
    }
    user.value = updated
    saveStoredUser(updated)
  }

  return {
    accessToken,
    refreshToken,
    accessTokenExpiresAt,
    user,
    isInitialized,
    isLoading,
    isAuthenticated,
    initialize,
    login,
    register,
    logout,
    logoutAll,
    syncUserFromProfile,
  }
})
