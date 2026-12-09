// Refresh 쿠키를 공유하는 탭끼리 로그인·가입·재발급 응답을 직렬화한다.
const SESSION_LOCK = 'etf-auth-session'
const SESSION_CHANNEL = 'etf-auth-session-change'
const SESSION_REVISION = 'etf-auth-session-revision'
let localRevision = ''

/** 토큰·회원 정보 없이 쿠키를 교체한 로그인만 식별한다. 채널 메시지 도착을 기다리지 않고 읽는다 */
export function getAuthSessionRevision(): string {
  try {
    return JSON.stringify([window.localStorage.getItem(SESSION_REVISION) ?? '', localRevision])
  } catch {
    return JSON.stringify(['', localRevision])
  }
}

export function markAuthSessionChanged() {
  localRevision = crypto.randomUUID()
  try {
    window.localStorage.setItem(SESSION_REVISION, localRevision)
  } catch {
    // 저장소가 막힌 환경에서도 같은 탭의 로그인 응답 순서는 식별한다.
  }
}

/** 탭마다 다른 로컬 표식은 제외하고 알림이 대상으로 삼은 로그인만 식별한다 */
export function getAuthSessionKey(revision: string): string {
  const [shared, local] = JSON.parse(revision) as [string, string]
  return shared || local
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
