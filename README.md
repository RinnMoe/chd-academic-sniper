<div align="center">

<img src="android/app/src/main/res/drawable-nodpi/app_brand_icon.png" alt="Logo" width="100" />

# 学术活动抢票助手 · Android

<p>
  <a href="https://github.com/sanyi-app/chd-academic-sniper/releases/latest">
    <img src="https://img.shields.io/github/v/release/sanyi-app/chd-academic-sniper?logo=github&label=GitHub%20Release&style=for-the-badge" alt="Latest Release" />
  </a>
</p>

长安大学研究生学术活动抢票、票夹管理与出勤归档助手（Android 原生 Kotlin + Jetpack Compose）。

</div>

## 下载安装

前往 [Releases](https://github.com/sanyi-app/chd-academic-sniper/releases/latest) 下载最新的 *_release.apk 安装即可。应用内置 **设置 → 关于 → 检查更新**，支持直接从 GitHub 获取后续版本更新。

## 主要功能

- **活动大厅**：校园统一身份认证直连、分类/校区/学分/时段多维筛选、实时余票探测、一键预约抢票与挂机捡漏。
- **抢票控制台**：NTP/服务器时钟毫秒级对齐、倒计时自动开火与实时日志流。
- **我的票夹 & 出勤归档**：在线退选、现场扫码核销与 1:1 检票凭证、校级+院级学术学分与科创实践学分统计、自主登记线下活动。
- **后台活动监控**：低功耗定时巡检（夜间 23:00–08:00 静默），发现新讲座立即通知提醒。
- **检查更新 & 分享应用**：应用内检测 GitHub Releases 自动下载安装，支持扫码/链接/安装包一键分享。

## 从源码构建

需要 JDK 17、Android SDK (API 34) 与 Gradle 8.9：

``bash
cd android
gradle testDebugUnitTest assembleRelease
``

详细设计说明见 [android/README.md](android/README.md)。
