import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchRegionTree: vi.fn()
}))

vi.mock('@/api/region', () => ({
  fetchRegionTree: mocks.fetchRegionTree
}))

import RegionSelect from '@/components/RegionSelect.vue'

const tree = [
  {
    code: '340000',
    name: '安徽省',
    parentCode: '',
    level: 1,
    children: [
      {
        code: '340100',
        name: '合肥市',
        parentCode: '340000',
        level: 2,
        children: [
          { code: '340102', name: '瑶海区', parentCode: '340100', level: 3 },
          { code: '340103', name: '庐阳区', parentCode: '340100', level: 3 }
        ]
      },
      {
        code: '340400',
        name: '淮南市',
        parentCode: '340000',
        level: 2,
        children: [{ code: '340422', name: '寿县', parentCode: '340400', level: 3 }]
      }
    ]
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchRegionTree.mockResolvedValue(tree)
})

describe('RegionSelect 区划树选择器', () => {
  it('支持按名称搜索并选中区县，回传编码、名称和层级路径', async () => {
    const wrapper = mount(RegionSelect)
    await flushPromises()

    await wrapper.find('.rg-box').trigger('click')
    expect(wrapper.findAll('.rg-node').length).toBeGreaterThanOrEqual(3)

    await wrapper.find('.rg-q').setValue('瑶海')
    const nodes = wrapper.findAll('.rg-node')
    expect(nodes).toHaveLength(1)
    expect(nodes[0].text()).toContain('340102')

    await nodes[0].trigger('click')
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['340102'])
    expect(wrapper.emitted('select')?.[0]).toEqual([
      { code: '340102', name: '瑶海区', path: '安徽省 / 合肥市 / 瑶海区' }
    ])
  })

  it('选中上级区划时展示上级标记，清空时回传空值', async () => {
    const wrapper = mount(RegionSelect, {
      props: { modelValue: '340100' }
    })
    await flushPromises()

    expect(wrapper.find('.rg-sel').text()).toBe('合肥市')
    expect(wrapper.find('.rg-sup').text()).toBe('上级')

    await wrapper.find('.rg-box').trigger('click')
    await wrapper.find('.rg-ft a').trigger('click')
    const updateEvents = wrapper.emitted('update:modelValue') || []
    const selectEvents = wrapper.emitted('select') || []
    expect(updateEvents[updateEvents.length - 1]).toEqual([''])
    expect(selectEvents[selectEvents.length - 1]).toEqual([null])
  })

  it('历史任务仅有区划名称时通过 fallbackLabel 回显', async () => {
    const wrapper = mount(RegionSelect, {
      props: { modelValue: '', fallbackLabel: '市本级' }
    })
    await flushPromises()

    expect(wrapper.find('.rg-sel').text()).toBe('市本级')
  })
})
