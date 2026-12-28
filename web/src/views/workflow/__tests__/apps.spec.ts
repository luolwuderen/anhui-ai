import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  createSession: vi.fn()
}))

vi.mock('@/api/agentwork', () => ({
  createAgentWorkEmbedSession: mocks.createSession
}))

import AppsPage from '@/views/workflow/apps.vue'

describe('工作流应用嵌入页', () => {
  let wrappers: VueWrapper[] = []

  function mountPage() {
    const wrapper = mount(AppsPage)
    wrappers.push(wrapper)
    return wrapper
  }

  beforeEach(() => {
    wrappers = []
    vi.clearAllMocks()
  })

  afterEach(() => {
    wrappers.forEach(wrapper => wrapper.unmount())
  })

  it('申请嵌入会话后渲染 iframe', async () => {
    mocks.createSession.mockResolvedValue({
      ready: true,
      embedUrl: 'http://agentwork.example/szagent/dashboard?embed=1&ticket=v1.test.sig',
      baseUrl: 'http://agentwork.example',
      expiresIn: 60
    })

    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.createSession).toHaveBeenCalledTimes(1)
    const iframe = wrapper.find('iframe.agentwork-frame')
    expect(iframe.exists()).toBe(true)
    expect(iframe.attributes('src')).toContain('ticket=v1.test.sig')
    expect(iframe.attributes('title')).toBe('工作流应用')
  })

  it('收到 iframe 会话失效消息后重新签票并刷新 iframe', async () => {
    mocks.createSession
      .mockResolvedValueOnce({
        ready: true,
        embedUrl: 'http://agentwork.example/szagent/dashboard?embed=1&ticket=v1.first.sig',
        baseUrl: 'http://agentwork.example',
        expiresIn: 60
      })
      .mockResolvedValueOnce({
        ready: true,
        embedUrl: 'http://agentwork.example/szagent/dashboard?embed=1&ticket=v1.renewed.sig',
        baseUrl: 'http://agentwork.example',
        expiresIn: 60
      })

    const wrapper = mountPage()
    await flushPromises()

    const iframeEl = wrapper.find('iframe').element as HTMLIFrameElement
    window.dispatchEvent(new MessageEvent('message', {
      origin: 'http://agentwork.example',
      source: iframeEl.contentWindow,
      data: { type: 'AGENTWORK_EMBED_AUTH_REQUIRED', reason: 'login_view' }
    }))
    await flushPromises()

    expect(mocks.createSession).toHaveBeenCalledTimes(2)
    expect(wrapper.find('iframe').attributes('src')).toContain('ticket=v1.renewed.sig')
  })

  it('忽略非 iframe 来源的续期消息', async () => {
    mocks.createSession.mockResolvedValue({
      ready: true,
      embedUrl: 'http://agentwork.example/szagent/dashboard?embed=1&ticket=v1.first.sig',
      baseUrl: 'http://agentwork.example',
      expiresIn: 60
    })

    const wrapper = mountPage()
    await flushPromises()

    window.dispatchEvent(new MessageEvent('message', {
      origin: 'http://evil.example',
      data: { type: 'AGENTWORK_EMBED_AUTH_REQUIRED' }
    }))
    await flushPromises()

    expect(mocks.createSession).toHaveBeenCalledTimes(1)
    expect(wrapper.find('iframe').exists()).toBe(true)
  })

  it('配置未就绪时展示后端返回原因且不渲染 iframe', async () => {
    mocks.createSession.mockResolvedValue({
      ready: false,
      embedUrl: '',
      baseUrl: 'http://agentwork.example',
      message: '未配置 AgentWork 嵌入票据密钥'
    })

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.text()).toContain('未配置 AgentWork 嵌入票据密钥')
    expect(wrapper.find('.agentwork-state-actions .btn.ghost').text()).toContain('新窗口打开')
  })

  it('接口失败后可重试并进入 iframe', async () => {
    mocks.createSession
      .mockRejectedValueOnce(new Error('网络异常'))
      .mockResolvedValueOnce({
        ready: true,
        embedUrl: 'http://agentwork.example/szagent/dashboard?embed=1&ticket=v1.next.sig'
      })

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.text()).toContain('网络异常')

    await wrapper.findAll('button').find((button) => button.text() === '重试')!.trigger('click')
    await flushPromises()

    expect(mocks.createSession).toHaveBeenCalledTimes(2)
    expect(wrapper.find('iframe').attributes('src')).toContain('v1.next.sig')
  })
})
