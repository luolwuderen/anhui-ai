import request from './request'

export interface LoginPayload {
  username: string
  password: string
  captchaKey?: string
  captchaCode?: string
}

export interface LoginConfig {
  captchaEnabled: boolean
  loginMode: string
  ssoEnabled: boolean
  ssoMock: boolean
  passwordMinLength: number
  passwordComplexity: string
}

export interface CaptchaData {
  key: string
  image: string
}

export function login(payload: LoginPayload) {
  return request.post('/auth/login', payload) as Promise<any>
}

export function fetchLoginConfig() {
  return request.get('/auth/login-config') as Promise<LoginConfig>
}

export function fetchCaptcha() {
  return request.get('/auth/captcha') as Promise<CaptchaData>
}

export function fetchSsoAuthorize() {
  return request.get('/auth/sso/authorize') as Promise<any>
}

export function createMockTicket(username: string) {
  return request.post('/auth/sso/mock-ticket', { username }) as Promise<any>
}

export function ssoCallback(ticket: string) {
  return request.get('/auth/sso/callback', { params: { ticket } }) as Promise<any>
}

export function ssoOAuth2Callback(code: string, state: string) {
  return request.get('/auth/sso/oauth2/callback', { params: { code, state } }) as Promise<any>
}

export function changePassword(oldPassword: string, newPassword: string) {
  return request.post('/auth/password', { oldPassword, newPassword }) as Promise<any>
}

export function fetchPlugins() {
  return request.get('/auth/plugins') as Promise<any[]>
}

export function fetchMe() {
  return request.get('/auth/me') as Promise<any>
}

export function fetchMenus() {
  return request.get('/auth/menus') as Promise<any[]>
}

export function logout() {
  return request.post('/auth/logout') as Promise<any>
}
