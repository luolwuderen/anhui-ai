<template>
  <div v-if="visible" class="pwd-mask">
    <div class="pwd-modal">
      <div class="pwd-head">
        <span>修改登录口令</span>
        <span v-if="allowClose" class="pwd-x" @click="close">✕</span>
      </div>
      <div class="pwd-body">
        <div v-if="forced" class="pwd-tip">首次登录或口令已过期，请先修改口令后再使用系统。</div>
        <div class="pwd-field">
          <label>原口令</label>
          <input v-model="form.oldPassword" type="password" placeholder="请输入原口令" />
        </div>
        <div class="pwd-field">
          <label>新口令</label>
          <input v-model="form.newPassword" type="password" placeholder="请输入新口令" />
        </div>
        <div class="pwd-field">
          <label>确认新口令</label>
          <input v-model="form.confirm" type="password" placeholder="请再次输入新口令" @keyup.enter="submit" />
        </div>
        <div v-if="error" class="pwd-err">{{ error }}</div>
        <div class="pwd-hint">口令长度不少于 {{ minLength }} 位；{{ complexityHint }}</div>
      </div>
      <div class="pwd-foot">
        <button v-if="allowClose" class="pwd-btn ghost" @click="close">取消</button>
        <button class="pwd-btn primary" :disabled="loading" @click="submit">
          {{ loading ? '提交中…' : '确认修改' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { changePassword } from '@/api/auth'

const emit = defineEmits<{ (e: 'changed'): void }>()

const visible = ref(false)
const forced = ref(false)
const allowClose = ref(true)
const loading = ref(false)
const error = ref('')
const minLength = ref(8)
const complexity = ref('THREE_OF_FOUR')
const form = reactive({ oldPassword: '', newPassword: '', confirm: '' })

const complexityHint = computed(() => {
  if (complexity.value === 'ALL_FOUR') {
    return '须同时包含大写字母、小写字母、数字与特殊字符'
  }
  if (complexity.value === 'LENGTH_ONLY') {
    return '仅校验口令长度'
  }
  return '须包含大写字母、小写字母、数字、特殊字符中的至少三类'
})

function open(options?: { forced?: boolean; minLength?: number; complexity?: string }) {
  forced.value = !!options?.forced
  allowClose.value = !forced.value
  minLength.value = options?.minLength || 8
  complexity.value = options?.complexity || 'THREE_OF_FOUR'
  form.oldPassword = ''
  form.newPassword = ''
  form.confirm = ''
  error.value = ''
  visible.value = true
}

function close() {
  if (!allowClose.value) {
    return
  }
  visible.value = false
}

async function submit() {
  error.value = ''
  if (!form.oldPassword) {
    error.value = '请输入原口令'
    return
  }
  if (!form.newPassword) {
    error.value = '请输入新口令'
    return
  }
  if (form.newPassword !== form.confirm) {
    error.value = '两次输入的新口令不一致'
    return
  }
  loading.value = true
  try {
    await changePassword(form.oldPassword, form.newPassword)
    visible.value = false
    emit('changed')
  } catch (e: any) {
    error.value = e?.message || '口令修改失败'
  } finally {
    loading.value = false
  }
}

defineExpose({ open, close })
</script>

<style scoped>
.pwd-mask {
  position: fixed;
  inset: 0;
  z-index: 980;
  background: rgba(6, 20, 36, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
}
.pwd-modal {
  width: 440px;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 24px 60px rgba(6, 24, 42, 0.35);
  overflow: hidden;
}
.pwd-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px;
  border-bottom: 1px solid #e9eef5;
  font-size: 15px;
  font-weight: 600;
  color: #12263f;
}
.pwd-x {
  cursor: pointer;
  color: #8fa0b3;
}
.pwd-body {
  padding: 18px;
}
.pwd-tip {
  margin-bottom: 12px;
  padding: 8px 10px;
  border: 1px solid #f2dfb6;
  border-radius: 4px;
  background: #fdf8ec;
  color: #8a6116;
  font-size: 12px;
  line-height: 1.6;
}
.pwd-field {
  margin-bottom: 12px;
}
.pwd-field label {
  display: block;
  margin-bottom: 6px;
  font-size: 12.5px;
  color: #41546b;
}
.pwd-field input {
  width: 100%;
  height: 40px;
  border: 1px solid #d3dde8;
  border-radius: 4px;
  padding: 0 11px;
  font-size: 13px;
  font-family: inherit;
  outline: none;
  background: #fcfdfe;
}
.pwd-field input:focus {
  border-color: #185fa5;
  background: #fff;
}
.pwd-err {
  margin-bottom: 10px;
  padding: 7px 10px;
  border: 1px solid #fbd5d5;
  border-radius: 4px;
  background: #fef2f2;
  color: #a32d2d;
  font-size: 12px;
}
.pwd-hint {
  font-size: 11.5px;
  color: #7c8b9d;
  line-height: 1.6;
}
.pwd-foot {
  display: flex;
  justify-content: flex-end;
  gap: 9px;
  padding: 12px 18px;
  border-top: 1px solid #eef2f7;
  background: #f8fafc;
}
.pwd-btn {
  border: none;
  border-radius: 5px;
  padding: 8px 18px;
  font-size: 12.5px;
  cursor: pointer;
  font-family: inherit;
}
.pwd-btn.ghost {
  background: #fff;
  border: 1px solid #d3dde8;
  color: #41546b;
}
.pwd-btn.primary {
  background: #185fa5;
  color: #fff;
}
.pwd-btn:disabled {
  opacity: 0.8;
  cursor: default;
}
</style>
