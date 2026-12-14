<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { PostEditEditor } from '@/features/community'

const route = useRoute()
// 게시글 ID가 바뀌면(같은 화면으로 다른 글 수정) 편집기를 새로 만들어 이전 글의 입력·저장 상태를 버린다
const postId = computed(() => Number(route.params.postId))
</script>

<template>
  <PostEditEditor :key="postId" :post-id="postId" />
</template>
