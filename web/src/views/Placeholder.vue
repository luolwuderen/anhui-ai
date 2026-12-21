<template>
  <div class="page-card">
    <h3 class="page-title">{{ route.meta.title || '功能建设中' }}</h3>
    <el-empty description="页面骨架已就绪，业务功能按里程碑逐步接入" />
  </div>
</template>

<script setup lang="ts">
import { useRoute } from 'vue-router'
const route = useRoute()
</script>
