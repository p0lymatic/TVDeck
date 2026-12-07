import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  Activity,
  AppWindow,
  ArrowDown,
  ArrowLeft,
  ArrowRight,
  ArrowUp,
  Copy,
  Download,
  Gamepad2,
  HardDrive,
  KeyRound,
  LayoutGrid,
  MemoryStick,
  Pin,
  PinOff,
  Play,
  Power,
  RefreshCw,
  RotateCcw,
  Search,
  Send,
  Settings,
  Sliders,
  Square,
  Trash2,
  Upload,
  Wifi
} from 'lucide-react'
import {
  api,
  AppInfo,
  createEventSource,
  createRemoteWebSocket,
  FossAppStatus,
  getStoredToken,
  LauncherInfo,
  NetworkStatus,
  PinnedAppItem,
  QolSettings,
  ServiceItem,
  setStoredToken,
  SystemStatus,
  UserPreferences,
  WeatherInfo
} from './api'
import { dict, getGreeting, Lang } from './i18n'

type TabId = 'overview' | 'system' | 'apps' | 'remote' | 'settings'

function StatusDot({ state }: { state: 'ok' | 'warn' | 'err' }) {
  const color =
    state === 'ok' ? 'bg-emerald-500' : state === 'warn' ? 'bg-amber-500' : 'bg-red-500'
  return <span className={`inline-block h-2 w-2 rounded-full ${color}`} />
}

