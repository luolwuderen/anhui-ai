import type { Directive } from 'vue'
import { useUserStore } from '@/stores/user'

/**
 * 按钮级权限：v-perm="'system:user:create'" 或 v-perm="['a', 'b']"（满足任一即可）。
 * 无权限时直接移除元素。
 */
export const permission: Directive<HTMLElement, string | string[]> = {
  mounted(el, binding) {
    const required = Array.isArray(binding.value) ? binding.value : [binding.value]
    const { perms } = useUserStore()
    if (!required.some((perm) => perms.includes(perm))) {
      el.parentNode?.removeChild(el)
    }
  }
}
