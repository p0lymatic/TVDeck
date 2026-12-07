export interface SystemStatus {
  model: string
  androidVersion: string
  sdk: number
  abi: string
  ipAddress: string
  webPort: number
  adbState: string
  adbError: string | null
  ramUsedMb: number
  ramTotalMb: number
  storageUsedMb: number
  storageTotalMb: number
  storageFreeMb: number
}

export interface WeatherInfo {
  location: string
  tempC: number
  feelsLikeC: number
  description: string
  iconEmoji: string
  updatedAt: number
  enabled: boolean
  error: string | null
}

export interface UserPreferences {
  language: 'ru' | 'en'
  showGreeting: boolean
  showWeather: boolean
  weatherCity: string
  authRequired: boolean
  apiToken?: string
  webServerPort: number
  autostartOnBoot: boolean
}

export interface PinnedAppItem {
  packageName: string
  label: string
  installed: boolean
  running: boolean
}

export interface LauncherInfo {
  id: string
  label: string
  packageName: string
  activityName: string
  installed: boolean
  active: boolean
}

export interface ServiceItem {
  packageName: string
  label: string
  category: string
  description: string
  enabled: boolean
  installed: boolean
}

export interface NetworkStatus {
  privateDnsMode: string
  privateDnsHost: string
  flclashInstalled: boolean
  flclashRunning: boolean
  vpnTunnelActive: boolean
  localSendInstalled: boolean
  localSendRunning: boolean
  localSendPortOpen: boolean
  localSendWhitelisted: boolean
}

export interface AppInfo {
  packageName: string
  label: string
  versionName: string
  isSystem: boolean
  enabled: boolean
}

export interface FossAppStatus {
  id: string
  name: string
  packageName: string
  installedVersion: string | null
  latestVersion: string | null
  downloadUrl: string | null
  updateAvailable: boolean
  error: string | null
}

export interface QolSettings {
  animationScale: number
  webServerPort: number
  autostartOnBoot: boolean
}

export interface ApiResult {
  ok: boolean
  message?: string
  error?: string
}

export function getStoredToken(): string {
  return localStorage.getItem('tvdeck_token') || ''
}

export function setStoredToken(token: string) {
  if (token) localStorage.setItem('tvdeck_token', token)
  else localStorage.removeItem('tvdeck_token')
}

async function req<T>(url: string, init?: RequestInit): Promise<T> {
  const token = getStoredToken()
  const headers = new Headers(init?.headers)
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const res = await fetch(url, { ...init, headers })
  if (res.status === 401) {
    throw new Error('UNAUTHORIZED')
  }
  return res.json()
}

export function createRemoteWebSocket(): WebSocket {
  const proto = location.protocol === 'https:' ? 'wss:' : 'ws:'
  const token = getStoredToken()
  const qs = token ? `?token=${encodeURIComponent(token)}` : ''
  return new WebSocket(`${proto}//${location.host}/ws/remote${qs}`)
}

export function createEventSource(): EventSource {
  const token = getStoredToken()
  const qs = token ? `?token=${encodeURIComponent(token)}` : ''
  return new EventSource(`/api/v1/events${qs}`)
}

export const api = {
  getStatus: () => req<SystemStatus>('/api/v1/status'),
  getWeather: (force = false) => req<WeatherInfo>(`/api/v1/weather${force ? '?force=1' : ''}`),
  getPreferences: () => req<UserPreferences>('/api/v1/preferences'),
  updatePreferences: (patch: Partial<UserPreferences>) =>
    req<UserPreferences>('/api/v1/preferences', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(patch)
    }),
  regenerateToken: () => req<{ ok: boolean; apiToken: string }>('/api/v1/auth/regenerate', { method: 'POST' }),
  getPinnedApps: () => req<{ items: PinnedAppItem[] }>('/api/v1/pinned-apps'),
  togglePinnedApp: (packageName: string) =>
    req<{ ok: boolean; items: PinnedAppItem[] }>('/api/v1/pinned-apps/toggle', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ packageName })
    }),
  reconnectAdb: () => req<ApiResult>('/api/v1/adb/reconnect', { method: 'POST' }),
  getLaunchers: () => req<{ items: LauncherInfo[] }>('/api/v1/launchers'),
  selectLauncher: (id: string) =>
    req<ApiResult>('/api/v1/launchers/select', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ id })
    }),
  getServices: () => req<{ items: ServiceItem[] }>('/api/v1/services'),
  toggleService: (packageName: string, enable: boolean) =>
    req<ApiResult>('/api/v1/services/toggle', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ packageName, enable })
    }),
  applyPreset: (preset: 'clean' | 'restore_stock') =>
    req<ApiResult>('/api/v1/services/preset', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ preset })
    }),
  getNetwork: () => req<NetworkStatus>('/api/v1/network'),
  setDns: (mode: string, hostname?: string) =>
    req<ApiResult>('/api/v1/network/dns', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ mode, hostname })
    }),
  networkAppAction: (target: 'flclash' | 'localsend', action: string) =>
    req<ApiResult>('/api/v1/network/app-action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ target, action })
    }),
  getApps: () => req<{ items: AppInfo[] }>('/api/v1/apps'),
  appAction: (packageName: string, action: string) =>
    req<ApiResult>('/api/v1/apps/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ packageName, action })
    }),
  uploadApk: (file: File, onProgress: (pct: number) => void): Promise<ApiResult> =>
    new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest()
      xhr.open('POST', '/api/v1/apps/install')
      xhr.setRequestHeader('Content-Type', 'application/octet-stream')
      const token = getStoredToken()
      if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`)
      xhr.upload.onprogress = (e) => {
        if (e.lengthComputable) onProgress(Math.round((e.loaded / e.total) * 100))
      }
      xhr.onload = () => {
        try {
          resolve(JSON.parse(xhr.responseText))
        } catch {
          reject(new Error('Invalid server response'))
        }
      }
      xhr.onerror = () => reject(new Error('Network error during upload'))
      xhr.send(file)
    }),
  getFoss: () => req<{ items: FossAppStatus[] }>('/api/v1/foss'),
  updateFoss: (id: string) =>
    req<ApiResult>('/api/v1/foss/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ id })
    }),
  sendKey: (keyCode: string) =>
    req<ApiResult>('/api/v1/remote/key', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ keyCode })
    }),
  sendText: (text: string) =>
    req<ApiResult>('/api/v1/remote/text', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text })
    }),
  power: (action: 'sleep' | 'wake' | 'reboot') =>
    req<ApiResult>('/api/v1/remote/power', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action })
    }),
  getQol: () => req<QolSettings>('/api/v1/qol'),
  setAnimations: (scale: number) =>
    req<ApiResult>('/api/v1/qol/animations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ scale })
    }),
  trimCache: () => req<ApiResult>('/api/v1/qol/trim-cache', { method: 'POST' }),
  exportConfig: () => req<Record<string, unknown>>('/api/v1/config/export'),
  importConfig: (data: Record<string, unknown>) =>
    req<ApiResult>('/api/v1/config/import', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(data)
    })
}
