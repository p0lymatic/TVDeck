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
  tempCelsius: number | null
  uptimeSeconds: number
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

async function req<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, init)
  return res.json()
}

export const api = {
  getStatus: () => req<SystemStatus>('/api/status'),
  reconnectAdb: () => req<ApiResult>('/api/adb/reconnect', { method: 'POST' }),
  getLaunchers: () => req<{ items: LauncherInfo[] }>('/api/launchers'),
  selectLauncher: (id: string) =>
    req<ApiResult>('/api/launchers/select', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ id })
    }),
  getServices: () => req<{ items: ServiceItem[] }>('/api/services'),
  toggleService: (packageName: string, enable: boolean) =>
    req<ApiResult>('/api/services/toggle', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ packageName, enable })
    }),
  applyPreset: (preset: 'clean' | 'restore_stock') =>
    req<ApiResult>('/api/services/preset', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ preset })
    }),
  getNetwork: () => req<NetworkStatus>('/api/network'),
  setDns: (mode: string, hostname?: string) =>
    req<ApiResult>('/api/network/dns', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ mode, hostname })
    }),
  networkAppAction: (target: 'flclash' | 'localsend', action: string) =>
    req<ApiResult>('/api/network/app-action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ target, action })
    }),
  getApps: () => req<{ items: AppInfo[] }>('/api/apps'),
  appAction: (packageName: string, action: string) =>
    req<ApiResult>('/api/apps/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ packageName, action })
    }),
  uploadApk: (file: File, onProgress: (pct: number) => void): Promise<ApiResult> =>
    new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest()
      xhr.open('POST', '/api/apps/install')
      xhr.setRequestHeader('Content-Type', 'application/octet-stream')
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
  getFoss: () => req<{ items: FossAppStatus[] }>('/api/foss'),
  updateFoss: (id: string) =>
    req<ApiResult>('/api/foss/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ id })
    }),
  sendKey: (keyCode: string) =>
    req<ApiResult>('/api/remote/key', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ keyCode })
    }),
  sendText: (text: string) =>
    req<ApiResult>('/api/remote/text', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text })
    }),
  power: (action: 'sleep' | 'wake' | 'reboot') =>
    req<ApiResult>('/api/remote/power', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action })
    }),
  getQol: () => req<QolSettings>('/api/qol'),
  setAnimations: (scale: number) =>
    req<ApiResult>('/api/qol/animations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ scale })
    }),
  trimCache: () => req<ApiResult>('/api/qol/trim-cache', { method: 'POST' }),
  exportConfig: () => req<Record<string, unknown>>('/api/config/export'),
  importConfig: (data: Record<string, unknown>) =>
    req<ApiResult>('/api/config/import', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(data)
    })
}
