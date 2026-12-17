<script setup lang="ts">
import { getCharacterImage, getCharacterTypeName } from '@/shared/format'

// 글·댓글의 작성자 닉네임 + 작성자 캐릭터(MVP-C10). 누르면 그 회원의 회원 페이지(MVP-C17)로 간다.
// 탈퇴한 회원은 회원 ID가 없어 링크를 만들지 않는다
defineProps<{
  memberId: number | null | undefined
  nickname: string | null | undefined
  characterType: string | null | undefined
  /** 닉네임을 굵게 보여준다(댓글) */
  emphasis?: boolean
}>()
</script>

<template>
  <!-- relative: 글 목록 행을 덮는 글 링크(after) 위에 작성자 링크를 올린다 -->
  <RouterLink
    v-if="memberId != null && nickname != null"
    :to="`/members/${memberId}`"
    class="relative flex items-center gap-2 hover:text-ink hover:underline focus-visible:outline-2 focus-visible:outline-focus"
  >
    <!-- 결과 없음이면 peek 캐릭터 -->
    <img
      :src="getCharacterImage(characterType)"
      :title="getCharacterTypeName(characterType)"
      alt=""
      aria-hidden="true"
      class="size-5 flex-none rounded-full object-cover"
    />
    <span :class="emphasis && 'font-bold text-ink-body'">{{ nickname }}</span>
  </RouterLink>
  <!-- 회원 ID가 빠진 응답이면 닉네임만 링크 없이 보여준다 -->
  <span v-else-if="nickname != null" class="flex items-center gap-2">
    <img
      :src="getCharacterImage(characterType)"
      :title="getCharacterTypeName(characterType)"
      alt=""
      aria-hidden="true"
      class="size-5 flex-none rounded-full object-cover"
    />
    <span :class="emphasis && 'font-bold text-ink-body'">{{ nickname }}</span>
  </span>
  <span v-else class="flex items-center gap-2">
    <!-- 탈퇴한 회원: 빈 회색 원. 눌러도 반응하지 않는다(글 목록에서는 행의 글 링크로 간다) -->
    <span
      data-testid="withdrawn-avatar"
      class="size-5 flex-none rounded-full bg-sunken"
      aria-hidden="true"
    />
    <span :class="emphasis && 'font-bold text-ink-body'">탈퇴한 회원</span>
  </span>
</template>
