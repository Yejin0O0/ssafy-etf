<script setup lang="ts">
import { useAccountSwitchNavigation } from '@/features/auth'
import { GuestResultTransferDialog } from '@/features/risk-profile'
import BaseToastHost from '@/shared/components/BaseToastHost.vue'

useAccountSwitchNavigation()
</script>

<template>
  <RouterView />
  <GuestResultTransferDialog />
  <BaseToastHost />
</template>
