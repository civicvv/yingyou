<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useIdentityStore } from '@/features/account/identity'
import Icon from '@/shared/Icon.vue'
import { useCorrectSound } from '@/shared/useCorrectSound'
import AnswerBurst from './AnswerBurst.vue'
import { axes, goals, lessons, questions, report, score } from './level'
import { submitLevelAssessment, type StudyPlan } from '@/features/plan/api'

const identity = useIdentityStore()
const route = useRoute()
const correctSound = useCorrectSound()
const goalIndex = ref(0)
const selection = ref(0)
const goal = computed(() => goals[goalIndex.value])
const screen = ref<'goals' | 'test' | 'report'>('goals')
const results = ref<(number | null)[]>([])
const position = ref(0)
const selected = ref<number[]>([])
const feedback = ref<'CORRECT' | 'INCORRECT' | null>(null)
const locked = computed(() => feedback.value === 'CORRECT')
const leaving = ref(false)
let timer: number | undefined
const question = computed(() => questions[position.value])
const isTile = computed(() => question.value.answer.length > 1)
const assessment = computed(() => report(goal.value, results.value))
const pending = computed(() => results.value.indexOf(null))
const saved = ref(true)
const playing = ref(false)
const audioError = ref(false)
const saving = ref(false)
const submitted = ref(false)
const reportError = ref<string | null>(null)
const generatedPlan = ref<StudyPlan | null>(null)
let voice: SpeechSynthesisUtterance | null = null

// 只在当前标签页保留该学习者的短测，不覆盖服务器的词汇分档。
const key = computed(() => 'yingyou:level:v1:' + (identity.learnerId ?? 'anonymous'))
function resetFeedback() {
  window.clearTimeout(timer)
  feedback.value = null
  leaving.value = false
  stopAudio()
}

function restore() {
  resetFeedback()
  screen.value = 'goals'
  results.value = []
  goalIndex.value = 0
  selection.value = 0
  try {
    const data = JSON.parse(sessionStorage.getItem(key.value) ?? 'null')
    if (data && Number.isInteger(data.goal) && goals[data.goal] &&
        Array.isArray(data.results) && data.results.length <= questions.length &&
        data.results.every((v: unknown, i: number) =>
          v === 0 || v === 1 || (v === null && questions[i].audio))) {
      goalIndex.value = data.goal
      selection.value = data.goal
      results.value = data.results
    }
  } catch {
    saved.value = false
  }
  const requestedGoal = typeof route.query.goal === 'string' ? route.query.goal : null
  if (requestedGoal && results.value.length === 0) {
    const index = goals.findIndex((item) => item.code === requestedGoal)
    if (index >= 0) {
      goalIndex.value = index
      selection.value = index
    }
  }
}
watch(key, restore, { immediate: true })

function save() {
  try {
    sessionStorage.setItem(key.value, JSON.stringify({ goal: goalIndex.value, results: results.value }))
    saved.value = true
  } catch {
    saved.value = false
  }
}

function stopAudio() {
  if (voice) {
    voice = null
    window.speechSynthesis.cancel()
  }
  playing.value = false
}
onBeforeUnmount(resetFeedback)

function play() {
  stopAudio()
  audioError.value = false
  try {
    const message = new SpeechSynthesisUtterance(question.value.audio)
    message.lang = 'en-US'
    message.rate = 0.9
    const finish = (event: SpeechSynthesisEvent) => {
      if (voice !== message) return
      playing.value = false
      voice = null
      audioError.value = event.type === 'error'
    }
    message.onend = finish
    message.onerror = finish
    voice = message
    playing.value = true
    window.speechSynthesis.speak(message)
  } catch {
    voice = null
    playing.value = false
    audioError.value = true
  }
}

function openQuestion(index: number) {
  resetFeedback()
  audioError.value = false
  selected.value = []
  position.value = index
  screen.value = index === questions.length ? 'report' : 'test'
  if (screen.value === 'report') {
    void persistReport()
  }
}

async function persistReport() {
  if (saving.value || submitted.value || results.value.length < questions.length) {
    return
  }
  saving.value = true
  reportError.value = null
  try {
    await identity.ensureGuest()
    generatedPlan.value = await submitLevelAssessment({
      goal: goal.value.code,
      answers: questions.map((item, index) => ({
        axis: item.axis,
        correct: results.value[index] == null ? null : results.value[index] === 1,
      })),
    })
    submitted.value = true
  } catch (cause) {
    reportError.value = cause instanceof Error ? cause.message : '保存测评结果失败，请重试'
  } finally {
    saving.value = false
  }
}