export default function App() {
  const [tab, setTab] = useState<TabId>('overview')
  const [status, setStatus] = useState<SystemStatus | null>(null)
  const [prefs, setPrefs] = useState<UserPreferences | null>(null)
  const [weather, setWeather] = useState<WeatherInfo | null>(null)
  const [pinned, setPinned] = useState<PinnedAppItem[]>([])
  const [needsAuth, setNeedsAuth] = useState(false)
  const [tokenInput, setTokenInput] = useState('')
  const [toast, setToast] = useState<{ text: string; ok: boolean } | null>(null)

  const lang: Lang = prefs?.language === 'en' ? 'en' : 'ru'
  const t = dict[lang]

  const navItems: { id: TabId; label: string; icon: React.ComponentType<{ className?: string }> }[] = [
    { id: 'overview', label: t.overview, icon: Activity },
    { id: 'system', label: t.system, icon: Sliders },
    { id: 'apps', label: t.apps, icon: AppWindow },
    { id: 'remote', label: t.remote, icon: Gamepad2 },
    { id: 'settings', label: t.settings, icon: Settings }
  ]

  const notify = useCallback((text: string, ok = true) => {
    setToast({ text, ok })
    setTimeout(() => setToast(null), 3200)
  }, [])

  const loadCore = useCallback(async () => {
    try {
      const [s, p, pin] = await Promise.all([
        api.getStatus(),
        api.getPreferences(),
        api.getPinnedApps()
      ])
      setStatus(s)
      setPrefs(p)
      setPinned(pin.items)
      setNeedsAuth(false)
      if (p.showWeather) {
        api.getWeather().then(setWeather).catch(() => {})
      } else {
        setWeather(null)
      }
    } catch (e) {
      if ((e as Error).message === 'UNAUTHORIZED') {
        setNeedsAuth(true)
      }
    }
  }, [])

  useEffect(() => {
    loadCore()
    const es = createEventSource()
    es.addEventListener('status', () => {
      loadCore()
    })
    return () => es.close()
  }, [loadCore])

  const adbBadge = useMemo(() => {
    const st = status?.adbState
    if (st === 'CONNECTED') return { dot: 'ok' as const, label: t.adbConnected }
    if (st === 'AWAITING_AUTH') return { dot: 'warn' as const, label: t.adbAuth }
    return { dot: 'err' as const, label: t.adbDisconnected }
  }, [status?.adbState, t])

  if (needsAuth) {
    return (
      <div className="min-h-screen bg-[#09090B] text-[#F4F4F5] flex items-center justify-center p-4">
        <form
          onSubmit={(e) => {
            e.preventDefault()
            setStoredToken(tokenInput.trim())
            loadCore()
          }}
          className="w-full max-w-sm rounded-lg border border-[#222228] bg-[#111114] p-5 space-y-4"
        >
          <div className="flex items-center gap-2 text-sm font-medium">
            <KeyRound className="w-4 h-4 text-[#A1A1AA]" />
            <span>TVDeck</span>
          </div>
          <p className="text-xs text-[#A1A1AA]">{t.tokenPrompt}</p>
          <input
            value={tokenInput}
            onChange={(e) => setTokenInput(e.target.value)}
            placeholder="Bearer token..."
            className="w-full px-3 py-2 rounded-md border border-[#222228] bg-[#09090B] text-xs font-mono focus:outline-none focus:border-[#3F3F46]"
          />
          <button
            type="submit"
            className="w-full py-2 rounded-md bg-[#F4F4F5] text-[#09090B] text-xs font-medium"
          >
            {t.apply}
          </button>
        </form>
      </div>
    )
  }

  return (
    <div className="min-h-screen bg-[#09090B] text-[#F4F4F5] flex flex-col md:flex-row font-sans">
      {/* Desktop Sidebar */}
      <aside className="hidden md:flex md:w-56 md:flex-col border-r border-[#222228] bg-[#09090B] p-4 shrink-0">
        <div className="flex items-center justify-between px-2 pb-5 border-b border-[#222228]">
          <span className="text-sm font-semibold tracking-tight">TVDeck</span>
          <span className="text-[11px] font-mono text-[#71717A]">{status?.ipAddress ?? '—'}</span>
        </div>
        <nav className="mt-4 flex flex-col gap-1">
          {navItems.map((item) => {
            const Icon = item.icon
            const active = tab === item.id
            return (
              <button
                key={item.id}
                onClick={() => setTab(item.id)}
                className={`flex items-center gap-2.5 px-3 py-2 rounded-md text-sm transition-colors text-left ${
                  active
                    ? 'bg-[#18181B] text-[#F4F4F5] border border-[#27272A]'
                    : 'text-[#A1A1AA] hover:text-[#F4F4F5] hover:bg-[#111114] border border-transparent'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span>{item.label}</span>
              </button>
            )
          })}
        </nav>
        <div className="mt-auto pt-4 border-t border-[#222228] px-2 flex items-center justify-between text-xs text-[#A1A1AA]">
          <div className="flex items-center gap-2">
            <StatusDot state={adbBadge.dot} />
            <span>{adbBadge.label}</span>
          </div>
          {status?.adbState !== 'CONNECTED' && (
            <button
              onClick={async () => {
                const r = await api.reconnectAdb()
                await loadCore()
                notify(r.message || (r.ok ? t.adbConnected : 'Failed'), r.ok)
              }}
              className="text-[#F4F4F5] hover:underline"
            >
              {t.retry}
            </button>
          )}
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0 pb-16 md:pb-0">
        <header className="h-14 border-b border-[#222228] px-4 md:px-6 flex items-center justify-between bg-[#09090B]">
          <div className="flex items-center gap-3">
            <span className="md:hidden text-sm font-semibold">TVDeck</span>
            <h1 className="text-sm font-medium text-[#F4F4F5]">
              {navItems.find((i) => i.id === tab)?.label}
            </h1>
          </div>
          <div className="flex items-center gap-3">
            <div className="md:hidden flex items-center gap-1.5 text-xs text-[#A1A1AA]">
              <StatusDot state={adbBadge.dot} />
              <span>{adbBadge.label}</span>
            </div>
            <button
              onClick={loadCore}
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-md border border-[#222228] bg-[#111114] hover:bg-[#18181B] text-xs text-[#A1A1AA] hover:text-[#F4F4F5]"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">{t.refresh}</span>
            </button>
          </div>
        </header>

        <main className="flex-1 p-4 md:p-6 max-w-6xl w-full mx-auto">
          {tab === 'overview' && (
            <OverviewTab
              status={status}
              prefs={prefs}
              weather={weather}
              pinned={pinned}
              lang={lang}
              onRefresh={loadCore}
              notify={notify}
            />
          )}
          {tab === 'system' && <SystemTab lang={lang} notify={notify} />}
          {tab === 'apps' && (
            <AppsTab lang={lang} pinned={pinned} onPinnedChange={setPinned} notify={notify} />
          )}
          {tab === 'remote' && <RemoteTab lang={lang} notify={notify} />}
          {tab === 'settings' && (
            <SettingsTab lang={lang} prefs={prefs} onPrefsChange={loadCore} notify={notify} />
          )}
        </main>
      </div>

      {/* Mobile Bottom Nav */}
      <nav className="md:hidden fixed bottom-0 inset-x-0 border-t border-[#222228] bg-[#09090B] flex justify-around py-1.5 z-40">
        {navItems.map((item) => {
          const Icon = item.icon
          const active = tab === item.id
          return (
            <button
              key={item.id}
              onClick={() => setTab(item.id)}
              className={`flex flex-col items-center gap-0.5 px-2 py-1 text-[10px] ${
                active ? 'text-[#F4F4F5]' : 'text-[#71717A]'
              }`}
            >
              <Icon className="w-4 h-4" />
              <span>{item.label}</span>
            </button>
          )
        })}
      </nav>

      {/* Toast */}
      {toast && (
        <div className="fixed bottom-20 md:bottom-5 right-5 z-50 px-3.5 py-2 rounded-md border border-[#27272A] bg-[#18181B] text-xs text-[#F4F4F5] flex items-center gap-2">
          <StatusDot state={toast.ok ? 'ok' : 'err'} />
          <span>{toast.text}</span>
        </div>
      )}
    </div>
  )
}

function OverviewTab({
  status,
  prefs,
  weather,
  pinned,
  lang,
  onRefresh,
  notify
}: {
  status: SystemStatus | null
  prefs: UserPreferences | null
  weather: WeatherInfo | null
  pinned: PinnedAppItem[]
  lang: Lang
  onRefresh: () => void
  notify: (t: string, ok?: boolean) => void
}) {
  const t = dict[lang]
  const storagePct = status
    ? Math.round((status.storageUsedMb / Math.max(1, status.storageTotalMb)) * 100)
    : 0
  const ramPct = status ? Math.round((status.ramUsedMb / Math.max(1, status.ramTotalMb)) * 100) : 0

  return (
    <div className="space-y-5">
      {(prefs?.showGreeting || prefs?.showWeather) && (
        <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-1.5">
          {prefs?.showGreeting && (
            <div className="text-lg font-semibold text-[#F4F4F5]">{getGreeting(lang)}</div>
          )}
          {prefs?.showWeather && weather && !weather.error && (
            <div className="text-xs text-[#A1A1AA] flex flex-wrap items-center gap-2">
              <span className="text-sm">{weather.iconEmoji}</span>
              <span className="font-mono text-[#F4F4F5]">{weather.tempC}°C</span>
              <span>· {weather.description}</span>
              <span>
                · {t.feelsLike} {weather.feelsLikeC}°C
              </span>
              <span className="text-[#71717A]">· {weather.location}</span>
            </div>
          )}
        </div>
      )}

      {/* Pinned Quick Launch */}
      {pinned.length > 0 && (
        <div className="space-y-2">
          <div className="text-xs font-medium text-[#A1A1AA]">{t.pinnedApps}</div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {pinned.map((p) => (
              <button
                key={p.packageName}
                disabled={!p.installed}
                onClick={async () => {
                  const r = await api.appAction(p.packageName, 'launch')
                  notify(r.ok ? `${p.label}` : r.message || 'Failed', r.ok)
                }}
                className="rounded-lg border border-[#222228] bg-[#111114] hover:bg-[#18181B] p-3.5 text-left flex flex-col justify-between gap-2 disabled:opacity-40"
              >
                <div className="flex items-center justify-between">
                  <span className="text-sm font-medium truncate">{p.label}</span>
                  <StatusDot state={p.running ? 'ok' : 'err'} />
                </div>
                <div className="text-[11px] font-mono text-[#71717A] truncate">{p.packageName}</div>
              </button>
            ))}
          </div>
        </div>
      )}

      {/* Storage & RAM Progress Bars */}
      <div className="grid sm:grid-cols-2 gap-3">
        <ProgressMetricCard
          icon={<HardDrive className="w-4 h-4 text-[#A1A1AA]" />}
          label={t.storage}
          value={status ? `${status.storageFreeMb} MB ${t.free}` : '—'}
          sub={status ? `${status.storageUsedMb} / ${status.storageTotalMb} MB (${storagePct}%)` : ''}
          pct={storagePct}
        />
        <ProgressMetricCard
          icon={<MemoryStick className="w-4 h-4 text-[#A1A1AA]" />}
          label={t.ram}
          value={status ? `${status.ramUsedMb} / ${status.ramTotalMb} MB` : '—'}
          sub={status ? `${ramPct}% ${t.used}` : ''}
          pct={ramPct}
        />
      </div>

      {/* Quick Actions */}
      <div className="rounded-lg border border-[#222228] bg-[#111114] p-4">
        <div className="text-xs font-medium text-[#A1A1AA] mb-3">{t.quickActions}</div>
        <div className="flex flex-wrap gap-2">
          <ActionButton
            icon={<Trash2 className="w-3.5 h-3.5" />}
            label={t.trimCaches}
            onClick={async () => {
              const r = await api.trimCache()
              onRefresh()
              notify(r.message || 'Done', r.ok)
            }}
          />
          <ActionButton
            icon={<Send className="w-3.5 h-3.5" />}
            label={t.localsendBg}
            onClick={async () => {
              const r = await api.networkAppAction('localsend', 'launch_bg')
              onRefresh()
              notify(r.ok ? t.localsendBg : r.message || 'Failed', r.ok)
            }}
          />
          <ActionButton
            icon={<RefreshCw className="w-3.5 h-3.5" />}
            label={t.reconnectAdb}
            onClick={async () => {
              const r = await api.reconnectAdb()
              onRefresh()
              notify(r.message || (r.ok ? t.adbConnected : 'Failed'), r.ok)
            }}
          />
          <ActionButton
            icon={<Power className="w-3.5 h-3.5" />}
            label={t.rebootTv}
            danger
            onClick={async () => {
              if (!confirm(`${t.rebootTv}?`)) return
              const r = await api.power('reboot')
              notify(r.ok ? 'Rebooting...' : r.message || 'Failed', r.ok)
            }}
          />
        </div>
      </div>
    </div>
  )
}

function SystemTab({ lang, notify }: { lang: Lang; notify: (t: string, ok?: boolean) => void }) {
  const t = dict[lang]
  const [sub, setSub] = useState<'launchers' | 'services' | 'network'>('launchers')

  return (
    <div className="space-y-4">
      <div className="flex gap-1.5">
        <button
          onClick={() => setSub('launchers')}
          className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs border ${
            sub === 'launchers'
              ? 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
              : 'bg-[#111114] border-[#222228] text-[#A1A1AA]'
          }`}
        >
          <LayoutGrid className="w-3.5 h-3.5" />
          <span>{t.launchers}</span>
        </button>
        <button
          onClick={() => setSub('services')}
          className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs border ${
            sub === 'services'
              ? 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
              : 'bg-[#111114] border-[#222228] text-[#A1A1AA]'
          }`}
        >
          <Sliders className="w-3.5 h-3.5" />
          <span>{t.services}</span>
        </button>
        <button
          onClick={() => setSub('network')}
          className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs border ${
            sub === 'network'
              ? 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
              : 'bg-[#111114] border-[#222228] text-[#A1A1AA]'
          }`}
        >
          <Wifi className="w-3.5 h-3.5" />
          <span>{t.network}</span>
        </button>
      </div>

      {sub === 'launchers' && <LaunchersPanel lang={lang} notify={notify} />}
      {sub === 'services' && <ServicesPanel lang={lang} notify={notify} />}
      {sub === 'network' && <NetworkPanel lang={lang} notify={notify} />}
    </div>
  )
}

function LaunchersPanel({ lang, notify }: { lang: Lang; notify: (t: string, ok?: boolean) => void }) {
  const t = dict[lang]
  const [items, setItems] = useState<LauncherInfo[]>([])

  const load = useCallback(async () => {
    const r = await api.getLaunchers()
    setItems(r.items)
  }, [])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div className="grid sm:grid-cols-2 lg:grid-cols-3 gap-3">
      {items.map((l) => (
        <div
          key={l.id}
          className="rounded-lg border border-[#222228] bg-[#111114] p-4 flex flex-col justify-between gap-4"
        >
          <div>
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm font-medium">{l.label}</span>
              {l.active && (
                <span className="inline-flex items-center gap-1.5 px-2 py-0.5 rounded text-[11px] bg-[#18181B] border border-[#27272A] text-emerald-400">
                  <StatusDot state="ok" />
                  {t.active}
                </span>
              )}
            </div>
            <div className="mt-1 text-xs font-mono text-[#71717A] break-all">{l.packageName}</div>
          </div>
          <button
            disabled={!l.installed || l.active}
            onClick={async () => {
              const r = await api.selectLauncher(l.id)
              await load()
              notify(r.ok ? l.label : r.message || 'Failed', r.ok)
            }}
            className="w-full py-1.5 px-3 rounded-md text-xs font-medium border border-[#27272A] bg-[#18181B] hover:bg-[#27272A] disabled:opacity-40 disabled:cursor-not-allowed"
          >
            {!l.installed ? t.notInstalled : l.active ? t.currentDefault : t.setDefault}
          </button>
        </div>
      ))}
    </div>
  )
}

function ServicesPanel({ lang, notify }: { lang: Lang; notify: (t: string, ok?: boolean) => void }) {
  const t = dict[lang]
  const [items, setItems] = useState<ServiceItem[]>([])
  const [cat, setCat] = useState('All')
  const [q, setQ] = useState('')

  const load = useCallback(async () => {
    const r = await api.getServices()
    setItems(r.items)
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const categories = ['All', 'Xiaomi', 'Telemetry', 'Google', 'Streaming']
  const filtered = useMemo(
    () =>
      items.filter((s) => {
        if (!s.installed) return false
        if (cat !== 'All' && s.category !== cat) return false
        if (q && !s.label.toLowerCase().includes(q.toLowerCase()) && !s.packageName.toLowerCase().includes(q.toLowerCase())) {
          return false
        }
        return true
      }),
    [items, cat, q]
  )

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-1.5">
          {categories.map((c) => (
            <button
              key={c}
              onClick={() => setCat(c)}
              className={`px-2.5 py-1 rounded-md text-xs border ${
                cat === c
                  ? 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
                  : 'bg-[#111114] border-[#222228] text-[#A1A1AA] hover:text-[#F4F4F5]'
              }`}
            >
              {c}
            </button>
          ))}
        </div>
        <div className="flex items-center gap-2">
          <ActionButton
            label={t.applyClean}
            onClick={async () => {
              const r = await api.applyPreset('clean')
              await load()
              notify(r.ok ? t.applyClean : r.message || 'Failed', r.ok)
            }}
          />
          <ActionButton
            label={t.restoreStock}
            onClick={async () => {
              if (!confirm(`${t.restoreStock}?`)) return
              const r = await api.applyPreset('restore_stock')
              await load()
              notify(r.ok ? t.restoreStock : r.message || 'Failed', r.ok)
            }}
          />
        </div>
      </div>

      <div className="relative">
        <Search className="w-3.5 h-3.5 text-[#71717A] absolute left-3 top-1/2 -translate-y-1/2" />
        <input
          value={q}
          onChange={(e) => setQ(e.target.value)}
          placeholder={t.filterPlaceholder}
          className="w-full pl-9 pr-3 py-1.5 rounded-md border border-[#222228] bg-[#111114] text-xs text-[#F4F4F5] placeholder-[#71717A] focus:outline-none focus:border-[#3F3F46]"
        />
      </div>

      <div className="rounded-lg border border-[#222228] bg-[#111114] divide-y divide-[#222228]">
        {filtered.map((s) => (
          <div key={s.packageName} className="px-4 py-3 flex items-center justify-between gap-4">
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <span className="text-sm font-medium">{s.label}</span>
                <span className="text-[11px] px-1.5 py-0.5 rounded bg-[#18181B] border border-[#222228] text-[#A1A1AA]">
                  {s.category}
                </span>
              </div>
              <div className="text-xs font-mono text-[#71717A] truncate">{s.packageName}</div>
            </div>
            <button
              onClick={async () => {
                const r = await api.toggleService(s.packageName, !s.enabled)
                await load()
                notify(`${s.label}: ${!s.enabled ? 'ON' : 'OFF'}`, r.ok)
              }}
              className={`w-10 h-5 rounded-full transition-colors p-0.5 shrink-0 ${
                s.enabled ? 'bg-emerald-600' : 'bg-[#27272A]'
              }`}
            >
              <span
                className={`block w-4 h-4 rounded-full bg-white transition-transform ${
                  s.enabled ? 'translate-x-5' : 'translate-x-0'
                }`}
              />
            </button>
          </div>
        ))}
      </div>
    </div>
  )
}

function NetworkPanel({ lang, notify }: { lang: Lang; notify: (t: string, ok?: boolean) => void }) {
  const t = dict[lang]
  const [net, setNet] = useState<NetworkStatus | null>(null)
  const [customDns, setCustomDns] = useState('')

  const load = useCallback(async () => {
    const r = await api.getNetwork()
    setNet(r)
    if (r.privateDnsHost) setCustomDns(r.privateDnsHost)
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const dnsPresets = [
    { label: 'Off', mode: 'off', host: '' },
    { label: 'AdGuard', mode: 'hostname', host: 'dns.adguard-dns.com' },
    { label: 'Mullvad', mode: 'hostname', host: 'base.dns.mullvad.net' }
  ]

  return (
    <div className="space-y-4">
      <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-3">
        <div className="flex items-center justify-between">
          <span className="text-sm font-medium">{t.privateDns}</span>
          <span className="text-xs font-mono text-[#A1A1AA]">
            {net?.privateDnsMode === 'hostname' ? net.privateDnsHost : net?.privateDnsMode || '—'}
          </span>
        </div>
        <div className="flex flex-wrap gap-2">
          {dnsPresets.map((p) => {
            const active =
              p.mode === 'off'
                ? net?.privateDnsMode === 'off'
                : net?.privateDnsMode === 'hostname' && net.privateDnsHost === p.host
            return (
              <button
                key={p.label}
                onClick={async () => {
                  const r = await api.setDns(p.mode, p.host)
                  await load()
                  notify(`DNS: ${p.label}`, r.ok)
                }}
                className={`px-3 py-1.5 rounded-md text-xs border ${
                  active
                    ? 'bg-[#27272A] border-[#3F3F46] text-[#F4F4F5]'
                    : 'bg-[#18181B] border-[#222228] text-[#A1A1AA] hover:text-[#F4F4F5]'
                }`}
              >
                {p.label}
              </button>
            )
          })}
          <div className="flex items-center gap-1.5 flex-1 min-w-[200px]">
            <input
              value={customDns}
              onChange={(e) => setCustomDns(e.target.value)}
              placeholder="Custom DoT hostname..."
              className="flex-1 px-2.5 py-1.5 rounded-md border border-[#222228] bg-[#09090B] text-xs font-mono focus:outline-none focus:border-[#3F3F46]"
            />
            <ActionButton
              label={t.apply}
              onClick={async () => {
                const r = await api.setDns('hostname', customDns)
                await load()
                notify(r.ok ? `DNS: ${customDns}` : r.message || 'Failed', r.ok)
              }}
            />
          </div>
        </div>
      </div>

      <div className="grid md:grid-cols-2 gap-3">
        <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-3">
          <div className="flex items-center justify-between">
            <span className="text-sm font-medium">FlClash VPN</span>
            <span className="inline-flex items-center gap-1.5 text-xs text-[#A1A1AA]">
              <StatusDot state={net?.vpnTunnelActive ? 'ok' : net?.flclashRunning ? 'warn' : 'err'} />
              {net?.vpnTunnelActive ? 'tun0' : net?.flclashRunning ? t.running : 'Off'}
            </span>
          </div>
          <div className="flex gap-2">
            <ActionButton
              label={t.launch}
              onClick={async () => {
                const r = await api.networkAppAction('flclash', 'launch')
                await load()
                notify('FlClash', r.ok)
              }}
            />
            <ActionButton
              label={t.stop}
              onClick={async () => {
                const r = await api.networkAppAction('flclash', 'stop')
                await load()
                notify('FlClash stopped', r.ok)
              }}
            />
          </div>
        </div>

        <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-3">
          <div className="flex items-center justify-between">
            <span className="text-sm font-medium">LocalSend</span>
            <span className="inline-flex items-center gap-1.5 text-xs text-[#A1A1AA]">
              <StatusDot state={net?.localSendRunning ? 'ok' : 'err'} />
              {net?.localSendRunning ? (net.localSendPortOpen ? ':53317' : t.running) : 'Off'}
            </span>
          </div>
          <div className="flex flex-wrap gap-2">
            <ActionButton
              label={t.launchBg}
              onClick={async () => {
                const r = await api.networkAppAction('localsend', 'launch_bg')
                await load()
                notify('LocalSend BG', r.ok)
              }}
            />
            <ActionButton
              label={net?.localSendWhitelisted ? 'Doze: ON' : 'Doze: OFF'}
              onClick={async () => {
                const act = net?.localSendWhitelisted ? 'whitelist_off' : 'whitelist_on'
                const r = await api.networkAppAction('localsend', act)
                await load()
                notify('Doze updated', r.ok)
              }}
            />
            <ActionButton
              label={t.stop}
              onClick={async () => {
                const r = await api.networkAppAction('localsend', 'stop')
                await load()
                notify('LocalSend stopped', r.ok)
              }}
            />
          </div>
        </div>
      </div>
    </div>
  )
}

function AppsTab({
  lang,
  pinned,
  onPinnedChange,
  notify
}: {
  lang: Lang
  pinned: PinnedAppItem[]
  onPinnedChange: (items: PinnedAppItem[]) => void
  notify: (t: string, ok?: boolean) => void
}) {
  const t = dict[lang]
  const [sub, setSub] = useState<'installed' | 'foss'>('installed')
  const [apps, setApps] = useState<AppInfo[]>([])
  const [foss, setFoss] = useState<FossAppStatus[]>([])
  const [filter, setFilter] = useState<'user' | 'system' | 'disabled'>('user')
  const [q, setQ] = useState('')
  const [uploadPct, setUploadPct] = useState<number | null>(null)
  const [dragOver, setDragOver] = useState(false)
  const [updatingId, setUpdatingId] = useState<string | null>(null)
  const fileRef = useRef<HTMLInputElement>(null)

  const pinnedSet = useMemo(() => new Set(pinned.map((p) => p.packageName)), [pinned])

  const loadApps = useCallback(async () => {
    const r = await api.getApps()
    setApps(r.items)
  }, [])

  const loadFoss = useCallback(async () => {
    const r = await api.getFoss()
    setFoss(r.items)
  }, [])

  useEffect(() => {
    loadApps()
    loadFoss()
  }, [loadApps, loadFoss])

  const handleFile = async (file: File) => {
    if (!file.name.endsWith('.apk')) {
      notify('Select an .apk file', false)
      return
    }
    setUploadPct(0)
    try {
      const r = await api.uploadApk(file, setUploadPct)
      await loadApps()
      notify(r.ok ? `Installed ${file.name}` : r.message || 'Install failed', r.ok)
    } catch (e) {
      notify((e as Error).message, false)
    } finally {
      setUploadPct(null)
    }
  }

  const filteredApps = useMemo(
    () =>
      apps.filter((a) => {
        if (filter === 'user' && a.isSystem) return false
        if (filter === 'system' && !a.isSystem) return false
        if (filter === 'disabled' && a.enabled) return false
        if (q && !a.label.toLowerCase().includes(q.toLowerCase()) && !a.packageName.toLowerCase().includes(q.toLowerCase())) {
          return false
        }
        return true
      }),
    [apps, filter, q]
  )

  return (
    <div className="space-y-4">
      <div
        onDragOver={(e) => {
          e.preventDefault()
          setDragOver(true)
        }}
        onDragLeave={() => setDragOver(false)}
        onDrop={(e) => {
          e.preventDefault()
          setDragOver(false)
          const f = e.dataTransfer.files[0]
          if (f) handleFile(f)
        }}
        onClick={() => fileRef.current?.click()}
        className={`rounded-lg border border-dashed p-4 flex items-center justify-between cursor-pointer transition-colors ${
          dragOver ? 'border-[#F4F4F5] bg-[#18181B]' : 'border-[#27272A] bg-[#111114] hover:border-[#3F3F46]'
        }`}
      >
        <div className="flex items-center gap-3">
          <Upload className="w-4 h-4 text-[#A1A1AA]" />
          <div className="text-xs">
            <span className="text-[#F4F4F5] font-medium">{t.sideloadTitle}</span>
            <span className="text-[#71717A] ml-2">{t.sideloadHint}</span>
          </div>
        </div>
        {uploadPct !== null && (
          <span className="text-xs font-mono text-[#F4F4F5]">
            {uploadPct < 100 ? `${uploadPct}%` : t.installing}
          </span>
        )}
        <input
          ref={fileRef}
          type="file"
          accept=".apk"
          className="hidden"
          onChange={(e) => {
            const f = e.target.files?.[0]
            if (f) handleFile(f)
            e.target.value = ''
          }}
        />
      </div>

      <div className="flex items-center justify-between gap-3 flex-wrap">
        <div className="flex gap-1.5">
          <button
            onClick={() => setSub('installed')}
            className={`px-3 py-1.5 rounded-md text-xs border ${
              sub === 'installed'
                ? 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
                : 'bg-[#111114] border-[#222228] text-[#A1A1AA]'
            }`}
          >
            {t.installed} ({apps.length})
          </button>
          <button
            onClick={() => setSub('foss')}
            className={`px-3 py-1.5 rounded-md text-xs border ${
              sub === 'foss'
                ? 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
                : 'bg-[#111114] border-[#222228] text-[#A1A1AA]'
            }`}
          >
            {t.fossUpdates}
          </button>
        </div>

        {sub === 'installed' && (
          <div className="flex gap-1.5">
            {(['user', 'system', 'disabled'] as const).map((f) => (
              <button
                key={f}
                onClick={() => setFilter(f)}
                className={`px-2.5 py-1 rounded-md text-xs border capitalize ${
                  filter === f
                    ? 'bg-[#18181B] border-[#27272A] text-[#F4F4F5]'
                    : 'bg-[#111114] border-[#222228] text-[#A1A1AA]'
                }`}
              >
                {f}
              </button>
            ))}
          </div>
        )}
      </div>

      {sub === 'installed' ? (
        <>
          <div className="relative">
            <Search className="w-3.5 h-3.5 text-[#71717A] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder={t.filterPlaceholder}
              className="w-full pl-9 pr-3 py-1.5 rounded-md border border-[#222228] bg-[#111114] text-xs text-[#F4F4F5] placeholder-[#71717A] focus:outline-none focus:border-[#3F3F46]"
            />
          </div>
          <div className="rounded-lg border border-[#222228] bg-[#111114] divide-y divide-[#222228]">
            {filteredApps.map((a) => {
              const isPinned = pinnedSet.has(a.packageName)
              return (
                <div key={a.packageName} className="px-4 py-2.5 flex flex-wrap items-center justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-medium">{a.label}</span>
                      {a.versionName && (
                        <span className="text-[11px] font-mono text-[#71717A]">v{a.versionName}</span>
                      )}
                      {!a.enabled && (
                        <span className="text-[10px] px-1.5 py-0.5 rounded bg-[#18181B] border border-[#27272A] text-amber-400">
                          Off
                        </span>
                      )}
                    </div>
                    <div className="text-xs font-mono text-[#71717A] truncate">{a.packageName}</div>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <IconBtn
                      title={isPinned ? t.unpin : t.pin}
                      onClick={async () => {
                        const r = await api.togglePinnedApp(a.packageName)
                        onPinnedChange(r.items)
                      }}
                    >
                      {isPinned ? <PinOff className="w-3.5 h-3.5 text-emerald-400" /> : <Pin className="w-3.5 h-3.5" />}
                    </IconBtn>
                    <IconBtn
                      title={t.launch}
                      onClick={async () => {
                        const r = await api.appAction(a.packageName, 'launch')
                        notify(r.ok ? a.label : r.message || 'Failed', r.ok)
                      }}
                    >
                      <Play className="w-3.5 h-3.5" />
                    </IconBtn>
                    <IconBtn
                      title={a.enabled ? 'Disable' : 'Enable'}
                      onClick={async () => {
                        const r = await api.appAction(a.packageName, a.enabled ? 'disable' : 'enable')
                        await loadApps()
                        notify(`${a.label}`, r.ok)
                      }}
                    >
                      <Power className="w-3.5 h-3.5" />
                    </IconBtn>
                    <IconBtn
                      title={t.stop}
                      onClick={async () => {
                        const r = await api.appAction(a.packageName, 'force_stop')
                        notify(`Stopped ${a.label}`, r.ok)
                      }}
                    >
                      <Square className="w-3.5 h-3.5" />
                    </IconBtn>
                    <IconBtn
                      title="Clear Data"
                      onClick={async () => {
                        if (!confirm(`Clear data for ${a.label}?`)) return
                        const r = await api.appAction(a.packageName, 'clear_data')
                        notify(`Cleared ${a.label}`, r.ok)
                      }}
                    >
                      <RotateCcw className="w-3.5 h-3.5" />
                    </IconBtn>
                    {!a.isSystem && (
                      <IconBtn
                        title="Uninstall"
                        danger
                        onClick={async () => {
                          if (!confirm(`Uninstall ${a.label}?`)) return
                          const r = await api.appAction(a.packageName, 'uninstall')
                          await loadApps()
                          notify(`Uninstalled ${a.label}`, r.ok)
                        }}
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </IconBtn>
                    )}
                  </div>
                </div>
              )
            })}
          </div>
        </>
      ) : (
        <div className="rounded-lg border border-[#222228] bg-[#111114] divide-y divide-[#222228]">
          {foss.map((f) => (
            <div key={f.id} className="px-4 py-3 flex items-center justify-between gap-4">
              <div>
                <div className="text-sm font-medium">{f.name}</div>
                <div className="text-xs font-mono text-[#71717A]">
                  {f.installedVersion ?? '—'} → {f.latestVersion ?? f.error ?? '—'}
                </div>
              </div>
              <button
                disabled={!f.downloadUrl || updatingId === f.id}
                onClick={async () => {
                  setUpdatingId(f.id)
                  const r = await api.updateFoss(f.id)
                  await loadFoss()
                  await loadApps()
                  setUpdatingId(null)
                  notify(r.ok ? `${f.name} updated` : r.message || 'Update failed', r.ok)
                }}
                className={`px-3 py-1.5 rounded-md text-xs border ${
                  f.updateAvailable
                    ? 'bg-[#F4F4F5] text-[#09090B] border-[#F4F4F5] font-medium'
                    : 'bg-[#18181B] text-[#A1A1AA] border-[#27272A]'
                } disabled:opacity-40`}
              >
                {updatingId === f.id ? t.installing : f.updateAvailable ? t.update : t.reinstall}
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

function RemoteTab({ lang, notify }: { lang: Lang; notify: (t: string, ok?: boolean) => void }) {
  const t = dict[lang]
  const [screenTs, setScreenTs] = useState(Date.now())
  const [autoRefresh, setAutoRefresh] = useState(false)
  const [text, setText] = useState('')
  const [wsConnected, setWsConnected] = useState(false)
  const wsRef = useRef<WebSocket | null>(null)

  useEffect(() => {
    const ws = createRemoteWebSocket()
    wsRef.current = ws
    ws.onopen = () => setWsConnected(true)
    ws.onclose = () => setWsConnected(false)
    ws.onerror = () => setWsConnected(false)
    return () => {
      ws.close()
      wsRef.current = null
    }
  }, [])

  useEffect(() => {
    if (!autoRefresh) return
    const id = setInterval(() => setScreenTs(Date.now()), 2000)
    return () => clearInterval(id)
  }, [autoRefresh])

  const key = async (k: string) => {
    const ws = wsRef.current
    if (ws && ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify({ type: 'key', keyCode: k }))
    } else {
      await api.sendKey(k)
    }
    setTimeout(() => setScreenTs(Date.now()), 300)
  }

  return (
    <div className="grid lg:grid-cols-5 gap-4">
      <div className="lg:col-span-3 rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-3">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <span className="text-xs font-medium text-[#A1A1AA]">{t.tvScreen}</span>
            <span className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded bg-[#18181B] border border-[#222228] text-[10px] font-mono text-[#A1A1AA]">
              <StatusDot state={wsConnected ? 'ok' : 'warn'} />
              {wsConnected ? t.wsLive : t.wsHttp}
            </span>
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={() => setAutoRefresh((v) => !v)}
              className={`px-2.5 py-1 rounded text-xs border ${
                autoRefresh
                  ? 'bg-[#27272A] border-[#3F3F46] text-[#F4F4F5]'
                  : 'bg-[#18181B] border-[#222228] text-[#A1A1AA]'
              }`}
            >
              {t.auto2s}
            </button>
            <ActionButton label={t.refresh} onClick={() => setScreenTs(Date.now())} />
            <a
              href={`/api/v1/screen.png?t=${screenTs}${getStoredToken() ? `&token=${encodeURIComponent(getStoredToken())}` : ''}`}
              download="tv-screen.png"
              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-md border border-[#222228] bg-[#18181B] text-xs text-[#A1A1AA] hover:text-[#F4F4F5]"
            >
              <Download className="w-3.5 h-3.5" />
            </a>
          </div>
        </div>
        <div className="aspect-video bg-[#09090B] rounded border border-[#222228] overflow-hidden flex items-center justify-center">
          <img
            src={`/api/v1/screen.png?t=${screenTs}${getStoredToken() ? `&token=${encodeURIComponent(getStoredToken())}` : ''}`}
            alt="TV Screen"
            className="w-full h-full object-contain"
          />
        </div>
      </div>

      <div className="lg:col-span-2 rounded-lg border border-[#222228] bg-[#111114] p-4 flex flex-col justify-between gap-4">
        <div className="flex flex-col items-center gap-2 py-2">
          <RemoteBtn onClick={() => key('KEYCODE_DPAD_UP')} icon={<ArrowUp className="w-4 h-4" />} />
          <div className="flex items-center gap-2">
            <RemoteBtn onClick={() => key('KEYCODE_DPAD_LEFT')} icon={<ArrowLeft className="w-4 h-4" />} />
            <button
              onClick={() => key('KEYCODE_DPAD_CENTER')}
              className="w-12 h-12 rounded-md border border-[#3F3F46] bg-[#18181B] hover:bg-[#27272A] text-xs font-medium flex items-center justify-center"
            >
              OK
            </button>
            <RemoteBtn onClick={() => key('KEYCODE_DPAD_RIGHT')} icon={<ArrowRight className="w-4 h-4" />} />
          </div>
          <RemoteBtn onClick={() => key('KEYCODE_DPAD_DOWN')} icon={<ArrowDown className="w-4 h-4" />} />
        </div>

        <div className="grid grid-cols-3 gap-2">
          <ActionButton label="Back" onClick={() => key('KEYCODE_BACK')} />
          <ActionButton label="Home" onClick={() => key('KEYCODE_HOME')} />
          <ActionButton label="Menu" onClick={() => key('KEYCODE_MENU')} />
          <ActionButton label="Vol -" onClick={() => key('KEYCODE_VOLUME_DOWN')} />
          <ActionButton label="Mute" onClick={() => key('KEYCODE_VOLUME_MUTE')} />
          <ActionButton label="Vol +" onClick={() => key('KEYCODE_VOLUME_UP')} />
        </div>

        <form
          onSubmit={async (e) => {
            e.preventDefault()
            if (!text) return
            const ws = wsRef.current
            if (ws && ws.readyState === WebSocket.OPEN) {
              ws.send(JSON.stringify({ type: 'text', text }))
              setText('')
              notify('Text sent')
            } else {
              const r = await api.sendText(text)
              if (r.ok) setText('')
              notify(r.ok ? 'Text sent' : r.message || 'Failed', r.ok)
            }
          }}
          className="flex gap-1.5"
        >
          <input
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder={t.typeToTv}
            className="flex-1 px-2.5 py-1.5 rounded-md border border-[#222228] bg-[#09090B] text-xs focus:outline-none focus:border-[#3F3F46]"
          />
          <button
            type="submit"
            className="px-3 py-1.5 rounded-md border border-[#27272A] bg-[#18181B] hover:bg-[#27272A] text-xs"
          >
            <Send className="w-3.5 h-3.5" />
          </button>
        </form>
      </div>
    </div>
  )
}

function SettingsTab({
  lang,
  prefs,
  onPrefsChange,
  notify
}: {
  lang: Lang
  prefs: UserPreferences | null
  onPrefsChange: () => void
  notify: (t: string, ok?: boolean) => void
}) {
  const t = dict[lang]
  const [qol, setQol] = useState<QolSettings | null>(null)
  const [city, setCity] = useState(prefs?.weatherCity ?? '')
  const importRef = useRef<HTMLInputElement>(null)

  useEffect(() => {
    setCity(prefs?.weatherCity ?? '')
  }, [prefs?.weatherCity])

  const loadQol = useCallback(async () => {
    const r = await api.getQol()
    setQol(r)
  }, [])

  useEffect(() => {
    loadQol()
  }, [loadQol])

  return (
    <div className="space-y-4">
      {/* Language & Overview Widgets */}
      <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-4">
        <div className="flex items-center justify-between">
          <span className="text-sm font-medium">{t.language}</span>
          <div className="flex gap-1.5">
            {(['ru', 'en'] as const).map((l) => (
              <button
                key={l}
                onClick={async () => {
                  await api.updatePreferences({ language: l })
                  onPrefsChange()
                }}
                className={`px-3 py-1 rounded-md text-xs uppercase border ${
                  lang === l
                    ? 'bg-[#27272A] border-[#3F3F46] text-[#F4F4F5]'
                    : 'bg-[#18181B] border-[#222228] text-[#A1A1AA]'
                }`}
              >
                {l}
              </button>
            ))}
          </div>
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-[#222228]">
          <span className="text-sm">{t.greetingToggle}</span>
          <ToggleSwitch
            checked={prefs?.showGreeting ?? true}
            onChange={async (v) => {
              await api.updatePreferences({ showGreeting: v })
              onPrefsChange()
            }}
          />
        </div>

        <div className="space-y-2.5 pt-3 border-t border-[#222228]">
          <div className="flex items-center justify-between">
            <span className="text-sm">{t.weatherToggle}</span>
            <ToggleSwitch
              checked={prefs?.showWeather ?? true}
              onChange={async (v) => {
                await api.updatePreferences({ showWeather: v })
                onPrefsChange()
              }}
            />
          </div>
          <div className="flex gap-2">
            <input
              value={city}
              onChange={(e) => setCity(e.target.value)}
              placeholder={t.weatherCityPlaceholder}
              className="flex-1 px-2.5 py-1.5 rounded-md border border-[#222228] bg-[#09090B] text-xs focus:outline-none focus:border-[#3F3F46]"
            />
            <ActionButton
              label={t.save}
              onClick={async () => {
                await api.updatePreferences({ weatherCity: city })
                onPrefsChange()
                notify('Weather city updated')
              }}
            />
          </div>
        </div>
      </div>

      {/* Animations */}
      <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-3">
        <div className="text-sm font-medium">{t.animations}</div>
        <div className="flex gap-2">
          {[0, 0.5, 1.0].map((s) => {
            const active = qol && Math.abs(qol.animationScale - s) < 0.05
            return (
              <button
                key={s}
                onClick={async () => {
                  const r = await api.setAnimations(s)
                  await loadQol()
                  notify(`${s}x`, r.ok)
                }}
                className={`px-3 py-1.5 rounded-md text-xs font-mono border ${
                  active
                    ? 'bg-[#27272A] border-[#3F3F46] text-[#F4F4F5]'
                    : 'bg-[#18181B] border-[#222228] text-[#A1A1AA]'
                }`}
              >
                {s}x
              </button>
            )
          })}
        </div>
      </div>

      {/* Companion API Auth */}
      <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-3">
        <div className="flex items-center justify-between">
          <span className="text-sm font-medium">{t.companionApi}</span>
          <ToggleSwitch
            checked={prefs?.authRequired ?? false}
            onChange={async (v) => {
              if (v && prefs?.apiToken) setStoredToken(prefs.apiToken)
              await api.updatePreferences({ authRequired: v })
              onPrefsChange()
            }}
          />
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <code className="flex-1 px-2.5 py-1.5 rounded bg-[#09090B] border border-[#222228] text-xs font-mono text-[#A1A1AA] truncate">
            {prefs?.apiToken ?? '—'}
          </code>
          <ActionButton
            icon={<Copy className="w-3.5 h-3.5" />}
            label={t.copyToken}
            onClick={() => {
              if (prefs?.apiToken) {
                navigator.clipboard.writeText(prefs.apiToken)
                notify('Token copied')
              }
            }}
          />
          <ActionButton
            label={t.regenerateToken}
            onClick={async () => {
              const r = await api.regenerateToken()
              if (prefs?.authRequired) setStoredToken(r.apiToken)
              onPrefsChange()
              notify('Token regenerated')
            }}
          />
        </div>
      </div>

      {/* Profile Backup */}
      <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-3">
        <div className="text-sm font-medium">{t.profileBackup}</div>
        <div className="flex gap-2">
          <ActionButton
            label={t.exportJson}
            onClick={async () => {
              const cfg = await api.exportConfig()
              const blob = new Blob([JSON.stringify(cfg, null, 2)], { type: 'application/json' })
              const url = URL.createObjectURL(blob)
              const a = document.createElement('a')
              a.href = url
              a.download = 'tvdeck-profile.json'
              a.click()
              URL.revokeObjectURL(url)
            }}
          />
          <ActionButton label={t.importJson} onClick={() => importRef.current?.click()} />
          <input
            ref={importRef}
            type="file"
            accept=".json"
            className="hidden"
            onChange={async (e) => {
              const f = e.target.files?.[0]
              if (!f) return
              try {
                const parsed = JSON.parse(await f.text())
                const r = await api.importConfig(parsed)
                onPrefsChange()
                notify(r.ok ? 'Profile imported' : r.message || 'Failed', r.ok)
              } catch {
                notify('Invalid JSON', false)
              }
              e.target.value = ''
            }}
          />
        </div>
      </div>
    </div>
  )
}

function ProgressMetricCard({
  icon,
  label,
  value,
  sub,
  pct
}: {
  icon: React.ReactNode
  label: string
  value: string
  sub: string
  pct: number
}) {
  return (
    <div className="rounded-lg border border-[#222228] bg-[#111114] p-4 space-y-2.5">
      <div className="flex items-center justify-between">
        <span className="text-xs text-[#71717A]">{label}</span>
        {icon}
      </div>
      <div className="text-lg font-semibold font-mono text-[#F4F4F5]">{value}</div>
      <div className="h-1.5 rounded-full bg-[#222228] overflow-hidden">
        <div className="h-full bg-[#F4F4F5] rounded-full transition-all" style={{ width: `${Math.min(100, pct)}%` }} />
      </div>
      {sub && <div className="text-[11px] text-[#71717A]">{sub}</div>}
    </div>
  )
}

function ToggleSwitch({ checked, onChange }: { checked: boolean; onChange: (v: boolean) => void }) {
  return (
    <button
      onClick={() => onChange(!checked)}
      className={`w-10 h-5 rounded-full transition-colors p-0.5 shrink-0 ${
        checked ? 'bg-emerald-600' : 'bg-[#27272A]'
      }`}
    >
      <span
        className={`block w-4 h-4 rounded-full bg-white transition-transform ${
          checked ? 'translate-x-5' : 'translate-x-0'
        }`}
      />
    </button>
  )
}

function ActionButton({
  label,
  icon,
  onClick,
  danger
}: {
  label: string
  icon?: React.ReactNode
  onClick: () => void
  danger?: boolean
}) {
  return (
    <button
      onClick={onClick}
      className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs border transition-colors ${
        danger
          ? 'bg-[#18181B] border-[#3F3F46] text-red-400 hover:bg-red-950/30'
          : 'bg-[#18181B] border-[#27272A] text-[#F4F4F5] hover:bg-[#27272A]'
      }`}
    >
      {icon}
      <span>{label}</span>
    </button>
  )
}

function IconBtn({
  children,
  title,
  onClick,
  danger
}: {
  children: React.ReactNode
  title: string
  onClick: () => void
  danger?: boolean
}) {
  return (
    <button
      title={title}
      onClick={onClick}
      className={`p-1.5 rounded border border-[#222228] bg-[#18181B] hover:bg-[#27272A] ${
        danger ? 'text-red-400' : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
      }`}
    >
      {children}
    </button>
  )
}

function RemoteBtn({ icon, onClick }: { icon: React.ReactNode; onClick: () => void }) {
  return (
    <button
      onClick={onClick}
      className="w-12 h-12 rounded-md border border-[#222228] bg-[#18181B] hover:bg-[#27272A] flex items-center justify-center text-[#F4F4F5]"
    >
      {icon}
    </button>
  )
}
