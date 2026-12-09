import { onScopeDispose, ref, watch, type Ref } from 'vue'

/**
 * 목록 끝 표지(target)가 화면에 들어와 있는지 지켜본다 (MVP-L02 무한 스크롤).
 * 표지가 바뀌면 새 표지를 지켜보고, 없어지면 닿지 않은 것으로 본다
 */
export function useListEndReached(target: Ref<HTMLElement | null | undefined>) {
  const reached = ref(false)
  let observer: IntersectionObserver | undefined

  function stop() {
    observer?.disconnect()
    observer = undefined
    reached.value = false
  }

  watch(
    target,
    (element) => {
      stop()
      if (!element || typeof IntersectionObserver === 'undefined') return
      // 표지가 화면 아래에 닿기 조금 전부터 다음 페이지를 불러온다
      observer = new IntersectionObserver(
        ([entry]) => {
          reached.value = entry?.isIntersecting ?? false
        },
        { rootMargin: '0px 0px 400px 0px' },
      )
      observer.observe(element)
    },
    { immediate: true, flush: 'post' },
  )
  onScopeDispose(stop)

  return reached
}