function start() {
  goalIndex.value = selection.value
  results.value = []
  submitted.value = false
  reportError.value = null
  generatedPlan.value = null
  save()
  openQuestion(0)
}

function record(value: number | null) {
  // 允许在本题纠错，但能力报告只采用首次作答。
  results.value[position.value] ??= value
  save()
}

function advance() {
  const supplement = results.value.length === questions.length && question.value.audio
  openQuestion(supplement && pending.value >= 0 ? pending.value : results.value.length)
}

function skip(value: 0 | null) {
  if (locked.value) return
  record(value)
  if (value === null) openQuestion(results.value.length)
  else advance()
}

function choose(index: number) {
  if (locked.value) return
  if (isTile.value) {
    feedback.value = null
    selected.value.push(index)
  } else {
    selected.value = [index]
    checkAnswer()
  }
}

function checkAnswer() {
  if (locked.value || !selected.value.length) return
  stopAudio()
  const value = score(question.value, selected.value)
  record(value)
  feedback.value = value ? 'CORRECT' : 'INCORRECT'
  if (!value) return
  correctSound.play()
  timer = window.setTimeout(() => {
    leaving.value = true
    timer = window.setTimeout(advance, 160)
  }, 1300)
}

function point(i: number, value: number) {
  const angle = i * Math.PI / 3
  return [190 + Math.sin(angle) * value, 140 - Math.cos(angle) * value]
}
function polygon(values: number[]) {
  return values.map((v, i) => point(i, v * 1.1).join(',')).join(' ')
}
</script>

