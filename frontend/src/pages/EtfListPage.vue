<script setup lang="ts">
import { EtfList, useEtfList } from '@/features/etf'
import AppLayout from '@/shared/components/AppLayout.vue'

const NAV = [{ to: '/community', label: '커뮤니티' }]
const { data, isPending, isError, refetch } = useEtfList()
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <h1 class="mb-4 text-24 font-black text-ink">ETF 목록</h1>
    <EtfList :data="data" :is-pending="isPending" :is-error="isError" @retry="refetch()" />
  </AppLayout>
</template>
