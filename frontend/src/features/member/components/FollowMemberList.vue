<script setup lang="ts">
import type { FollowListKind, FollowMemberListResponse } from '../api/memberApi'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import { getCharacterImage, getCharacterTypeName } from '@/shared/format'

defineProps<{
  data: FollowMemberListResponse | undefined
  isPending: boolean
  isError: boolean
  kind: FollowListKind
}>()
defineEmits<{ retry: [] }>()

const EMPTY_TITLE: Record<FollowListKind, string> = {
  followers: '아직 팔로워가 없어요',
  following: '아직 팔로우한 회원이 없어요',
}
</script>

<template>
  <div v-if="isPending" aria-busy="true" class="grid gap-3 py-4">
    <BaseSkeleton v-for="n in 5" :key="n" shape="text" :lines="1" />
  </div>
  <BaseErrorState v-else-if="isError" @retry="$emit('retry')" />
  <BaseEmptyState v-else-if="!data || data.page.totalCount === 0" :title="EMPTY_TITLE[kind]" />
  <!-- 행에는 팔로우 버튼을 두지 않는다(Next, MVP-C21) -->
  <ul v-else class="rounded-xl border border-line bg-surface" aria-label="회원 목록">
    <li
      v-for="item in data.items"
      :key="item.memberId"
      class="border-b border-line last:border-b-0"
    >
      <RouterLink
        :to="`/members/${item.memberId}`"
        class="flex items-center gap-3 px-5 py-3 hover:bg-page"
      >
        <BaseTooltip :text="getCharacterTypeName(item.profileType)">
          <img
            :src="getCharacterImage(item.profileType)"
            alt="작성자 캐릭터"
            class="h-10 w-10 object-contain"
          />
        </BaseTooltip>
        <span class="text-15 font-semibold text-ink">{{ item.nickname }}</span>
      </RouterLink>
    </li>
  </ul>
</template>
