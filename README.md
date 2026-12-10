# 学术活动助手 · MyCHU 移植核心

本分支是 sany1i/chd-academic-sniper 的 MyCHU 接入准备分支，原作者 sany1i，基线 [86931ad](https://github.com/sany1i/chd-academic-sniper/commit/86931ada27bb5d212a8200ac2d5136d7d186111e)。已选择性审查并同步上游 v1.4.2 至 [b6a4d00](https://github.com/sany1i/chd-academic-sniper/commit/b6a4d0046d20daa622d5055d95e7df8782dd49f9) 的余票缓存改进；独立 Android 应用、资源与完整历史回归测试仍保留在本 Fork 的 master 分支。本分支不是独立 APK，也不包含 MyCHU 的实际网络适配。

## 使用边界

- src/commonMain 是无 Android/JVM 平台 API、无凭证、无 HTTP 实现的 Kotlin 业务核心；当前 Gradle 仅配置 JVM 用于编译验证，MyCHU 可将源码及测试迁入自己的 shared。
- ActivityApi：宿主提供类型化校方业务调用；AcademicIdentityProvider：宿主提供认证后的业务身份。
- ActivityCacheStore、CustomAttendanceStore、ActivityPreferences、ActivityNotifier、ActivityClock 由宿主按账号与会话作用域实现；无默认适配器或全局单例。
- 校方原始 JSON 转换、时区 Asia/Shanghai、身份门禁、请求错误分类及取消均由宿主处理；未知值保留 null，读取失败不能伪装为零记录。
- 报名、退选和现场核销由用户明确操作，结果不明时先读回官方状态，不自动重放。原自动并发提交、提前开火、截止覆盖、Webhook 和独立后台服务不移植。
- 分类、活动扩展属性、余票标签与部分时间显示规则源于原项目；校区启发式及学分分类需要在 MyCHU 内校验。状态位不视作官方出勤证据。
- 手动记录（本地记录）与官方归档隔离；不写入校方系统、不伪造检票凭证。宿主负责缓存同步串行化、账号切换取消、存储原子性和通知调度。
- 列表默认 120 分钟、余票默认 45 秒独立 TTL（不是永久有效）。仅当前页按需自动探测，手动查询可主动刷新；关闭通道的历史活动不自动探测。旧探测保留时间戳，VotesLabels 显示“上次余票（待刷新）”；CardActions/GrabGate 仅以新鲜探测判定售罄。宿主仍须在实际提交前重新确认资格、窗口及余票，并将配置 TTL 传给展示/判定函数。
- 详情接口实际非负余票才能更新探测快照；请求开始时间用于防止迟到旧结果覆盖新值。列表配额不是余票；无时间戳的旧探测视为未知。报名/退选成功后清除该活动的余票探测，宿主必须取消/拒绝旧缓存世代响应，清缓存和账号切换同理。设备时钟回退时宿主须失效旧探测并拒绝旧时间世代的响应，避免旧时间戳阻塞新探测。
- 上游账号切换、全局 WebView Cookie/Storage 清除、旧版全局文件迁移、联调重复提交与 APK 镜像下载不引入；宿主以自身隔离会话及更新体系实现。宿主验收须验证旧 JWT 不复用、票夹与本地记录不跨账号。

## 构建

JDK 17，Gradle 8.9；运行 gradle jvmTest。没有 Gradle Wrapper，沿用原项目本地 Gradle 的方式。

## 尚未完成

真实 MyCHU 接口、校方 DTO 映射、网络/存储适配、UI、后台只读监控、完整上游测试迁移及真机联调均不在本次核心抽取内。完整同步仅在调用方确认所有页已成功读取后提交；只读票夹详情按需获取。原作者授权范围由 MyCHU 维护者留档确认。
