import { describe, expect, it } from 'vitest'
import { axes, goals, questions, report, score } from './level'

describe('水平测试', () => {
  it('covers six skills with valid choices and ordered tiles', () => {
    expect(axes.map((_, i) => questions.filter(q => q.axis === i).length)).toEqual([5, 5, 2, 5, 5, 5])
    for (const q of questions) {
      expect(q.answer.every(i => !!q.choices[i])).toBe(true)
      expect(score(q, q.answer)).toBe(1)
      expect(score(q, [])).toBe(0)
      if (q.answer.length > 1) expect(score(q, [...q.answer].reverse())).toBe(0)
    }
  })

  it('uses actual results and recommends 30 minutes including warmup', () => {
    expect(goals).toHaveLength(6)
    for (const goal of goals) {
      const full = report(goal, questions.map(() => 1))
      expect(full.coverage).toBe(100)
      expect(report(goal, questions.map(() => 0)).coverage).toBe(0)
      expect(full.plan.reduce((sum, task) => sum + task.minutes, 5)).toBe(30)
    }
    const result = report(goals[0], questions.map(q => q.audio ? 0 : 1))
    expect(result.plan[0].axis).toBe(0)
    expect(result.coverage).toBe(75)
  })

  it('defers missing audio without penalizing the postgraduate written exam', () => {
    const results = questions.map(q => q.audio ? null : 1)
    const cet = report(goals[0], results)
    expect(cet.scores[0]).toBeNull()
    expect(cet.coverage).toBeNull()
    expect(report(goals[2], results).coverage).toBe(100)
  })
})
