<script setup lang="ts">
import type { MemberPageResponse } from '../api/memberApi'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import { getCharacterImage, getCharacterTypeName } from '@/shared/format'

defineProps<{
  member: MemberPageResponse
  isLoggedIn: boolean
  pending: boolean
  failed: boolean
}>()
defineEmits<{ follow: [] }>()
</script>

<template>
  <section class="rounded-xl border border-line bg-surface p-6" aria-label="회원 정보">
    <div class="flex items-center gap-4">
      <BaseTooltip :text="getCharacterTypeName(member.profileType)">
        <img
          :src="getCharacterImage(member.profileType)"
          alt="작성자 캐릭터"
          class="h-16 w-16 object-contain"
        />
      </BaseTooltip>
      <h1 class="text-24 font-black text-ink">{{ member.nickname }}</h1>
    </div>
    <div class="mt-4 flex gap-4 text-15 text-ink-label">
      <RouterLink
        :to="`/members/${member.memberId}/followers`"
        class="hover:text-ink hover:underline"
        >팔로워 {{ member.followerCount }}</RouterLink
      >
      <RouterLink
        :to="`/members/${member.memberId}/following`"
        class="hover:text-ink hover:underline"
        >팔로잉 {{ member.followingCount }}</RouterLink
      >
    </div>
    <BaseButton
      v-if="!isLoggedIn || member.following !== null"
      class="mt-4"
      :variant="member.following ? 'secondary' : 'primary'"
      :disabled="pending"
      @click="$emit('follow')"
      >{{ member.following ? '팔로잉' : '팔로우' }}</BaseButton
    >
    <p v-if="failed" role="alert" class="mt-3 text-14 text-caution">잠시 후 다시 시도해 주세요</p>
  </section>
</template>
