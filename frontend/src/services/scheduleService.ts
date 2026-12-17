import type {
  GroupDto,
  PersonalScheduleResponseDto,
  SavePersonalScheduleRequest,
  ScheduleResponseDto,
  ScheduleValidationResponse,
  ScraperSyncResult,
  SpecializationDto,
  ValidateScheduleRequest,
} from '../types/schedule'
import { apiFetch, apiJson, ApiError } from './apiClient'

export const scheduleService = {
  async getSpecializations(params?: {
    degree?: string
    year?: number
    language?: string
  }): Promise<SpecializationDto[]> {
    const searchParams = new URLSearchParams()
    if (params?.degree) {
      searchParams.set('degree', params.degree)
    }
    if (params?.year != null) {
      searchParams.set('year', String(params.year))
    }
    if (params?.language) {
      searchParams.set('language', params.language)
    }
    const qs = searchParams.toString()
    return apiJson<SpecializationDto[]>(`/specializations${qs ? `?${qs}` : ''}`, {
      skipAuth: true,
    })
  },

  async getGroups(params?: {
    specialization?: string
    year?: number
    degree?: string
  }): Promise<GroupDto[]> {
    const searchParams = new URLSearchParams()
    if (params?.specialization) {
      searchParams.set('specialization', params.specialization)
    }
    if (params?.year != null) {
      searchParams.set('year', String(params.year))
    }
    if (params?.degree) {
      searchParams.set('degree', params.degree)
    }
    const qs = searchParams.toString()
    return apiJson<GroupDto[]>(`/groups${qs ? `?${qs}` : ''}`, { skipAuth: true })
  },

  async getSchedule(params: {
    group: string
    subgroup?: string
    frequency?: string
    day?: string
    type?: string
  }): Promise<ScheduleResponseDto> {
    const searchParams = new URLSearchParams()
    searchParams.set('group', params.group)
    if (params.subgroup) {
      searchParams.set('subgroup', params.subgroup)
    }
    if (params.frequency) {
      searchParams.set('frequency', params.frequency)
    }
    if (params.day) {
      searchParams.set('day', params.day)
    }
    if (params.type) {
      searchParams.set('type', params.type)
    }
    return apiJson<ScheduleResponseDto>(`/schedule?${searchParams.toString()}`, {
      skipAuth: true,
    })
  },

  async syncSchedule(specializations?: string[]): Promise<ScraperSyncResult> {
    const searchParams = new URLSearchParams()
    if (specializations && specializations.length > 0) {
      for (const spec of specializations) {
        if (spec.trim()) {
          searchParams.append('specializations', spec.trim())
        }
      }
    }
    const qs = searchParams.toString()
    return apiJson<ScraperSyncResult>(`/schedule/sync${qs ? `?${qs}` : ''}`, {
      method: 'POST',
      skipAuth: true,
    })
  },

  async validateSchedule(
    payload: ValidateScheduleRequest,
  ): Promise<ScheduleValidationResponse> {
    return apiJson<ScheduleValidationResponse>('/schedule/validate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      skipAuth: true,
    })
  },

  async getPersonalSchedule(): Promise<PersonalScheduleResponseDto> {
    return apiJson<PersonalScheduleResponseDto>('/schedule/my')
  },

  async savePersonalSchedule(
    payload: SavePersonalScheduleRequest,
  ): Promise<PersonalScheduleResponseDto> {
    return apiJson<PersonalScheduleResponseDto>('/schedule/my', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
  },

  async deletePersonalSchedule(): Promise<void> {
    const response = await apiFetch('/schedule/my', { method: 'DELETE' })
    if (!response.ok) {
      throw new ApiError(`Eroare server (${response.status})`, response.status)
    }
  },
}
