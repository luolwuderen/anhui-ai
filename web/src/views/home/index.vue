<template>
  <SystemWorkbench v-if="adminRole === 'SYS_ADMIN'" />
  <SecurityWorkbench v-else-if="adminRole === 'SEC_ADMIN'" />
  <AuditWorkbench v-else-if="adminRole === 'AUDIT_ADMIN'" />
  <BizHome v-else />
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useUserStore } from '@/stores/user'
import BizHome from './BizHome.vue'
import SystemWorkbench from './SystemWorkbench.vue'
import SecurityWorkbench from './SecurityWorkbench.vue'
import AuditWorkbench from './AuditWorkbench.vue'

const ADMIN_ROLES = ['SYS_ADMIN', 'SEC_ADMIN', 'AUDIT_ADMIN']

const store = useUserStore()

const adminRole = computed(() => {
  const roles = store.roles || []
  return ADMIN_ROLES.find((code) => roles.includes(code)) || ''
})
</script>
