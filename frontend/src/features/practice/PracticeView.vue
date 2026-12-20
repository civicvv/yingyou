<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useIdentityStore } from '@/features/account/identity'
import { ApiError } from '@/shared/api/client'
import { newRequestId } from '@/shared/api/requestId'
import { useCorrectSound } from '@/shared/useCorrectSound'
import {
  checkWord,
  fetchPracticeSession,
  sendCommand,
  type PracticeAction,
  type PracticeSessionView,
} from './api'

const props = defineProps<{ sessionId: string }>()

const router = useRouter()
const identity = useIdentityStore()
const correctSound = useCorrectSound()
const { kind } = storeToRefs(identity)

const session = ref<PracticeSessionView | null>(null)
const slotValues = ref<string[]>([])
const wordStatuses = ref<Record<number, 'matched' | 'wrong' | undefined>>({})
const activeSlot = ref(0)
const slotRefs = ref<Record<number, HTMLInputElement | null>>({})
const loading = ref(true)
const submitting = ref(false)
const submittingAction = ref<PracticeAction | null>(null)
const error = ref<string | null>(null)
const notice = ref<string | null>(null)
const isComposing = ref(false)
const mismatchDismissed = ref(false)

const nextButton = ref<HTMLButtonElement | null>(null)

let wordCheckSequence = 0
const pendingWordChecks = new Map<number, number>()
let pendingRetry: { action: PracticeAction; text: string; wordIndex: number | null; requestId: string } | null =
  null

const currentItem = computed(() => session.value?.currentItem ?? null)
const clozeParts = computed(() => currentItem.value?.cloze ?? [])
const blankWords = computed(() =>
  clozeParts.value.flatMap((part) => (part.kind === 'BLANK' ? part.words : [])),
)
const feedback = computed(() => session.value?.feedback ?? null)
const terminated = computed(() => currentItem.value !== null && currentItem.value.status !== 'OPEN')
const completed = computed(() => session.value?.status === 'COMPLETED')
const answer = computed(() => slotValues.value.map((value) => value.trim()).join(' ').trim())
const hasInput = computed(() => answer.value.length > 0)
const progressPercent = computed(() => {
  if (!session.value || session.value.total === 0) {
    return 0
  }
  return Math.min(100, (session.value.position / session.value.total) * 100)
})

const activeMismatch = computed(() => {
  const viewFeedback = feedback.value
  if (viewFeedback && viewFeedback.matchedCount !== null && !mismatchDismissed.value) {
    return {
      matched: viewFeedback.matchedCount,
      index: viewFeedback.firstMismatchIndex,
      type: viewFeedback.differenceType,
    }
  }
  return { matched: 0, index: null, type: null }
})

const detailNote = computed(() => {
  const viewFeedback = feedback.value
  if (!viewFeedback || terminated.value || mismatchDismissed.value) {
    return null
  }
  if (viewFeedback.matchedCount === null) {
    return null
  }
  return mismatchLabel(viewFeedback.firstMismatchIndex, viewFeedback.differenceType)
})

const wrongWordCount = computed(
  () => Object.values(wordStatuses.value).filter((status) => status === 'wrong').length,
)
const allWordsMatched = computed(
  () =>
    blankWords.value.length > 0 &&
    blankWords.value.every((_, index) => wordStatuses.value[index] === 'matched'),
)

const statusMessage = computed(() => {
  if (!session.value) {
    return ''
  }
  if (terminated.value) {
    if (currentItem.value?.status === 'PASSED_INDEPENDENT') {
      return '回答正确，本题独立完成。'
    }
    if (currentItem.value?.status === 'PASSED_ASSISTED') {
      return '回答正确，本题记为辅助完成。'
    }
    if (currentItem.value?.status === 'SKIPPED') {
      return '已跳过本题。'
    }
  }
  if (detailNote.value) {
    return `和目标表达还不一致，${detailNote.value}`
  }
  if (feedback.value?.answer && !terminated.value) {
    return '已公布参考答案，可以继续修改作答。'
  }
  if (feedback.value?.hint) {
    return `已使用提示：${feedback.value.hint}。本题答对将记为辅助完成。`
  }
  if (wrongWordCount.value > 0) {
    return '有单词拼写不对，请修改后再检查。'
  }
  if (allWordsMatched.value) {
    return '单词都拼对了，点击「检查」或按 Enter 提交。'
  }
  return ''
})

