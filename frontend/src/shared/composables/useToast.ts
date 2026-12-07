import { readonly, ref } from 'vue'

export type ToastAction = { label: string; onClick: () => void }
export type Toast = { id: number; message: string; action?: ToastAction }

const MAX = 3
const toasts = ref<Toast[]>([])
// 멈춘 토스트는 timer가 없고 remaining만 남는다
const timers = new Map<
  number,
  { timer?: ReturnType<typeof setTimeout>; endsAt: number; remaining: number }
>()
let seq = 0

function dismiss(id: number) {
  clearTimeout(timers.get(id)?.timer)
  timers.delete(id)
  toasts.value = toasts.value.filter((t) => t.id !== id)
}

function start(id: number, ms: number) {
  timers.set(id, {
    timer: setTimeout(() => dismiss(id), ms),
    endsAt: Date.now() + ms,
    remaining: ms,
  })
}

/** 읽거나 누르는 동안 멈춘다 (WCAG 2.2.1). BaseToastHost가 hover·focus 때 부른다 */
function pause(id: number) {
  const t = timers.get(id)
  if (!t?.timer) return
  clearTimeout(t.timer)
  timers.set(id, { endsAt: t.endsAt, remaining: Math.max(0, t.endsAt - Date.now()) })
}

function resume(id: number) {
  const t = timers.get(id)
  if (!t || t.timer) return
  start(id, t.remaining)
}

/**
 * 화면 아래 토스트. App.vue에 BaseToastHost를 한 번 두고, 어디서든 useToast().show()로 띄운다.
 * 행동(되돌리기 등)이 있으면 6초, 없으면 4초 뒤에 닫힌다. 마우스를 올리거나 포커스가 있는 동안에는 멈춘다.
 */
export function useToast() {
  function show(message: string, options: { action?: ToastAction; duration?: number } = {}) {
    const id = ++seq
    toasts.value = [...toasts.value, { id, message, action: options.action }]
    while (toasts.value.length > MAX) dismiss(toasts.value[0]!.id)
    start(id, options.duration ?? (options.action ? 6000 : 4000))
    return id
  }

  function runAction(id: number) {
    const toast = toasts.value.find((t) => t.id === id)
    dismiss(id)
    toast?.action?.onClick()
  }

  function clear() {
    for (const t of toasts.value) dismiss(t.id)
  }

  return { toasts: readonly(toasts), show, dismiss, runAction, clear, pause, resume }
}