<template>
  <section class="level page" aria-label="水平测试">
    <p v-if="!saved" class="notice">无法保存本次进度，请在当前页面完成测试。</p>
    <template v-if="screen === 'goals'">
      <header class="page-heading">
        <p class="eyebrow">水平测试 · {{ questions.length }} 题 · 约 20 分钟</p>
        <h1>你的英语学习目标是什么？</h1>
        <p class="lede">先选目标，再测听力、阅读、写作、翻译和词汇。完成后查看六维能力图与每日 30 分钟建议。</p>
      </header>
      <div v-if="results.length" class="notice row">
        <strong>{{ goal.name }} · 已答 {{ results.filter(v => v !== null).length }} / {{ questions.length }}</strong>
        <button class="button" @click="openQuestion(results.length)">
          {{ results.length === questions.length ? '查看能力报告' : '继续测试' }}
        </button>
      </div>
      <div class="goals" role="group" aria-label="选择学习目标">
        <button v-for="(item, i) in goals" :key="item.name" class="choice" :aria-pressed="selection === i"
          @click="selection = i">
          <strong>{{ item.name }}</strong>
          <span>{{ item.topic }}</span>
        </button>
      </div>
      <p class="hint">本次使用通用题，目标决定对比标准和训练重点。写作考查句子与邮件结构。进度仅保存在当前标签页。</p>
      <div class="page-actions">
        <button class="button" :disabled="identity.kind === 'UNKNOWN' && identity.loading" @click="start">{{ results.length ? '重新开始测试' : '开始测试' }}</button>
        <RouterLink class="button button-ghost" to="/goal">重新选择目标</RouterLink>
        <RouterLink class="button button-ghost" to="/assessment/vocabulary">词汇专项测试</RouterLink>
      </div>
    </template>

    <template v-else-if="screen === 'test'">
      <div class="row">
        <RouterLink to="/courses">退出测试</RouterLink>
        <strong>{{ goal.name }} · {{ axes[question.axis] }}</strong>
        <span>{{ position + 1 }} / {{ questions.length }}</span>
      </div>
      <progress :value="results.filter(v => v !== null).length" :max="questions.length" aria-label="已答题数" />
      <div :key="position" class="panel page question" :class="{ leaving }" :data-feedback="feedback" aria-live="polite">
        <h1>{{ question.prompt }}</h1>
        <p v-if="question.text" class="stem">{{ question.text }}</p>
        <div v-if="question.audio">
          <button class="button button-ghost" :disabled="locked" @click="playing ? stopAudio() : play()">
            {{ playing ? '停止播放' : '▶ 播放听力' }}
          </button>
          <p v-if="audioError" role="alert">设备无法朗读英文。可以切换浏览器，或先跳过并稍后补听。</p>
        </div>
        <div v-if="isTile" class="tray page-actions" :class="{ selected: feedback }">
          <span v-if="!selected.length" class="hint">依次选择词块组成答案，点击已选词块可以撤回。</span>
          <button v-for="(id, i) in selected" :key="id" class="choice" :disabled="locked"
            @click="feedback = null; selected.splice(i, 1)">
            {{ question.choices[id] }}
          </button>
          <AnswerBurst v-if="locked" />
        </div>
        <div :class="isTile ? 'page-actions' : 'options'">
          <button v-for="(choice, i) in question.choices" :key="i"
            :class="isTile ? 'choice' : { 'assessment-option': true, selected: selected.includes(i) }"
            :aria-pressed="selected.includes(i)" :disabled="locked || selected.includes(i)"
            @click="choose(i)">
            <span v-if="!isTile" class="option-key" aria-hidden="true">{{ i + 1 }}</span>
            {{ choice }}
            <template v-if="!isTile && selected.includes(i)">
              <Icon :name="locked ? 'check' : 'close'" />
              <AnswerBurst v-if="locked" />
            </template>
          </button>
        </div>
        <div class="answer-note" role="status">
          {{ locked ? '答对啦！' : feedback ? '答错了，再试一次吧！本题按首次作答计分。' : '' }}
        </div>
      </div>
      <div class="row">
        <button class="button button-ghost" :disabled="locked" @click="skip(0)">
          {{ results[position] === 0 ? '跳过本题' : '这题不会' }}
        </button>
        <button v-if="question.audio && results[position] == null" class="button button-ghost" @click="skip(null)">稍后补听</button>
        <button v-if="isTile" class="button" :disabled="!selected.length || !!feedback" @click="checkAnswer">
          {{ position === questions.length - 1 ? '完成测试' : '提交答案' }}
        </button>
      </div>
    </template>

    <template v-else>
      <header class="page-heading">
        <p class="eyebrow">{{ goal.name }} · 水平测试</p>
        <h1>你的能力报告</h1>
        <p class="lede">蓝色表示本次表现，浅紫色表示建议训练目标。写作仅反映结构能力，结果不等同于考试分数。</p>
      </header>
      <div v-if="pending >= 0" class="notice row">
        听力尚未测完，已保留其他成绩。
        <button class="button" @click="openQuestion(pending)">补测听力</button>
      </div>
      <div class="panel summary">
        <svg viewBox="0 0 380 280" role="img" aria-label="六维能力雷达图，数值见各项明细">
          <polygon v-for="n in 5" :key="n" :points="polygon(axes.map(() => 20 * n))" fill="none" stroke="#dce8f3" />
          <text v-for="(label, i) in axes" :key="label" :x="point(i, 125)[0]" :y="point(i, 125)[1] + 5"
            :text-anchor="i === 0 || i === 3 ? 'middle' : i < 3 ? 'start' : 'end'" fill="currentColor">{{ label }}</text>
          <polygon :points="polygon(goal.target)" fill="#a689ff" fill-opacity=".2" stroke="#9073d3" stroke-dasharray="5 3" />
          <polygon v-if="pending < 0" :points="polygon(assessment.scores.map(value => Number(value) / 100))"
            fill="#108bea" fill-opacity=".28" stroke="#0869c1" stroke-width="2" />
          <template v-for="(value, i) in assessment.scores" :key="i">
            <circle v-if="value !== null" :cx="point(i, Number(value) / 100 * 1.1)[0]" :cy="point(i, Number(value) / 100 * 1.1)[1]" r="4" fill="#0869c1" />
          </template>
        </svg>
        <div>
          <h2>目标覆盖度 {{ assessment.coverage === null ? '待补测' : assessment.coverage + '%' }}</h2>
          <p class="hint">能力分按百分制 ×100 记分（满分 10000），用于记录每次练习后的细小增减。</p>
          <div v-for="(value, i) in assessment.scores" :key="i">
            <div class="row">
              <strong>{{ axes[i] }}</strong>
              <span>{{ value ?? '待测' }} / {{ goal.target[i] * 100 }}</span>
              <span>{{ !goal.weights[i] ? '拓展' : value === null ? '待补测' : value >= goal.target[i] * 100 ? '已达标' : '差 ' + (goal.target[i] * 100 - value) + ' 分' }}</span>
            </div>
            <progress v-if="value !== null" :aria-label="axes[i]" :value="value" max="10000" />
          </div>
        </div>
      </div>
      <div class="panel">
        <h2>每日 30 分钟训练建议</h2>
        <p>5 分钟 · 复习错题与易混搭配</p>
        <p v-for="item in assessment.plan" :key="item.axis">{{ item.minutes }} 分钟 · {{ lessons[item.axis] }}</p>
      </div>
      <div class="panel">
        <h2>每日学习计划</h2>
        <p v-if="saving" class="hint">正在保存各项能力得分并生成每日学习计划…</p>
        <template v-else-if="reportError">
          <p class="notice notice-error" role="alert">{{ reportError }}</p>
          <button class="button" @click="persistReport">重试保存并生成计划</button>
        </template>
        <template v-else-if="generatedPlan?.assessment">
          <p>已按六项能力得分匹配题库难度，生成 7 天学习计划。</p>
          <template v-for="day in generatedPlan.days.filter(item => item.today)" :key="day.id">
            <p v-if="day.focus.length">
              <strong>今日重点：</strong>
              {{ day.focus.map(item => `${item.label}（${item.score ?? '待测'} 分 → ${item.difficulty}）`).join('、') }}
            </p>
            <p><strong>今日题库：</strong>{{ day.sentences.map(item => item.promptZh).join('；') }}</p>
            <p><strong>今日单词：</strong>{{ day.words.map(item => `${item.word} ${item.meaning}`).join('；') }}</p>
          </template>
        </template>
        <p v-else class="hint">完成测试后会自动生成每日学习计划。</p>
      </div>
      <div class="page-actions">
        <RouterLink class="button" to="/courses">查看学习计划</RouterLink>
        <RouterLink class="button button-ghost" to="/goal">重新选择目标</RouterLink>
        <button class="button button-ghost" @click="screen = 'goals'">返回目标选择</button>
      </div>
    </template>
  </section>
