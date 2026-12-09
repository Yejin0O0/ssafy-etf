<script setup lang="ts">
import { useAccountSwitchNavigation } from '@/features/auth'
import BaseToastHost from '@/shared/components/BaseToastHost.vue'

useAccountSwitchNavigation()
</script>

<template>
  <RouterView />
  <BaseToastHost />
</template>
