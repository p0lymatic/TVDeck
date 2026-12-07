package app.p0lymatic.tvdeck.ui

import java.util.Calendar

data class TvStrings(
    val overview: String,
    val system: String,
    val apps: String,
    val settings: String,
    val adbConnected: String,
    val adbAuth: String,
    val adbDisconnected: String,
    val storage: String,
    val free: String,
    val ram: String,
    val quickLaunch: String,
    val webAccess: String,
    val companionPair: String,
    val qrWebHint: String,
    val qrPairHint: String,
    val qrAuthHint: String,
    val trimCache: String,
    val localsendBg: String,
    val reconnectAdb: String,
    val rebootTv: String,
    val launcher: String,
    val services: String,
    val network: String,
    val active: String,
    val current: String,
    val select: String,
    val notInstalled: String,
    val cleanPreset: String,
    val restoreStock: String,
    val fossUpdates: String,
    val userApps: String,
    val update: String,
    val reinstall: String,
    val open: String,
    val pin: String,
    val unpin: String,
    val language: String,
    val greeting: String,
    val weather: String,
    val cityAuto: String,
    val animations: String,
    val webServer: String,
    val autostart: String,
    val companionAuth: String,
    val regenerateToken: String,
    val enabled: String,
    val disabled: String,
    val feelsLike: String,
    val keepWifiAwake: String,
    val watchdogLocalSend: String
)

fun getTvStrings(lang: String): TvStrings = if (lang == "en") {
    TvStrings(
        overview = "Overview",
        system = "System",
        apps = "Apps",
        settings = "Settings",
        adbConnected = "ADB Connected",
        adbAuth = "Authorize on TV",
        adbDisconnected = "ADB Disconnected",
        storage = "Storage",
        free = "free",
        ram = "RAM",
        quickLaunch = "Quick Launch",
        webAccess = "Web UI",
        companionPair = "Companion Pair",
        qrWebHint = "Open in browser on PC or phone",
        qrPairHint = "Scan in companion app to pair",
        qrAuthHint = "Allow USB debugging in Android dialog",
        trimCache = "Trim Cache",
        localsendBg = "LocalSend BG",
        reconnectAdb = "Reconnect ADB",
        rebootTv = "Reboot TV",
        launcher = "Launcher",
        services = "Services",
        network = "Network",
        active = "Active",
        current = "Current",
        select = "Select",
        notInstalled = "Not Installed",
        cleanPreset = "Preset: Clean TV",
        restoreStock = "Restore Stock",
        fossUpdates = "FOSS Updates",
        userApps = "User Apps",
        update = "Update",
        reinstall = "Reinstall",
        open = "Open",
        pin = "Pin",
        unpin = "Unpin",
        language = "Language",
        greeting = "Time-of-day greeting",
        weather = "Weather (wttr.in)",
        cityAuto = "Auto by IP",
        animations = "Animation Scale",
        webServer = "Web Server",
        autostart = "Start on Boot",
        companionAuth = "API Token Auth",
        regenerateToken = "Regenerate Token",
        enabled = "On",
        disabled = "Off",
        feelsLike = "feels like",
        keepWifiAwake = "Keep Wi-Fi Awake",
        watchdogLocalSend = "LocalSend Watchdog"
    )
} else {
    TvStrings(
        overview = "Обзор",
        system = "Система",
        apps = "Приложения",
        settings = "Настройки",
        adbConnected = "ADB подключён",
        adbAuth = "Подтвердите на ТВ",
        adbDisconnected = "ADB отключён",
        storage = "Память",
        free = "свободно",
        ram = "RAM",
        quickLaunch = "Быстрый запуск",
        webAccess = "Веб-доступ",
        companionPair = "Пейринг компаньона",
        qrWebHint = "Откройте адрес в браузере на ПК или телефоне",
        qrPairHint = "Отсканируйте в приложении-компаньоне",
        qrAuthHint = "Разрешите отладку в окне Android на экране",
        trimCache = "Очистить кэш",
        localsendBg = "LocalSend в фон",
        reconnectAdb = "Переподключить ADB",
        rebootTv = "Перезагрузка ТВ",
        launcher = "Лаунчер",
        services = "Сервисы",
        network = "Сеть",
        active = "Активен",
        current = "Текущий",
        select = "Выбрать",
        notInstalled = "Не установлен",
        cleanPreset = "Пресет: Чистый ТВ",
        restoreStock = "Откат к стоку",
        fossUpdates = "FOSS-обновления",
        userApps = "Пользовательские",
        update = "Обновить",
        reinstall = "Переустановить",
        open = "Открыть",
        pin = "Закрепить",
        unpin = "Открепить",
        language = "Язык",
        greeting = "Приветствие",
        weather = "Погода (wttr.in)",
        cityAuto = "Авто по IP",
        animations = "Анимации",
        webServer = "Веб-сервер",
        autostart = "Автозапуск",
        companionAuth = "Защита API токеном",
        regenerateToken = "Обновить токен",
        enabled = "Вкл",
        disabled = "Выкл",
        feelsLike = "ощущается",
        keepWifiAwake = "Не усыплять Wi-Fi",
        watchdogLocalSend = "Автоподъём LocalSend"
    )
}

fun getTvGreeting(lang: String): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return if (lang == "en") {
        when (h) {
            in 5..11 -> "Good morning 🌅"
            in 12..17 -> "Good afternoon ☀️"
            in 18..22 -> "Good evening 🌆"
            else -> "Good night 🌙"
        }
    } else {
        when (h) {
            in 5..11 -> "Доброго утра 🌅"
            in 12..17 -> "Доброго дня ☀️"
            in 18..22 -> "Доброго вечера 🌆"
            else -> "Доброй ночи 🌙"
        }
    }
}