const primaryActionLabel = computed(() => {
  if (session.value && session.value.position >= session.value.total) {
    return '查看本节结果'
  }
  return '下一题'
})

onMounted(async () => {
  try {
    await identity.ensureGuest()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法建立学习身份'
    loading.value = false
    return
  }
  await loadInitial()
})

watch(
  slotValues,
  (values) => {
    const item = currentItem.value
    if (!item || item.status !== 'OPEN') {
      return
    }
    sessionStorage.setItem(draftKey(item.id), JSON.stringify(values))
  },
  { deep: true },
)

async function loadInitial() {
  loading.value = true
  error.value = null
  try {
    const view = await fetchPracticeSession(props.sessionId)
    if (view.status === 'COMPLETED') {
      await router.replace({ name: 'practice-result', params: { sessionId: props.sessionId } })
      return
    }
    applyView(view)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法读取练习会话'
  } finally {
    loading.value = false
  }
}

function applyView(view: PracticeSessionView) {
  const previousItemId = session.value?.currentItem?.id ?? null
  session.value = view

  if (view.status === 'COMPLETED') {
    return
  }

  const item = view.currentItem
  if (!item) {
    return
  }

  if (item.id !== previousItemId) {
    if (previousItemId) {
      sessionStorage.removeItem(draftKey(previousItemId))
    }
    restoreDraft(item.id, item.blankWordCount)
    wordStatuses.value = {}
    pendingWordChecks.clear()
    wordCheckSequence += 1
    mismatchDismissed.value = false
    pendingRetry = null
    nextTick(() => {
      if (item.status === 'OPEN') {
        focusSlot(activeSlot.value)
      } else {
        nextButton.value?.focus()
      }
    })
    return
  }

  if (item.status !== 'OPEN') {
    nextTick(() => nextButton.value?.focus())
  }
}

function draftKey(itemId: string) {
  return `yingyou:practice:${props.sessionId}:${itemId}`
}

function mismatchLabel(index: number | null, type: string | null) {
  if (index === null) {
    return ''
  }
  const position = index + 1
  if (type === 'MISSING') {
    return `第 ${position} 个空词附近缺少内容`
  }
  if (type === 'EXTRA') {
    return `第 ${position} 个空词可能多余`
  }
  return `第 ${position} 个空词可能拼错`
}

function slotState(index: number) {
  const status = wordStatuses.value[index]
  if (status === 'matched') {
    return 'matched'
  }
  if (status === 'wrong') {
    return 'fix'
  }
  const mismatch = activeMismatch.value
  if (index === mismatch.index) {
    return 'fix'
  }
  if (index === activeSlot.value) {
    return 'active'
  }
  if (mismatch.index !== null && index > mismatch.index) {
    return 'pending'
  }
  if (index < mismatch.matched) {
    return 'matched'
  }
  return 'pending'
}

function slotWidth(index: number) {
  const length = blankWords.value[index]?.length ?? 4
  return `${Math.min(Math.max(length + 1.5, 3.5), 26)}ch`
}

function setSlotRef(index: number, element: unknown) {
  slotRefs.value[index] = (element as HTMLInputElement | null) ?? null
}

function focusSlot(index: number) {
  const total = Math.max(0, blankWords.value.length)
  const target = Math.max(0, Math.min(index, Math.max(0, total - 1)))
  activeSlot.value = target
  nextTick(() => {
    const element = slotRefs.value[target]
    element?.focus()
    element?.setSelectionRange(element.value.length, element.value.length)
  })
}

function setActiveSlot(index: number) {
  activeSlot.value = index
}

