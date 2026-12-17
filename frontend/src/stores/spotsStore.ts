import { ref } from 'vue'
import { defineStore } from 'pinia'
import { spotsService } from '../services/spotsService'
import type { AddSpotInput, SpotComment, StudentSpot } from '../types/community'

export type { AddSpotInput }

export const useSpotsStore = defineStore('spots', () => {
  const spots = ref<StudentSpot[]>([])
  const isLoading = ref(false)
  const isLoaded = ref(false)
  const error = ref<string | null>(null)

  function upsertSpot(updated: StudentSpot) {
    const idx = spots.value.findIndex((s) => s.id === updated.id)
    if (idx >= 0) {
      spots.value.splice(idx, 1, updated)
    } else {
      spots.value = [updated, ...spots.value]
    }
  }

  async function fetchSpots(force = false): Promise<void> {
    if (isLoading.value) return
    if (isLoaded.value && !force) return
    isLoading.value = true
    error.value = null
    try {
      spots.value = await spotsService.getSpots()
      isLoaded.value = true
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'Nu s-au putut incarca locatiile.'
    } finally {
      isLoading.value = false
    }
  }

  async function ensureLoaded(): Promise<void> {
    if (!isLoaded.value && !isLoading.value) {
      await fetchSpots()
    }
  }

  async function fetchSpotById(id: string): Promise<StudentSpot | undefined> {
    const existing = spots.value.find((s) => s.id === id)
    if (existing) return existing
    try {
      const fetched = await spotsService.getSpotById(id)
      upsertSpot(fetched)
      return fetched
    } catch {
      return undefined
    }
  }

  async function toggleUpvote(id: string): Promise<void> {
    const updated = await spotsService.toggleUpvote(id)
    upsertSpot(updated)
  }

  async function toggleSave(id: string): Promise<void> {
    const updated = await spotsService.toggleSave(id)
    upsertSpot(updated)
  }

  async function addSpot(input: AddSpotInput): Promise<StudentSpot> {
    const created = await spotsService.createSpot(input)
    spots.value = [created, ...spots.value]
    return created
  }

  async function addComment(
    spotId: string,
    text: string,
    author: string,
    faculty: string,
  ): Promise<SpotComment | null> {
    const clean = text.trim()
    if (!clean) return null
    const created = await spotsService.addComment(spotId, {
      author: author.trim() || 'Student UBB',
      faculty: faculty.trim() || 'UBB',
      text: clean,
    })
    const spot = spots.value.find((s) => s.id === spotId)
    if (spot) {
      spot.comments = [...spot.comments, created]
    }
    return created
  }

  async function deleteSpot(id: string): Promise<void> {
    await spotsService.deleteSpot(id)
    spots.value = spots.value.filter((s) => s.id !== id)
  }

  function getSpotById(id: string): StudentSpot | undefined {
    return spots.value.find((s) => s.id === id)
  }

  return {
    spots,
    isLoading,
    isLoaded,
    error,
    fetchSpots,
    ensureLoaded,
    fetchSpotById,
    toggleUpvote,
    toggleSave,
    addSpot,
    addComment,
    deleteSpot,
    getSpotById,
  }
})
