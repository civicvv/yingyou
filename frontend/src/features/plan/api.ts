import { api } from '@/shared/api/client'
import type { PracticeSessionView } from '@/features/practice/api'

export interface PlanFocus {
  axis: number
  label: string
  score: number | null
  target: number
  difficulty: string
}

export interface PlanSentence {
  id: string
  promptZh: string
  difficulty: string
  skill: string
}

export interface PlanWord {
  word: string
  meaning: string
  context: string
  band: number
}

export type PlanDayStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED'

export interface PlanDay {
  id: string
  date: string
  dayIndex: number
  today: boolean
  focus: PlanFocus[]
  difficulty: string
  estimatedMinutes: number
  status: PlanDayStatus
  practiceSessionId: string | null
  totalItems: number
  completedItems: number
  sentences: PlanSentence[]
  words: PlanWord[]
}

export interface PlanPriority {
  axis: number
  label: string
  score: number | null
  target: number
  difficulty: string
  gap: number
}

export interface PlanAssessment {
  id: string
  goalCode: string
  goalLabel: string
  scores: (number | null)[]
  targets: number[]
  weights: number[]
  coverage: number | null
  priorities: PlanPriority[]
  createdAt: string
}

export interface StudyPlan {
  assessment: PlanAssessment | null
  today: string
  days: PlanDay[]
}

export interface LevelAnswer {
  axis: number
  correct: boolean | null
}

export function fetchStudyPlan() {
  return api.get<StudyPlan>('/me/study-plan')
}

export function startPlanDay(dayId: string) {
  return api.post<PracticeSessionView>(`/me/study-plan/days/${encodeURIComponent(dayId)}/start`)
}

export function submitLevelAssessment(body: { goal: string; answers: LevelAnswer[] }) {
  return api.post<StudyPlan>('/level-assessments', body)
}

export function submitSelfLevel(body: { goal: string; level: 'D1' | 'D2' | 'D3' | 'D4' }) {
  return api.post<StudyPlan>('/me/study-plan/self-level', body)
}

export const planStatusLabels: Record<PlanDayStatus, string> = {
  NOT_STARTED: '未开始',
  IN_PROGRESS: '进行中',
  COMPLETED: '已完成',
}

const difficultyLabels: Record<string, string> = {
  D1: '基础',
  D2: '进阶',
  D3: '提高',
  D4: '挑战',
}

export function difficultyText(code: string) {
  return `${code} ${difficultyLabels[code] ?? ''}`.trim()
}

export function planDateLabel(date: string) {
  const parts = date.split('-')
  if (parts.length !== 3) {
    return date
  }
  return `${Number(parts[1])}月${Number(parts[2])}日`
}