</template>

<style scoped src="./answer-feedback.css"></style>
<style scoped>
.level { max-width: 880px; margin: auto; }
.goals, .options, .summary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem; }
.goals { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.panel, .choice { background: white; border: 2px solid var(--line); border-radius: var(--radius); padding: clamp(1rem, 3vw, 2rem); }
.choice { padding: .9rem 1.1rem; color: inherit; font: inherit; text-align: left; cursor: pointer; }
.choice:hover, .choice[aria-pressed=true] { border-color: var(--accent); background: var(--accent-soft); color: var(--accent-strong); }
.choice:disabled { opacity: .35; cursor: default; }
.goals .choice { display: grid; gap: .4rem; padding-block: 1.4rem; }
.goals strong { font-size: 1.12rem; }
.goals strong::after { content: ''; float: right; width: 1rem; height: 1rem; border-radius: 50%; border: 2px solid var(--line); }
.goals [aria-pressed=true] strong::after { background: var(--accent); box-shadow: inset 0 0 0 3px white; border-color: var(--accent); }
.goals span, .hint { font-size: .91rem; color: var(--muted); }
.level h1, .level h2, .hint, .stem { margin: 0; }
.stem { font-size: 1.2rem; }
.row { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; }
.tray { position: relative; padding: .75rem; border-bottom: 2px solid var(--line); border-radius: 12px; }
.tray.selected .choice { border-color: var(--edge); color: inherit; opacity: 1; }
.answer-note { min-height: 1.6em; text-align: center; font-weight: 700; color: var(--feedback-color); }
.summary { align-items: center; }
.summary svg, progress { width: 100%; }
.summary h2 { margin-bottom: 1rem; }
.summary progress { height: .65rem; }
@media (max-width: 760px) {
  .goals { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .summary, .options { grid-template-columns: 1fr; }
}
@media (max-width: 480px) {
  .goals { grid-template-columns: 1fr; gap: .6rem; }
  .goals .choice { padding: .7rem 1rem; gap: 0; }
}
</style>
