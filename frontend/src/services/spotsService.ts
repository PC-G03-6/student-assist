import type { AddSpotInput, SpotComment, StudentSpot } from '../types/community'
import { apiFetch, apiJson, ApiError } from './apiClient'

export const spotsService = {
  async getSpots(params?: {
    category?: string
    q?: string
    sort?: string
    savedOnly?: boolean
  }): Promise<StudentSpot[]> {
    const searchParams = new URLSearchParams()
    if (params?.category && params.category !== 'all') {
      searchParams.set('category', params.category)
    }
    if (params?.q && params.q.trim()) {
      searchParams.set('q', params.q.trim())
    }
    if (params?.sort) {
      searchParams.set('sort', params.sort)
    }
    if (params?.savedOnly) {
      searchParams.set('savedOnly', 'true')
    }
    const qs = searchParams.toString()
    return apiJson<StudentSpot[]>(`/spots${qs ? `?${qs}` : ''}`, { skipAuth: true })
  },

  async getSpotById(id: string): Promise<StudentSpot> {
    return apiJson<StudentSpot>(`/spots/${encodeURIComponent(id)}`, { skipAuth: true })
  },

  async createSpot(payload: AddSpotInput): Promise<StudentSpot> {
    return apiJson<StudentSpot>('/spots', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
  },

  async toggleUpvote(id: string): Promise<StudentSpot> {
    return apiJson<StudentSpot>(`/spots/${encodeURIComponent(id)}/upvote`, {
      method: 'POST',
    })
  },

  async toggleSave(id: string): Promise<StudentSpot> {
    return apiJson<StudentSpot>(`/spots/${encodeURIComponent(id)}/save`, {
      method: 'POST',
    })
  },

  async addComment(
    spotId: string,
    payload: { author: string; faculty: string; text: string },
  ): Promise<SpotComment> {
    return apiJson<SpotComment>(`/spots/${encodeURIComponent(spotId)}/comments`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
  },

  async deleteSpot(id: string): Promise<void> {
    const response = await apiFetch(`/spots/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    })
    if (!response.ok) {
      throw new ApiError(`Eroare server (${response.status})`, response.status)
    }
  },
}
