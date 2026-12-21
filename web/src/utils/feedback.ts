let wrap: HTMLElement | null = null

/** 原型同款轻提示：顶部居中浮层，2.4s 自动消失 */
export function toast(message: string, kind: 'ok' | 'err' | 'warn' = 'ok') {
  if (!wrap || !document.body.contains(wrap)) {
    wrap = document.createElement('div')
    wrap.className = 'toast-wrap'
    document.body.appendChild(wrap)
  }
  const el = document.createElement('div')
  el.className = `toast ${kind}`
  el.textContent = message
  wrap.appendChild(el)
  window.setTimeout(() => el.remove(), 2400)
}
