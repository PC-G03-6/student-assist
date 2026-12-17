import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError } from '../services/apiClient'
import { communityService } from '../services/communityService'
import type {
  DirectMessage,
  StudentPeer,
  StudentProfile,
  UpdateStudentProfileInput,
} from '../types/community'
import { useAuthStore } from './authStore'

export const useCommunityStore = defineStore('community', () => {
  const myProfile = ref<StudentProfile | null>(null)
  const students = ref<StudentPeer[]>([])
  const messagesByStudentId = ref<Record<string, DirectMessage[]>>({})
  const isLoading = ref(false)
  const isLoaded = ref(false)
  const error = ref<string | null>(null)

  function upsertPeer(updated: StudentPeer) {
    const idx = students.value.findIndex((s) => s.id === updated.id)
    if (idx >= 0) {
      students.value.splice(idx, 1, updated)
    } else {
      students.value = [...students.value, updated]
    }
  }

  function getCommonInterests(student: StudentPeer): string[] {
    if (student.commonInterests) {
      return student.commonInterests
    }
    const mine = new Set(myProfile.value?.interests ?? [])
    return student.interests.filter((item) => mine.has(item))
  }

  const incomingRequests = computed(() =>
    students.value.filter((s) => s.status === 'incoming'),
  )

  const connectedStudents = computed(() =>
    students.value.filter((s) => s.status === 'connected'),
  )

  const pendingRequests = computed(() =>
    students.value.filter((s) => s.status === 'pending'),
  )

  async function fetchMessages(studentId: string): Promise<DirectMessage[]> {
    const msgs = await communityService.getMessages(studentId)
    messagesByStudentId.value[studentId] = msgs
    return msgs
  }

  async function fetchAll(force = false): Promise<void> {
    if (isLoading.value) return
    if (isLoaded.value && !force) return
    isLoading.value = true
    error.value = null
    try {
      const profile = await communityService.getProfile()
      const peers = await communityService.getPeers()
      myProfile.value = profile
      students.value = peers
      isLoaded.value = true

      const connected = peers.filter((p) => p.status === 'connected')
      if (connected.length > 0) {
        await Promise.allSettled(connected.map((p) => fetchMessages(p.id)))
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 401 && !useAuthStore().isAuthenticated) {
        error.value = null
      } else {
        error.value =
          err instanceof Error ? err.message : 'Nu s-au putut incarca datele comunitatii.'
      }
    } finally {
      isLoading.value = false
    }
  }

  async function ensureLoaded(): Promise<void> {
    if (!isLoaded.value && !isLoading.value) {
      await fetchAll()
    }
  }

  async function sendConnectionRequest(id: string): Promise<void> {
    const updated = await communityService.sendConnectionRequest(id)
    upsertPeer(updated)
  }

  async function acceptIncomingRequest(id: string): Promise<void> {
    const updated = await communityService.acceptIncomingRequest(id)
    upsertPeer(updated)
    await fetchMessages(id)
  }

  async function declineOrRemoveConnection(id: string): Promise<void> {
    const updated = await communityService.removeConnection(id)
    upsertPeer(updated)
  }

  async function sendMessage(studentId: string, text: string): Promise<void> {
    const clean = text.trim()
    if (!clean) return
    const created = await communityService.sendMessage(studentId, clean)
    const existing = messagesByStudentId.value[studentId] ?? []
    messagesByStudentId.value[studentId] = [...existing, created]
  }

  async function updateMyProfile(payload: UpdateStudentProfileInput): Promise<StudentProfile> {
    const updatedProfile = await communityService.updateProfile(payload)
    myProfile.value = updatedProfile
    useAuthStore().syncUserFromProfile(updatedProfile)
    students.value = await communityService.getPeers()
    return updatedProfile
  }

  function reset() {
    myProfile.value = null
    students.value = []
    messagesByStudentId.value = {}
    isLoaded.value = false
    isLoading.value = false
    error.value = null
  }

  return {
    myProfile,
    students,
    messagesByStudentId,
    isLoading,
    isLoaded,
    error,
    incomingRequests,
    connectedStudents,
    pendingRequests,
    getCommonInterests,
    fetchAll,
    ensureLoaded,
    fetchMessages,
    sendConnectionRequest,
    acceptIncomingRequest,
    declineOrRemoveConnection,
    sendMessage,
    updateMyProfile,
    reset,
  }
})
