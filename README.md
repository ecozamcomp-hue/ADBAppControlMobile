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

### Скриншоты / Screenshots

<p align="center">
  <img src="docs/screen_1.png" width="30%" alt="Connection Screen" />
  <img src="docs/screen_2.png" width="30%" alt="Apps Manager" />
  <img src="docs/screen_3.png" width="30%" alt="Shell Console" />
</p>

---

* **System Tweaks & Settings:** Configure Private DNS, display DPI, refresh rate, default launcher, and `system`, `secure`, or `global` tables.

### Build from Source
```bash
./gradlew assembleRelease
```

---

## ⚠️ Disclaimer
All actions are performed at your own risk. Verify commands before running them.