function firstEmptySlot() {
  const index = slotValues.value.findIndex((value) => !value.trim())
  return index < 0 ? 0 : index
}

function restoreDraft(itemId: string, count: number) {
  const raw = sessionStorage.getItem(draftKey(itemId))
  let words: string[] = []
  if (raw) {
    try {
      const parsed = JSON.parse(raw)
      if (Array.isArray(parsed)) {
        words = parsed.map((value) => String(value ?? ''))
      } else {
        words = String(parsed).split(/\s+/)
      }
    } catch {
      words = raw.split(/\s+/)
    }
  }
  words = words.slice(0, count)
  while (words.length < count) {
    words.push('')
  }
  slotValues.value = words
  activeSlot.value = firstEmptySlot()
}

function clearWordStatus(index: number) {
  if (wordStatuses.value[index] === undefined) {
    return
  }
  const next = { ...wordStatuses.value }
  delete next[index]
  wordStatuses.value = next
}

function invalidateWordCheck(index: number) {
  pendingWordChecks.set(index, ++wordCheckSequence)
}

function nextSlotIndex(from: number) {
  const total = blankWords.value.length
  for (let index = from + 1; index < total; index++) {
    if (wordStatuses.value[index] !== 'matched') {
      return index
    }
  }
  for (let index = 0; index < total; index++) {
    if (index !== from && wordStatuses.value[index] !== 'matched') {
      return index
    }
  }
  return null
}

async function verifyWord(index: number, text: string) {
  const view = session.value
  const item = currentItem.value
  const normalized = text.trim()
  if (!view || !item || item.status !== 'OPEN' || submitting.value || !normalized || isComposing.value) {
    return
  }
  const sequence = ++wordCheckSequence
  pendingWordChecks.set(index, sequence)
  try {
    const result = await checkWord(props.sessionId, {
      revision: view.revision,
      itemId: item.id,
      wordIndex: index,
      text: normalized,
    })
    if (pendingWordChecks.get(index) !== sequence) {
      return
    }
    if (!session.value || session.value.revision !== view.revision || currentItem.value?.id !== item.id) {
      return
    }
    if ((slotValues.value[index] ?? '').trim() !== normalized) {
      return
    }
    const next = { ...wordStatuses.value }
    next[index] = result.correct ? 'matched' : 'wrong'
    wordStatuses.value = next
    if (result.correct) {
      const nextIndex = nextSlotIndex(index)
      if (nextIndex !== null) {
        focusSlot(nextIndex)
      }
    }
  } catch {
    // 单词预检失败不阻塞输入，提交时仍会整题校验。
  }
}

function distributeWords(startIndex: number, text: string) {
  const words = text.trim().split(/\s+/).filter(Boolean)
  if (words.length === 0) {
    slotValues.value[startIndex] = ''
    clearWordStatus(startIndex)
    focusSlot(startIndex)
    return
  }
  const nextStatuses = { ...wordStatuses.value }
  const filled: number[] = []
  let cursor = startIndex
  for (const word of words) {
    if (cursor >= blankWords.value.length) {
      break
    }
    slotValues.value[cursor] = word
    delete nextStatuses[cursor]
    filled.push(cursor)
    cursor += 1
  }
  wordStatuses.value = nextStatuses
  mismatchDismissed.value = true
  focusSlot(Math.min(cursor, Math.max(0, blankWords.value.length - 1)))
  for (const filledIndex of filled) {
    const value = slotValues.value[filledIndex] ?? ''
    const expectedLength = blankWords.value[filledIndex]?.length ?? 0
    if (expectedLength > 0 && value.trim().length >= expectedLength) {
      void verifyWord(filledIndex, value)
    }
  }
}

