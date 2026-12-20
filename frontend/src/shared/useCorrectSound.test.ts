import { effectScope } from 'vue'
import { afterEach, expect, it, vi } from 'vitest'
import { useCorrectSound } from './useCorrectSound'

afterEach(() => vi.unstubAllGlobals())

it('prepares silently, plays one ascending chime and ignores late results after leaving', () => {
  const notes: number[] = []
  const close = vi.fn(async () => {})
  const resume = vi.fn(async () => {})
  vi.stubGlobal('AudioContext', class {
    state = 'suspended'
    currentTime = 0
    resume = resume
    close = close
    createOscillator() {
      const frequency = { value: 0 }
      return {
        frequency,
        connect: (target: GainNode) => target,
        start: () => notes.push(frequency.value),
        stop: vi.fn(),
      }
    }
    createGain() {
      return {
        connect: vi.fn(),
        gain: { setValueAtTime: vi.fn(), linearRampToValueAtTime: vi.fn(), exponentialRampToValueAtTime: vi.fn() },
      }
    }
  })
  const scope = effectScope()
  const sound = scope.run(useCorrectSound)!
  sound.prepare()
  expect(resume).toHaveBeenCalledOnce()
  expect(notes).toEqual([])
  sound.play()
  expect(notes).toEqual([523.25, 659.25, 783.99])
  scope.stop()
  expect(close).toHaveBeenCalledOnce()
  sound.play()
  expect(notes).toHaveLength(3)
})

it('does not interrupt grading when audio is unavailable', () => {
  vi.stubGlobal('AudioContext', undefined)
  const scope = effectScope()
  const sound = scope.run(useCorrectSound)!
  expect(sound.play).not.toThrow()
  scope.stop()
})
