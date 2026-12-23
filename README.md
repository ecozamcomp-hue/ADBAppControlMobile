<p align="center">
  <img src="docs/banner.png" width="100%" alt="ADB AppControl Mobile Banner" />
</p>

<h1 align="center">ADB AppControl Mobile</h1>

<p align="center">
  <b>Универсальный клиент беспроводного ADB для Android-смартфонов, планшетов, ТВ-приставок и головных устройств (ГУ)</b><br/>
  <i>Universal Wireless ADB Manager for Android Phones, Tablets, Android TV & Car Head Units</i>
</p>

---

## 🇷🇺 Описание (Русский)

**ADB AppControl Mobile** — лёгкое Android-приложение на базе **Kotlin + Jetpack Compose**, позволяющее управлять любыми Android-устройствами по сети Wi-Fi (`TCP/IP ADB` и `Wireless Debugging Android 11+`) прямо со смартфона без использования ПК.

### Основные возможности
* **Подключение и сопряжение по Wi-Fi:** поддержка классического подключения `IP:5555` и беспроводного сопряжения Android 11+ по 6-значному коду.
* **Консоль ADB Shell:** встроенная командная строка с быстрыми пресетами и сохранением вывода терминала.
* **Менеджер приложений с Anti-Brick Guard:**
  * 🔴 **Критичные и системные пакеты** автоматически распознаются (включая ядро Android, оболочки вендоров и драйверы автомагнитол `.mcu`, `.canbus`, `.bt`, `.radio`) и жёстко блокируются от случайного отключения или удаления.
  * 🟢 **Сторонние приложения** доступны для заморозки (`disable-user`), разморозки, очистки кэша, удаления и извлечения APK/APKS.
* **Менеджер лаунчеров:** просмотр установленных домашних экранов и безопасная смена основного лаунчера (с защитой от отключения единственного рабочего лаунчера).
* **Системные твики и редактор настроек:** настройка Private DNS (AdGuard), скорости анимаций, DPI экрана, частоты обновления, управления питанием (`Reboot / Recovery / Bootloader`) и чтение/запись любых параметров в таблицах `system`, `secure`, `global`.
* **Пульт ДУ и диагностика:** виртуальный пульт для Android TV / ГУ, ввод текста и снятие отчётов об оборудовании, сбоях (`crash`) и `ANR`.
* **Мультиязычность:** полная локализация интерфейса на **Русский (RU)**, **English (EN)** и **中文 (ZH)**.

### Сборка из исходников
```bash
git clone https://github.com<your-username>/ADBAppControlMobile.git
cd ADBAppControlMobile
./gradlew assembleRelease
```
*(Если файл `keystore.properties` отсутствует, сборка автоматически подпишется стандартным debug-ключом).*

---

## 🇬🇧 Overview (English)

**ADB AppControl Mobile** is a lightweight native Android utility built with **Kotlin & Jetpack Compose** for managing Android smartphones, tablets, TV boxes, and automotive head units over Wi-Fi without a PC.

### Key Features
* **Wireless ADB & Pairing:** Connect via `IP:5555` or Android 11+ Wireless Debugging pairing code.
* **Built-in ADB Shell Console:** Execute custom shell commands directly from your phone with quick presets and selectable monospace output.
* **Package Manager with Anti-Brick Guard:**
  * 🔴 **System & Critical Components** (Android core, vendor services, automotive MCU/CAN/Radio packages) are highlighted in red and strictly locked against accidental freezing or removal.
  * 🟢 **Third-party Apps** support freezing, enabling, cache clearing, uninstallation, and APK/APKS backup export.
* **Launcher Manager:** Safely switch default launchers with built-in brick protection.
* **System Tweaks & Universal Settings Editor:** Private DNS, animation scales, display DPI, refresh rate, power controls, and direct read/write access to `system`, `secure`, and `global` settings namespaces.
* **TV Remote & Diagnostics:** D-Pad remote control, text input, and hardware/crash/ANR diagnostics.

### Build from Source
```bash
./gradlew assembleRelease
```

---

## ⚠️ Disclaimer
All actions are performed at your own risk. Always verify commands before execution.
