<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import PostEditEditor from './PostEditEditor.vue'

const route = useRoute()
const postId = computed(() => Number(route.params.postId))
</script>

<template>
  <PostEditEditor :key="postId" :post-id="postId" />
</template>
