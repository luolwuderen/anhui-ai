import request from './request'

export interface AgentWorkEmbedSession {
  ready: boolean
  embedUrl: string
  baseUrl?: string
  expiresIn?: number
  message?: string | null
}

export function createAgentWorkEmbedSession() {
  return request.post<unknown, AgentWorkEmbedSession>('/agentwork/embed-session')
}
