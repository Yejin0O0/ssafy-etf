import { ref, watch, type Ref } from 'vue'
import { useAuthStore } from '@/features/auth'

/**
 * 이 화면을 보는 동안 자동 인증 실패(재발급 실패 등)로 이 탭의 로그인이 지워졌는가 (#153).
 * 이 탭의 로그아웃과 다른 탭을 따라간 로그아웃은 사용자가 끝낸 로그인이라 지워짐으로 보지 않는다.
 * 다시 로그인하면 풀린다
 */
export function useLostLogin(): Readonly<Ref<boolean>> {
  const auth = useAuthStore()
  const lost = ref(false)
  // 로그아웃은 localSessionVersion을 올리고, 다른 탭 따라가기는 isFollowingSession을 켠 채 지운다.
  // 따라가기는 토큰을 지운 뒤에 켜지므로 같은 틱의 변경을 모아 본다(기본 flush)
  let versionWhileLoggedIn = auth.localSessionVersion
  watch(
    () => auth.isLoggedIn,
    (loggedIn, wasLoggedIn) => {
      if (loggedIn) {
        lost.value = false
        versionWhileLoggedIn = auth.localSessionVersion
        return
      }
      if (
        wasLoggedIn &&
        !auth.isFollowingSession &&
        auth.localSessionVersion === versionWhileLoggedIn
      )
        lost.value = true
    },
  )
  return lost
}