function onSlotInput(index: number, event: Event) {
  const input = event.target as HTMLInputElement
  const raw = input.value
  activeSlot.value = index
  mismatchDismissed.value = true
  if (/\s/.test(raw)) {
    distributeWords(index, raw)
    return
  }
  slotValues.value[index] = raw
  clearWordStatus(index)
  const expectedLength = blankWords.value[index]?.length ?? 0
  if (isComposing.value) {
    invalidateWordCheck(index)
    return
  }
  if (expectedLength > 0 && raw.trim().length >= expectedLength) {
    void verifyWord(index, raw)
  } else {
    invalidateWordCheck(index)
  }
}

function onSlotBlur(index: number) {
  const value = slotValues.value[index] ?? ''
  if (!value.trim() || wordStatuses.value[index] || isComposing.value) {
    return
  }
  const expectedLength = blankWords.value[index]?.length ?? 0
  if (expectedLength > 0 && value.trim().length >= expectedLength) {
    void verifyWord(index, value)
  }
}

function onBackspace(index: number, event: KeyboardEvent) {
  if (!slotValues.value[index]?.trim() && index > 0) {
    event.preventDefault()
    focusSlot(index - 1)
  }
}

function onPaste(index: number, event: ClipboardEvent) {
  const text = event.clipboardData?.getData('text') ?? ''
  if (!text) {
    return
  }
  event.preventDefault()
  distributeWords(index, text)
}

function onCompositionStart() {
  isComposing.value = true
  invalidateWordCheck(activeSlot.value)
}

function onCompositionEnd(index: number) {
  isComposing.value = false
  activeSlot.value = index
  const value = slotValues.value[index] ?? ''
  const expectedLength = blankWords.value[index]?.length ?? 0
  if (expectedLength > 0 && value.trim().length >= expectedLength) {
    void verifyWord(index, value)
  }
}

function onEnter(event: KeyboardEvent) {
  if (event.repeat || event.isComposing || isComposing.value) {
    return
  }
  if (terminated.value || submitting.value) {
    return
  }
  void submit()
}

async function submit() {
  if (!answer.value.trim() || slotValues.value.some((value) => !value.trim())) {
    notice.value = '请先填写所有空白处的单词'
    focusSlot(firstEmptySlot())
    return
  }
  await runCommand('SUBMIT', answer.value)
}

async function askHint() {
  await runCommand('HINT', undefined, activeSlot.value)
}

async function revealAnswer() {
  await runCommand('REVEAL')
}

async function skipItem() {
  await runCommand('SKIP')
}

async function goNext() {
  await runCommand('NEXT')
}

async function runCommand(action: PracticeAction, text?: string, wordIndex?: number) {
  const view = session.value
  const item = currentItem.value
  if (!view || !item || submitting.value) {
    return
  }

  submitting.value = true
  if (action === 'SUBMIT') correctSound.prepare()
  submittingAction.value = action
  notice.value = null
  error.value = null
  pendingWordChecks.clear()
  wordCheckSequence += 1

  try {
    const requestId = requestIdFor(action, text, wordIndex)
    const result = await sendCommand(props.sessionId, {
      requestId,
      revision: view.revision,
      itemId: item.id,
      action,
      text,
      wordIndex: action === 'HINT' ? wordIndex : undefined,
    })
    pendingRetry = null

    if (action === 'SUBMIT' && result.session.currentItem?.status === 'OPEN') {
      mismatchDismissed.value = false
      wordStatuses.value = {}
    }

    applyView(result.session)
    const graded = result.session.currentItem
    if (action === 'SUBMIT' && item.status === 'OPEN' && graded?.id === item.id &&
        (graded.status === 'PASSED_INDEPENDENT' || graded.status === 'PASSED_ASSISTED')) {
      correctSound.play()
    }

    if (result.session.status === 'COMPLETED') {
      await router.push({ name: 'practice-result', params: { sessionId: props.sessionId } })
      return
    }

    if (result.session.currentItem?.status === 'OPEN') {
      if (action === 'HINT' || action === 'REVEAL') {
        focusSlot(activeSlot.value)
      } else if (action === 'SUBMIT') {
        const mismatch = result.session.feedback?.firstMismatchIndex
        focusSlot(mismatch ?? activeSlot.value)
      }
    }
  } catch (cause) {
    if (cause instanceof ApiError && cause.status === 409) {
      pendingRetry = null
      await reloadLatest('练习进度已更新，已为你刷新到最新状态。')
    } else if (cause instanceof ApiError) {
      error.value = cause.message
    } else {
      notice.value = '网络异常，输入已保留，可再次点击按钮重试提交。'
    }
  } finally {
    submitting.value = false
    submittingAction.value = null
  }
}

