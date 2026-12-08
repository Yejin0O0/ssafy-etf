// Refresh 쿠키를 공유하는 탭끼리 로그인·가입·재발급 응답을 직렬화한다.
const SESSION_LOCK = 'etf-auth-session'
const SESSION_CHANNEL = 'etf-auth-session-change'
const listeners = new Set<() => void>()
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

export function onAuthSessionChange(listener: () => void): () => void {
  listeners.add(listener)
  if (!channel && typeof window.BroadcastChannel !== 'undefined') {
    channel = new window.BroadcastChannel(SESSION_CHANNEL)
    channel.onmessage = (event: MessageEvent<unknown>) => {
      if (event.data === 'changed') for (const notify of listeners) notify()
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
