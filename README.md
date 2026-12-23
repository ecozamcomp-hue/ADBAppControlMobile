<p align="center">
  <img src="docs/banner.png" width="100%" alt="ADB AppControl Mobile Banner" />
</p>

<h1 align="center">ADB AppControl Mobile</h1>

<p align="center">
  <b>Version: 4.4.0</b> &nbsp;•&nbsp;
  <b>Android 8.0+</b> &nbsp;•&nbsp;
  <b>Kotlin & Jetpack Compose</b>
</p>

<p align="center">
  <a href="../releases/latest">
    <b>⬇️ Скачать последний APK / Download Latest APK (v4.4.0)</b>
  </a>
</p>

## 🇷🇺 Описание (Русский)

**ADB AppControl Mobile** — универсальный клиент беспроводного ADB на **Kotlin + Jetpack Compose** для управления смартфонами, планшетами, Android TV и автомагнитолами по Wi-Fi без ПК.

### Основные возможности
* **Wi-Fi ADB и сопряжение:** подключение по `IP:5555` и беспроводное сопряжение Android 11+ по 6-значному коду.
* **Консоль ADB Shell:** встроенный терминал с пресетами и выводом лога.
* **Защита от кирпича (Anti-Brick Guard):** системные и аппаратные пакеты (`.mcu`, `.canbus`, `.bt`, `.radio`) подсвечиваются красным и блокируются от удаления.
* **Твики и настройки:** Private DNS, DPI, частота экрана, смена лаунчера и редактор `system` / `secure` / `global`.

---

## 🇬🇧 Overview (English)

**ADB AppControl Mobile** is a native Kotlin & Jetpack Compose tool for managing phones, tablets, Android TVs, and car stereos via Wi-Fi without a computer.

### Key Features
* **Wireless ADB & Pairing:** Connect over `IP:5555` or pair Android 11+ devices using a 6-digit code.
* **Built-in Shell Console:** Run custom shell commands with quick presets and copyable terminal logs.
* **Anti-Brick Guard:** Locks core system services and automotive hardware packages (`.mcu`, `.canbus`, `.bt`, `.radio`) in red while allowing safe management of user apps.
* **System Tweaks & Settings:** Configure Private DNS, display DPI, refresh rate, default launcher, and `system`, `secure`, or `global` tables.

---

## 🇨🇳 简介 (中文)

**ADB AppControl Mobile** 是一款基于 **Kotlin + Jetpack Compose** 开发的原生无线 ADB 管理工具，无需电脑即可通过 Wi-Fi 管理智能手机、平板电脑、Android TV 和车载中控设备。

### 核心功能
* **无线 ADB 与配对：** 支持通过 `IP:5555` 连接，以及 Android 11+ 的 6 位配对码无线调试。
* **内置 ADB Shell 命令行：** 支持直接运行自定义 Shell 命令、快捷指令预设及可复制的终端日志输出。
* **防变砖保护 (Anti-Brick Guard)：** 自动识别并红色锁定系统核心组件及车载硬件驱动（`.mcu`、`.canbus`、`.bt`、`.radio` 等），安全管理第三方应用。
* **系统微调与设置编辑器：** 支持修改 Private DNS、屏幕 DPI、刷新率、默认启动器，以及直接读写 `system`、`secure`、`global` 系统设置表。
---

### 📸 Интерфейс / Interface Preview

<p align="center">
  <img src="docs/screen_apps.png" width="42%" alt="Русский интерфейс" />
  &nbsp;&nbsp;
  <img src="docs/screen__apps.png" width="42%" alt="English Interface" />
</p>

### Build from Source
```bash
./gradlew assembleRelease
```

---

## ⚠️ Disclaimer
All actions are performed at your own risk. Verify commands before running them.
