import type { SubmitEntry } from './submitRequest'

/**
 * 로그인이 지워져 [로그인 후 진행]을 고른 시도 (#190). 로그인하고 /test로 돌아오면 이 시도로 이어간다.
 * 카카오 로그인은 앱을 새로 띄우므로 같은 탭의 sessionStorage에 둔다. 읽기·쓰기는 이 모듈만 한다
 */
export type PausedAttempt = {
  attemptId: string
  questionVersion: number
  /** 문항 ID → 고른 선택지 ID */
  answers: Record<string, string>
  /** 떠날 때 보던 문항 순서(0부터) */
  index: number
  entry: SubmitEntry
}

const STORAGE_KEY = 'riskProfile.pausedAttempt'

// 쓰기에 실패하면 던진다
export function savePausedAttempt(attempt: PausedAttempt) {
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(attempt))
}

/** 남겨 둔 시도를 꺼내고 지운다. 한 번만 이어간다. 없거나 깨졌거나 저장소가 막혔으면 없음이다 */
export function takePausedAttempt(): PausedAttempt | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    sessionStorage.removeItem(STORAGE_KEY)
    const value: unknown = JSON.parse(raw)
    return isPausedAttempt(value) ? value : null
  } catch (error) {
    console.error(error)
    return null
  }
}

function isPausedAttempt(value: unknown): value is PausedAttempt {
  if (typeof value !== 'object' || value === null) return false
  const v = value as Record<string, unknown>
  return (
    typeof v.attemptId === 'string' &&
    typeof v.questionVersion === 'number' &&
    Number.isInteger(v.index) &&
    (v.index as number) >= 0 &&
    isAnswers(v.answers) &&
    isEntry(v.entry)
  )
}

function isAnswers(value: unknown) {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) return false
  return Object.values(value).every((optionId) => typeof optionId === 'string')
}

function isEntry(value: unknown) {
  if (typeof value !== 'object' || value === null) return false
  const e = value as Record<string, unknown>
  return (
    (e.entryPath === 'home' || e.entryPath === 'share') &&
    (e.channel === null || e.channel === 'share' || e.channel === 'copy')
  )
}
