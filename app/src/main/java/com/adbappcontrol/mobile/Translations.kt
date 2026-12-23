package com.adbappcontrol.mobile

enum class TextId {
    DEVICE, APPS, TWEAKS, REMOTE, DIAGNOSTICS, CONNECT, DISCONNECT, PAIR, PAIR_CODE,
    CONNECTED, CONNECTING, DISCONNECTED, ERROR, ADDRESS, PORT, SAVED, REFRESH,
    ALL, THIRD_PARTY, SYSTEM, DISABLED, SEARCH, FREEZE, ENABLE, UNINSTALL, CLEAR_CACHE,
    PROTECTED, CANCEL, CONFIRM, PRIVATE_DNS, AUTO_DNS, ANIMATIONS, DENSITY, RESET,
    REFRESH_RATE, FORCE_IDLE, RELEASE_IDLE, SEND, INPUT_TEXT, HOME, BACK, MENU,
    HARDWARE, EXPRESS, CRASH, ANR, BACKUP, OPERATION_OK, PAIR_OK, LOADING, REMOVE_ADDRESS
}

private data class Translation(val en: String, val ru: String, val zh: String)

private val dictionary = mapOf(
    TextId.DEVICE to Translation("Device", "Устройство", "设备"),
    TextId.APPS to Translation("Apps", "Приложения", "应用"),
    TextId.TWEAKS to Translation("Tweaks", "Твики", "调整"),
    TextId.REMOTE to Translation("TV Remote", "Пульт ТВ", "电视遥控"),
    TextId.DIAGNOSTICS to Translation("Diagnostics", "Диагностика", "诊断"),
    TextId.CONNECT to Translation("Connect", "Подключить", "连接"),
    TextId.DISCONNECT to Translation("Disconnect", "Отключить", "断开连接"),
    TextId.PAIR to Translation("Wireless pairing", "Сопряжение по Wi-Fi", "无线配对"),
    TextId.PAIR_CODE to Translation("6-digit pairing code", "6-значный код сопряжения", "六位配对码"),
    TextId.CONNECTED to Translation("Connected", "Подключено", "已连接"),
    TextId.CONNECTING to Translation("Connecting", "Подключение", "连接中"),
    TextId.DISCONNECTED to Translation("Disconnected", "Не подключено", "未连接"),
    TextId.ERROR to Translation("Error", "Ошибка", "错误"),
    TextId.ADDRESS to Translation("IP address", "IP-адрес", "IP 地址"),
    TextId.PORT to Translation("Port", "Порт", "端口"),
    TextId.SAVED to Translation("Saved devices", "Сохранённые устройства", "已保存的设备"),
    TextId.REFRESH to Translation("Refresh", "Обновить", "刷新"),
    TextId.ALL to Translation("All", "Все", "全部"),
    TextId.THIRD_PARTY to Translation("Third-party", "Сторонние", "第三方"),
    TextId.SYSTEM to Translation("System", "Системные", "系统"),
    TextId.DISABLED to Translation("Disabled", "Отключённые", "已停用"),
    TextId.SEARCH to Translation("Search packages", "Поиск пакетов", "搜索软件包"),
    TextId.FREEZE to Translation("Freeze", "Заморозить", "冻结"),
    TextId.ENABLE to Translation("Enable", "Включить", "启用"),
    TextId.UNINSTALL to Translation("Uninstall", "Удалить приложение", "卸载应用"),
    TextId.CLEAR_CACHE to Translation("Clear cache", "Очистить кэш", "清除缓存"),
    TextId.PROTECTED to Translation("Protected by Anti-Brick Guard", "Защищено Anti-Brick Guard", "受防变砖保护"),
    TextId.CANCEL to Translation("Cancel", "Отмена", "取消"),
    TextId.CONFIRM to Translation("Confirm", "Подтвердить", "确认"),
    TextId.PRIVATE_DNS to Translation("AdGuard Private DNS", "Частный DNS AdGuard", "AdGuard 私人 DNS"),
    TextId.AUTO_DNS to Translation("Automatic DNS", "Автоматический DNS", "自动 DNS"),
    TextId.ANIMATIONS to Translation("Animation scale", "Скорость анимации", "动画缩放"),
    TextId.DENSITY to Translation("Display density", "Плотность экрана", "显示密度"),
    TextId.RESET to Translation("Reset", "Сбросить", "重置"),
    TextId.REFRESH_RATE to Translation("Refresh rate", "Частота обновления", "刷新率"),
    TextId.FORCE_IDLE to Translation("Force idle", "Принудительный сон", "强制休眠"),
    TextId.RELEASE_IDLE to Translation("Release idle", "Отключить принудительный сон", "退出强制休眠"),
    TextId.SEND to Translation("Send", "Отправить", "发送"),
    TextId.INPUT_TEXT to Translation("Enter text", "Введите текст", "输入文本"),
    TextId.HOME to Translation("Home", "Домой", "主页"),
    TextId.BACK to Translation("Back", "Назад", "返回"),
    TextId.MENU to Translation("Menu", "Меню", "菜单"),
    TextId.HARDWARE to Translation("Hardware check", "Проверка оборудования", "硬件检测"),
    TextId.EXPRESS to Translation("Express test", "Экспресс-тест", "快速检测"),
    TextId.CRASH to Translation("Crash logs", "Журнал сбоев", "崩溃日志"),
    TextId.ANR to Translation("ANR report", "Отчёт ANR", "ANR 报告"),
    TextId.BACKUP to Translation("Settings backup", "Резервная копия настроек", "备份设置"),
    TextId.OPERATION_OK to Translation("Operation completed", "Операция выполнена", "操作完成"),
    TextId.PAIR_OK to Translation("Paired. Enter the debugging connection port.", "Сопряжено. Введите порт подключения отладки.", "配对成功。请输入无线调试连接端口。"),
    TextId.LOADING to Translation("Loading", "Загрузка", "加载中"),
    TextId.REMOVE_ADDRESS to Translation("Remove address", "Удалить адрес", "删除地址")
)

fun tr(language: Language, id: TextId): String {
    val value = dictionary.getValue(id)
    return when (language) {
        Language.EN -> value.en
        Language.RU -> value.ru
        Language.ZH -> value.zh
    }
}
