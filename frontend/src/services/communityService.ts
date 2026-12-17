import type {
  ConnectionsSummary,
  DirectMessage,
  StudentPeer,
  StudentProfile,
  UpdateStudentProfileInput,
} from '../types/community'
import { apiJson } from './apiClient'

export const communityService = {
  async getProfile(): Promise<StudentProfile> {
    return apiJson<StudentProfile>('/community/profile')
  },

  async updateProfile(payload: UpdateStudentProfileInput): Promise<StudentProfile> {
    return apiJson<StudentProfile>('/community/profile', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
  },

  async getPeers(params?: { faculty?: string; interest?: string }): Promise<StudentPeer[]> {
    const searchParams = new URLSearchParams()
    if (params?.faculty && params.faculty !== 'all') {
      searchParams.set('faculty', params.faculty)
    }
    if (params?.interest && params.interest !== 'all') {
      searchParams.set('interest', params.interest)
    }
    const qs = searchParams.toString()
    return apiJson<StudentPeer[]>(`/community/peers${qs ? `?${qs}` : ''}`)
  },

  async getConnections(): Promise<ConnectionsSummary> {
    return apiJson<ConnectionsSummary>('/community/connections')
  },

  async sendConnectionRequest(peerId: string): Promise<StudentPeer> {
    return apiJson<StudentPeer>(`/community/peers/${encodeURIComponent(peerId)}/connect`, {
      method: 'POST',
    })
  },

  async acceptIncomingRequest(peerId: string): Promise<StudentPeer> {
    return apiJson<StudentPeer>(`/community/peers/${encodeURIComponent(peerId)}/accept`, {
      method: 'POST',
    })
  },

  async removeConnection(peerId: string): Promise<StudentPeer> {
    return apiJson<StudentPeer>(`/community/peers/${encodeURIComponent(peerId)}/connection`, {
      method: 'DELETE',
    })
  },

  async getMessages(peerId: string): Promise<DirectMessage[]> {
    return apiJson<DirectMessage[]>(`/community/peers/${encodeURIComponent(peerId)}/messages`)
  },

  async sendMessage(peerId: string, text: string): Promise<DirectMessage> {
    return apiJson<DirectMessage>(`/community/peers/${encodeURIComponent(peerId)}/messages`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text }),
    })
  },
}
