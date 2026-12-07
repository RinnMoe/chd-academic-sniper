# 学术活动抢票助手 · Android 版

长安大学学术活动抢票、票夹管理与出勤归档客户端，基于 **Kotlin + Jetpack Compose + Material 3** 原生开发。

## 下载与更新

- **直接安装**：前往 [GitHub Releases](https://github.com/sany1i/chd-academic-sniper/releases/latest) 下载最新的 `*_release.apk` 安装即可（需允许安装未知来源应用）。
- **应用内检查更新**：支持在 **设置 → 关于 → 检查更新** 中检测 GitHub Releases 新版本、流式下载 APK 并自动唤起系统安装器；当校园网或共享出口触发 GitHub API 60 次/小时限流时，会自动降级走网页端 `releases/latest` 解析，避免检查失败。
- **一键分享**：在 **设置 → 关于 → 分享应用** 中支持面对面扫码下载、系统分享链接或直接发送本机安装包给同学。

## 核心功能

### 1. 校园统一身份认证登录
- 应用内 WebView 直接走学校统一身份认证（CAS）自动提取凭证并同步学籍档案，无需手动抓包。
- 仅记住上次登录的学号，**绝不保存密码**；通过 `network_security_config.xml` 仅对 `ids.chd.edu.cn` 放行初始跳转明文，其余通信全部强制 HTTPS。

### 2. 活动大厅
- **双模式同步**：支持轻量刷新首页（不丢失历史缓存）与全量同步全校活动；后台切回前台时自动检测缓存新鲜度。
- **多维筛选与搜索**：支持关键词搜索及分类、校区、状态、认定学分、活动时段五维筛选（筛选面板随列表滚动，小屏也能完整查看）。
- **实时余票探测**：卡片点击直接查看活动详情；底栏余票徽章点击即可实时探测余票，未探测场次不虚报。

### 3. 抢票控制台
- **毫秒级时钟对齐**：基于多样本 HTTP Date 截断补偿（+500ms）与均值估计对齐服务器时间，开抢期间自动冻结偏移防漂移；支持手动一键校准。
- **精准冲刺与合规闸门**：支持预约倒计时开火、挂机捡漏、立即抢票与「立即测试单发」；纯函数 `GrabGate` 统一约束抢票时间窗口，截止后立即停手。
- **后台保活**：支持前台常驻通知与倒计时屏幕常亮（可在设置中实时开关）。

### 4. 我的票夹与出勤归档
- **在线退选**：开讲前支持在线退选，退选按钮与右侧操作物理隔离并配二次确认。
- **现场扫码与检票凭证**：集成 CameraX + ZXing 纯离线扫码（支持相册选图，无需 GMS），核销后自动弹出 1:1 微信端检票凭证；扫码界面内置外部签到小程序核验提醒。
- **学分出勤看板**：精确区分 **学术学分（校级+院级 `a+b场`）** 与 **科创实践学分**，自动与票夹去重。
- **自主登记**：支持登记校方活动系统外的线下讲座/活动（内置日历与 24 小时制时钟点选、修改与删除），仅保存在本地统计。

### 5. 后台活动监控
- 基于系统原生 `JobScheduler` 弹性窗口（Flex Window）低功耗定时巡检新发布讲座，发现新活动时发送系统通知；
- 支持开机自启（`BootReceiver`）、夜间 `23:00–08:00` 自动静默免打扰、低电量不罢工，平时不常驻通知栏。

### 6. 界面与设备适配
- 基于 Material 3 零阴影表面色阶分层与原生矢量图标设计，完整支持浅色 / 深色模式。
- 依据实际可用宽度（`BoxWithConstraints`）自适应手机竖屏、横屏分栏、平板多列网格及系统大字体缩放。

## 本地构建

环境要求：**JDK 17**、**Android SDK (compileSdk/targetSdk 34, minSdk 24)**、**Gradle 8.9**。

```powershell
cd android
.\build.ps1                  # 构建 debug + release 并运行单元测试
.\build.ps1 -Task test       # 仅运行单元测试
.\build.ps1 -Clean           # 清理后重新构建
.\build.ps1 -Install         # 编译并通过 adb 安装到已连接设备
```

或直接调用 Gradle：

```bash
cd android
gradle testDebugUnitTest assembleRelease
```

APK 输出位置：`app/build/outputs/apk/release/app-release.apk`（`build.ps1` 会同时导出到仓库 `dist/android/` 目录）。

## 技术栈与架构

- **UI**：Jetpack Compose + Material 3 + `material-icons-extended`
- **扫码**：CameraX (`1.3.4`) + ZXing Core (`3.5.3`) 纯字节码离线解码
- **网络与存储**：标准 `HttpURLConnection` + 系统内置 `org.json` + `SharedPreferences`（无第三方网络/序列化重依赖）
- **状态管理**：抢票引擎与调度器挂载在 `Application` 容器（`AppContainer`）中，界面重建不中断倒计时

## 目录结构

```text
android/app/src/main/java/com/chd/academicsniper/
├── SniperApp.kt                  Application 入口，持有全局容器
├── MainActivity.kt               Edge-to-edge 宿主与微信分享 Token 接收
├── TokenLoginActivity.kt         WebView 校园统一身份认证登录
├── SniperService.kt              抢票前台保活服务
├── ActivityWatcherService.kt     低功耗后台活动巡检 JobService
├── BootReceiver.kt               开机自动恢复后台监控
├── core/                         核心业务层
│   ├── AppContainer.kt           依赖装配容器
│   ├── ChdApi.kt                 校方接口通信层
│   ├── Models.kt                 活动与学籍数据模型
│   ├── ConfigStore.kt            本地配置持久化
│   ├── AuthManager.kt            凭证校验与管理
│   ├── TimeSynchronizer.kt       服务器时钟校准与锁
│   ├── TimeUtil.kt               时间解析、倒计时与区间格式化
│   ├── SniperEngine.kt           核心抢票冲刺引擎
│   ├── SniperTask.kt             任务状态快照与事件
│   ├── SniperCoordinator.kt      多任务调度与合规闸门
│   ├── GrabGate.kt               抢票窗口合规判定（纯函数）
│   ├── CardAction.kt             活动卡片操作状态判定（纯函数）
│   ├── ActivityCache.kt          活动本地缓存与合并同步
│   ├── RegistrationService.kt    报名票夹、退选、扫码核销与出勤归档
│   ├── CustomAttendanceStore.kt  自主登记活动本地存储
│   ├── Classification.kt         学分、校区、时段与状态分类（纯函数）
│   ├── ActivityExt.kt            Activity 扩展属性
│   ├── TicketRows.kt             报名详情字段与状态位映射（纯函数）
│   ├── VotesLabel.kt             余票标签与计数逻辑（纯函数）
│   ├── Notifier.kt               本地系统通知与 Webhook 推送
│   ├── AppUpdater.kt             GitHub Releases 检查更新与 APK 安装器
│   └── AppSharer.kt              二维码生成、链接与安装包分享
└── ui/                           界面层
    ├── App.kt                    自适应导航壳（底部栏 / 侧边栏）与全局生命周期
    ├── AppViewModel.kt           界面状态与动作中枢
    ├── LoginBus.kt               登录结果回传通道
    ├── adaptive/WindowSize.kt    屏幕断点与边距工具
    ├── theme/                    Material 3 浅色/深色色板与中文排版
    ├── components/               通用组件（Common、QrScannerDialog）
    └── screens/                  大厅、抢票、票夹、档案、设置与自主登记弹窗

android/app/src/test/java/com/chd/academicsniper/
└── EngineRegressionTest.kt       引擎、时钟、分类、票夹、监控与更新全套单元测试
```

## 使用说明

1. **后台保活建议**：不同品牌手机系统省电策略差异较大，开启「后台活动监控」或挂机抢票前建议在系统设置中为本应用开启「无限制」电池策略与「自启动」；放票冲刺前后保持应用在前台亮屏最稳妥。
2. **现场签到提醒**：校方部分活动会使用外部微信小程序签到，使用本应用「扫码」核销前请先确认现场二维码属于学术活动系统签到码。
