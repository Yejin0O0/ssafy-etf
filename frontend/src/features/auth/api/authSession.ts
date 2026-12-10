// Refresh 쿠키를 공유하는 탭끼리 로그인·가입·재발급 응답을 직렬화한다.
const SESSION_LOCK = 'etf-auth-session'
const SESSION_CHANNEL = 'etf-auth-session-change'
const SESSION_REVISION = 'etf-auth-session-revision'
let localRevision = ''

// 쓰기 실패 때 남아 있던 공유 값은 새 로컬 로그인의 키로 쓰지 않는다.
let unpublishedSharedRevision: string | undefined

function readSharedRevision(): string {
  try {
    return window.localStorage.getItem(SESSION_REVISION) ?? ''
  } catch {
    return ''
  }
}

/** 공유·로컬 변경과 알림 대상 로그인 키를 함께 보관한다. 토큰·회원 정보는 넣지 않는다 */
export function getAuthSessionRevision(): string {
  const shared = readSharedRevision()
  const sessionKey = shared === unpublishedSharedRevision ? localRevision : shared || localRevision
  return JSON.stringify([shared, localRevision, sessionKey])
}

export function markAuthSessionChanged() {
  localRevision = crypto.randomUUID()
  try {
    window.localStorage.setItem(SESSION_REVISION, localRevision)
    unpublishedSharedRevision = undefined
  } catch {
    // 이전 공유 값을 새 로그인으로 오인하지 않되 이후 다른 탭의 공유 변경은 관찰한다.
    unpublishedSharedRevision = readSharedRevision()
  }
}

/** 탭마다 다른 로컬 표식은 제외하고 알림이 대상으로 삼은 로그인만 식별한다 */
export function getAuthSessionKey(revision: string): string {
  const [, , sessionKey] = JSON.parse(revision) as [string, string, string]
  return sessionKey
}

const RESTORE_BLOCKED_SESSION = 'etf-auth-restore-blocked-session'
let locallyBlockedSession: string | undefined

/** 서버 응답과 무관하게 사용자가 끝낸 로그인은 자동 재발급하지 않는다. */
export function blockAuthSessionRestore(revision: string) {
  const key = getAuthSessionKey(revision)
  // 이전 로그인의 늦은 알림이 새 로그인의 차단 표식을 덮어쓰지 않는다.
  if (key !== getAuthSessionKey(getAuthSessionRevision())) return
  try {
    window.localStorage.setItem(RESTORE_BLOCKED_SESSION, key)
  } catch {
    // 저장소가 막힌 경우 이 탭에서는 로그아웃 의도를 유지한다.
    locallyBlockedSession = key
  }
}

export function isAuthSessionRestoreBlocked(): boolean {
  const key = getAuthSessionKey(getAuthSessionRevision())
  try {
    return (
      window.localStorage.getItem(RESTORE_BLOCKED_SESSION) === key || locallyBlockedSession === key
    )
  } catch {
    return locallyBlockedSession === key
  }
}

const listeners = new Set<(loggedOutSession?: string) => void>()
let channel: BroadcastChannel | undefined
let pending: Promise<unknown> = Promise.resolve()

export function withAuthSessionLock<T>(operation: () => Promise<T>): Promise<T> {
  if (navigator.locks) return navigator.locks.request(SESSION_LOCK, operation)

  // Web Locks가 없는 환경에서도 같은 탭의 인증 요청 순서는 지킨다.
  const result = pending.then(operation)
  // 실패는 호출자에게 result로 전달하고 다음 인증 요청이 막히지 않게 한다.
  pending = result.then(
    () => undefined,
    () => undefined,
  )
  return result
}

export function onAuthSessionChange(listener: (loggedOutSession?: string) => void): () => void {
  listeners.add(listener)
  if (!channel && typeof window.BroadcastChannel !== 'undefined') {
    channel = new window.BroadcastChannel(SESSION_CHANNEL)
    channel.onmessage = (event: MessageEvent<unknown>) => {
      if (event.data === 'changed') for (const notify of listeners) notify()
      const data = event.data
      if (
        data &&
        typeof data === 'object' &&
        'type' in data &&
        data.type === 'logout' &&
        'sessionKey' in data &&
        typeof data.sessionKey === 'string'
      ) {
        for (const notify of listeners) notify(data.sessionKey)
      }
    }
  }
  return () => {
    listeners.delete(listener)
    if (listeners.size === 0) {
      channel?.close()
      channel = undefined
    }
  }
}

export function announceAuthSessionChange() {
  // Access 토큰이나 사용자 정보는 다른 탭에도 전달하지 않는다.
  channel?.postMessage('changed')
}

export function announceAuthSessionLogout(revision: string) {
  channel?.postMessage({ type: 'logout', sessionKey: getAuthSessionKey(revision) })
}
