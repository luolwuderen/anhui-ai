import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))

vi.mock('@/api/request', () => ({
  default: { get: mocks.get, post: mocks.post }
}))

import { fetchDict, fetchDicts } from '@/api/system'
import { fetchProjectOptions } from '@/api/task'
import {
  executeTask,
  fetchExecRecords,
  fetchExecTasks,
  fetchExecWorkbench,
  stopTaskRun
} from '@/api/exec'
import {
  batchReview,
  confirmReviewItem,
  fetchReviewDetail,
  fetchReviewProjects,
  fetchReviewTasks,
  submitReview
} from '@/api/review'

beforeEach(() => {
  mocks.get.mockReset()
  mocks.get.mockResolvedValue({})
  mocks.post.mockReset()
  mocks.post.mockResolvedValue({})
})

describe('字典与项目选项接口', () => {
  it('批量字典把分类按逗号拼接后请求 batch 接口', async () => {
    await fetchDicts(['task_publish_status', 'task_exec_mode'])

    expect(mocks.get).toHaveBeenCalledWith('/system/dicts/batch', {
      params: { codes: 'task_publish_status,task_exec_mode' }
    })
  })

  it('单个字典走分类路径接口', async () => {
    await fetchDict('review_flow')

    expect(mocks.get).toHaveBeenCalledWith('/system/dicts/review_flow')
  })

  it('项目范围筛选项请求 options 接口', async () => {
    await fetchProjectOptions()

    expect(mocks.get).toHaveBeenCalledWith('/projects/options')
  })
})

describe('任务执行监控接口', () => {
  it('执行任务列表携带分页与筛选条件请求 overview', async () => {
    await fetchExecTasks({ keyword: '在建', publishStatus: 'PUBLISHED', execStatus: 'RUNNING' })

    expect(mocks.get).toHaveBeenCalledWith('/task-runs/overview', {
      params: { keyword: '在建', publishStatus: 'PUBLISHED', execStatus: 'RUNNING' }
    })
  })

  it('工作台与执行记录按任务路径请求', async () => {
    await fetchExecWorkbench(6)
    expect(mocks.get).toHaveBeenCalledWith('/task-runs/tasks/6')

    await fetchExecRecords(6)
    expect(mocks.get).toHaveBeenCalledWith('/task-runs/tasks/6/records')
  })

  it('执行与终止分别请求任务执行和轮次终止接口', async () => {
    await executeTask(6)
    expect(mocks.post).toHaveBeenCalledWith('/task-runs/tasks/6/execute')

    await stopTaskRun(8)
    expect(mocks.post).toHaveBeenCalledWith('/task-runs/8/stop')
  })
})

describe('人工复核接口', () => {
  it('复核任务下拉请求 tasks 接口', async () => {
    await fetchReviewTasks()

    expect(mocks.get).toHaveBeenCalledWith('/reviews/tasks')
  })

  it('项目清单携带轮次、阶段与筛选条件请求 projects', async () => {
    await fetchReviewProjects({ runId: 7, stage: 'PENDING', result: 'PASS', keyword: '城东', pageNum: 1, pageSize: 10 })

    expect(mocks.get).toHaveBeenCalledWith('/reviews/projects', {
      params: { runId: 7, stage: 'PENDING', result: 'PASS', keyword: '城东', pageNum: 1, pageSize: 10 }
    })
  })

  it('复核详情按项目路径请求', async () => {
    await fetchReviewDetail(31)

    expect(mocks.get).toHaveBeenCalledWith('/reviews/projects/31')
  })

  it('确认审核项与提交整体结论走项目子路径', async () => {
    await confirmReviewItem(31, 101, { result: 'PASS', opinion: '核对一致' })
    expect(mocks.post).toHaveBeenCalledWith('/reviews/projects/31/items/101/confirm', {
      result: 'PASS',
      opinion: '核对一致'
    })

    await submitReview(31, { result: 'FAIL', opinion: '盖章存疑' })
    expect(mocks.post).toHaveBeenCalledWith('/reviews/projects/31/submit', {
      result: 'FAIL',
      opinion: '盖章存疑'
    })
  })

  it('一键复核把勾选项目与统一意见提交到 batch 接口', async () => {
    const payload = {
      items: [{ runProjectId: 31, result: 'PASS', opinion: '' }],
      opinion: '本次批量复核意见'
    }

    await batchReview(payload)

    expect(mocks.post).toHaveBeenCalledWith('/reviews/batch', payload)
  })
})