function requestIdFor(action: PracticeAction, text?: string, wordIndex?: number) {
  const normalizedText = text ?? ''
  const normalizedIndex = action === 'HINT' && wordIndex !== undefined ? wordIndex : null
  if (
    pendingRetry &&
    pendingRetry.action === action &&
    pendingRetry.text === normalizedText &&
    pendingRetry.wordIndex === normalizedIndex
  ) {
    return pendingRetry.requestId
  }
  const requestId = newRequestId()
  pendingRetry = { action, text: normalizedText, wordIndex: normalizedIndex, requestId }
  return requestId
}

async function reloadLatest(message: string) {
  try {
    const view = await fetchPracticeSession(props.sessionId)
    if (view.status === 'COMPLETED') {
      await router.replace({ name: 'practice-result', params: { sessionId: props.sessionId } })
      return
    }
    applyView(view)
    notice.value = message
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法读取最新练习进度'
  }
}
</script>

<template>
  <section class="page practice-page">
    <RouterLink
      class="back-link"
      :to="session?.courseId ? `/courses/${session.courseId}` : '/courses'"
    >
      返回课程
    </RouterLink>

    <p v-if="loading" class="notice">正在读取练习进度…</p>
    <p v-else-if="error" class="notice notice-error">{{ error }}</p>
    <p v-else-if="completed" class="notice">本节已完成。</p>

    <template v-else-if="session && currentItem">
      <header class="practice-header">
        <div>
          <p class="eyebrow">{{ session.lessonTitle ?? '整句练习' }}</p>
          <h1>第 {{ session.position }} / {{ session.total }} 题</h1>
        </div>
        <span v-if="kind === 'GUEST'" class="identity-text">访客练习</span>
      </header>
      <div class="progress-track" aria-hidden="true">
        <span class="progress-fill" :style="{ width: progressPercent + '%' }"></span>
      </div>

      <article class="prompt-card">
        <p class="prompt-zh">{{ currentItem.promptZh }}</p>
        <p v-if="currentItem.contextZh" class="prompt-context">{{ currentItem.contextZh }}</p>
      </article>

      <div class="typing-area">
        <div class="typing-header">
          <label class="typing-label">补全下面句子中空出的英文短语</label>
          <span v-if="blankWords.length" class="slot-progress">
            第 {{ Math.min(activeSlot + 1, blankWords.length) }} / {{ blankWords.length }} 词
          </span>
        </div>

        <div class="cloze-line">
          <template v-for="(part, partIndex) in clozeParts" :key="partIndex">
            <span v-if="part.kind === 'TEXT'" class="cloze-text">{{ part.text }}</span>
            <span v-else class="cloze-blank">
              <template v-for="word in part.words" :key="word.wordIndex">
                <span class="cloze-word">
                  <input
                    :ref="(element) => setSlotRef(word.wordIndex, element)"
                    :value="slotValues[word.wordIndex] ?? ''"
                    class="slot-input"
                    :class="`slot--${slotState(word.wordIndex)}`"
                    :style="{ width: slotWidth(word.wordIndex) }"
                    type="text"
                    autocomplete="off"
                    autocorrect="off"
                    autocapitalize="off"
                    spellcheck="false"
                    enterkeyhint="next"
                    :disabled="terminated"
                    :aria-label="`第 ${word.wordIndex + 1} 个空词`"
                    :aria-current="word.wordIndex === activeSlot ? 'true' : undefined"
                    @focus="setActiveSlot(word.wordIndex)"
                    @input="onSlotInput(word.wordIndex, $event)"
                    @blur="onSlotBlur(word.wordIndex)"
                    @keydown.space.prevent
                    @keydown.backspace="onBackspace(word.wordIndex, $event)"
                    @keydown.enter.prevent="onEnter"
                    @compositionstart="onCompositionStart"
                    @compositionend="onCompositionEnd(word.wordIndex)"
                    @paste.prevent="onPaste(word.wordIndex, $event)"
                  />
                  <span v-if="word.trailing" class="cloze-punctuation">{{ word.trailing }}</span>
                </span>
              </template>
            </span>
          </template>
        </div>

        <p class="typing-hint">
          每打完一个词会自动判断对错并跳到下一空，不需要按空格；全部填完后按 Enter 或点击「检查」提交。
        </p>

        <p class="feedback-note" :class="{ 'feedback-note--error': Boolean(detailNote) }" aria-live="polite">
          {{ statusMessage }}
        </p>
        <p v-if="notice" class="notice notice-inline">{{ notice }}</p>
      </div>

      <div v-if="!terminated" class="action-row">
        <button
          type="button"
          class="button"
          :disabled="submitting || !hasInput"
          @click="submit"
        >
          {{ submitting && submittingAction === 'SUBMIT' ? '正在检查…' : '检查' }}
        </button>
        <button
          type="button"
          class="button button-ghost"
          :disabled="submitting || currentItem.hintUsed"
          @click="askHint"
        >
          {{ currentItem.hintUsed ? '已用提示' : '给个提示' }}
        </button>
        <button
          type="button"
          class="button button-ghost"
          :disabled="submitting || currentItem.answerRevealed"
          @click="revealAnswer"
        >
          {{ currentItem.answerRevealed ? '已看答案' : '看参考答案' }}
        </button>
        <button
          type="button"
          class="button button-quiet"
          :disabled="submitting"
          @click="skipItem"
        >
          跳过
        </button>
      </div>

      <section v-if="feedback?.hint && !terminated" class="hint-box">
        <span class="hint-label">提示词</span>
        <strong>{{ feedback.hint }}</strong>
      </section>

      <section v-if="feedback?.answer" class="explanation-card">
        <p class="explanation-label">
          {{ terminated ? '参考答案与讲解' : '参考答案' }}
        </p>
        <p class="answer-en">{{ feedback.answer }}</p>
        <p v-if="feedback.explanationZh" class="explanation-zh">{{ feedback.explanationZh }}</p>

        <ul v-if="feedback.explanationSegments?.length" class="segment-list">
          <li v-for="(segment, index) in feedback.explanationSegments" :key="index" class="segment">
            <span class="segment-en">{{ segment.text }}</span>
            <span class="segment-gloss">{{ segment.gloss }}</span>
          </li>
        </ul>

        <div v-if="feedback.grammarTags?.length" class="tag-row">
          <span v-for="tag in feedback.grammarTags" :key="tag" class="tag">{{ tag }}</span>
        </div>

        <p v-if="feedback.nextPreview" class="next-preview">
          下一题：{{ feedback.nextPreview.promptZh }}
        </p>

        <p v-if="terminated" class="session-progress">
          本节已处理 {{ session.position }} / {{ session.total }} 题
        </p>

        <button
          v-if="terminated"
          ref="nextButton"
          type="button"
          class="button"
          :disabled="submitting"
          @click="goNext"
        >
          {{ submitting && submittingAction === 'NEXT' ? '正在进入…' : primaryActionLabel }}
        </button>
      </section>

      <section v-else-if="terminated" class="explanation-card">
        <p class="explanation-label">本题已结束</p>
        <button
          ref="nextButton"
          type="button"
          class="button"
          :disabled="submitting"
          @click="goNext"
        >
          {{ submitting && submittingAction === 'NEXT' ? '正在进入…' : primaryActionLabel }}
        </button>
      </section>
    </template>
  </section>
</template>
