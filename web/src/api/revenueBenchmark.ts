import request from './request'

export function fetchRevenueBenchmarks(params: Record<string, unknown>) {
  return request.get('/revenue-benchmarks', { params }) as Promise<any>
}

export function saveRevenueBenchmark(row: Record<string, unknown>) {
  return request.post('/revenue-benchmarks', row) as Promise<any>
}

export function deleteRevenueBenchmark(id: number) {
  return request.delete(`/revenue-benchmarks/${id}`) as Promise<void>
}
