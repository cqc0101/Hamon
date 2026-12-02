# Hamon · Wi-Fi 扫描与信道分析

从零编写的 Android Wi-Fi 扫描、地勘与信道分析工具。应用名称为 Hamon，包名为 `dev.hamon.wifi`，当前版本 0.4.5。项目未以第三方 Wi-Fi 分析器为参考；仅使用官方平台 API 与声明的通用依赖。所有界面图标来自 AndroidX Material Icons Extended，桌面图标也是同一套 `Icons.Rounded.Wifi` 的矢量路径，无网络图片或位图资源。

在底栏横向拖动，玻璃透镜会随手指移动并放大。松手时，透镜弹回最近的标签并切换页面，也可以直接点击标签。
Android 13 及以上在硬件加速绘制时通过自写 AGSL 透镜折射底栏的背景、图标和文字。较早版本使用渐变和放大效果。
拖动时透镜会略微超出底栏的上下边缘，松手后弹回。底栏和透镜沿边仅用亮边表现玻璃厚度。
底部轨道高度为 70 dp，透镜和轨道均使用圆润的胶囊轮廓。AP 列表的信号数值和 dBm 单位同一行按基线对齐。

## 0.4.0：多主题、浮动玻璃导航与扫描连续性

- 设置已成为底部第 4 个页面，与 AP 列表、频谱、分析共用导航。主题、Root 和更新入口均在这里；返回键回到打开设置前的页面。
- `ThemePalette.kt` 提供冰川蓝、暮光紫、青玉绿、砂岩金四组配色，每组含深浅版本，共八套；可选跟随系统、强制深色、强制浅色。SharedPreferences 保存模式和强调色。暮光紫采用暗底、淡紫色文字强调和深紫容器。系统状态栏/手势栏图标跟随应用明暗，浅色图表和信号条使用更深颜色保持可读性。
- `PrismNavigationBar.kt` 是独立编写的玻璃合成器：只捕获导航自身之外的应用场景，裁切底部背景，叠加模糊、移动放大透镜、边缘高光和按压反馈。Android 12+ 使用平台图形效果；API 26–30 使用更高遮盖率的渐变玻璃外观。没有新增第三方依赖、图片或着色器来源，已有依赖所需许可文件保持完整。
- 修正已知的“2.4 GHz 列表有 AP 但频谱为空”路径：宽中心缺失时旧版直接跳过 AP；现改为虚线绘制明确已知的主 20 MHz，文字提示不会把该窄图形冒充真实 40/80/160/320 MHz。
- `RecentWifiObservations.kt` 为标准与 Root 扫描分别提供最多 180 秒的内存观测连续性。某轮只返回另一频段或空列表时，不会立即抹掉刚观测的 2.4 GHz AP；保留原始时间戳，卡片显示年龄和“待复测”。新批次到达时移除过期记录，撤销位置授权会清空，绝不写入假的新观测时间或伪造 AP。
- 若搜索词隐藏当前频段全部 AP，频谱提供清除搜索入口。分析无新鲜/完整样本时保留已有估算行，并明确解释缺少的条件；不把旧观测包装成实时最佳信道。

这修复了代码中可复现的丢画与结果覆盖问题；普通应用仍不能强制 Android 扫描指定频段，真正没有收到观测时会如实等待，不承诺硬件一定返回 2.4 GHz。

## 第三阶段功能与模块

### 信道拥挤度和推荐

`domain/ChannelAnalyzer.kt` 生成按带宽对齐的候选区间，并以频率重叠比例和 RSSI 相对功率计算负载：`load = Σ 10^((RSSI + 65)/10) × overlapMHz / candidateWidthMHz`，显示指数 `100 × (1 − exp(−load/3))`，越低越好。排名比较未压缩的 load，避免强信号饱和为 100 后失去顺序。它是相对重叠估算，**不是实际 airtime、噪声、吞吐量或干扰功率测量**。

分析使用完整扫描快照，不受搜索词影响，排除当前连接 BSSID；同一设备的多个其他 BSSID 仍是多个逻辑 AP，无法仅凭扫描结果推算它们的实际占空比。忽略超过 120 秒的观测。时间未知、没有样本或宽信道中心缺失时不宣称最佳信道；缺失宽中心的 AP 仅以主 20 MHz 形成负载下界。2.4 GHz 推荐 20 MHz 下的 1/6/11；5 GHz 支持 20/40/80/160 MHz，DFS 默认关闭；6 GHz 支持 20/40/80/160/320 MHz，等负载时优先 PSC。候选只是信道规划数学，实际使用须以路由器、地区和硬件支持为准，不自动修改路由器。

`ui/ChannelAnalysisScreen.kt` 提供第三个底部导航页面“信道分析”，展示推荐、有效样本数、宽度、DFS 开关、重叠 AP 数和指数条。

### 6 GHz 频谱

`GraphBand.GHZ_6` 覆盖 5935 MHz 特殊信道 2，以及 5955–7115 MHz 主 20 MHz 信道 1–233。保持真实频率间距；PSC 刻度采用蓝色和圆点标记。宽信道仍使用真实 centerFreq0/1，支持 320 MHz 和非连续 80+80；横向滚动查看完整坐标。

### 离线 OUI

`data/OuiLookupManager.kt` 在 IO 线程从 `assets/oui.csv` 加载后原子替换只读哈希映射，查询同步、离线、无需网络。随包提供经 IEEE MA-L 注册表核对的 **5,310 条常见网络厂商前缀子集**，包含 Cisco、Huawei、H3C、Ruijie、Ubiquiti、TP-Link、Juniper 等。它不是全球全量数据库；未收录返回未知，组播和本地管理/随机地址分别标注，不从随机 MAC 猜品牌。列表直接显示查询结果。

维护数据可手动运行 `python tools/update_oui.py`，只访问 [IEEE 官方注册表](https://standards-oui.ieee.org/oui/oui.csv) 提取事实数据，不引入第三方扫描器代码。厂商短名是登记组织的归一化，不保证等同于设备零售品牌。

### 地勘导出

`data/SurveyExporter.kt` 将工具栏当前筛选、排序后的快照导出到私有 cache/surveys，再通过仅授权该目录的 FileProvider 和系统分享面板交付；无需存储权限。CSV 带 UTF-8 BOM、CRLF 行结束和 RFC 4180 双引号转义，含 observed_at、SSID、BSSID、vendor、band、channel、bandwidth_mhz、rssi_dbm、security、exported_at。SSID 中的逗号、引号、换行及中文正确保留；对可能成为电子表格公式的 SSID/厂商文本加单引号保护。隐藏 SSID 保持空值。不会自动发送或上传扫描记录。

### 可选 Root 主动扫描

`data/RootWifiScanner.kt` 包括可注入的命令执行器和独立 `IwScanParser`。设置开关默认关闭，**默认模式绝不运行 su**。开启后执行 `su -c id` 验证 UID 0，再以 `iw dev` 检测接口（优先 wlan0），执行 `iw dev wlan0 scan` 或经严格字符校验的其他无线接口。退出或取消会销毁子进程，读取上限 2 MiB；授权等待 10 秒、扫描等待 18 秒。解析 BSS、SSID UTF-8 转义、RSSI、频率、带宽/中心、协议、安全方式及 last seen。

`data/WifiScanCoordinator.kt` 确保标准和 Root 轮询不同时运行。Root 前台每次完成后等待约 8 秒；授权被拒、缺少 iw、驱动不支持或输出无法识别时自动关闭 Root 设置并回退 WifiManager。Root 模式仍保留应用的位置权限、定位和 Wi-Fi 开关检查。未使用厂商私有 API，不能保证手机内置 iw、内核驱动或固件允许更高扫描频率；无法可靠解析的 IE 字段保持未知。不会修改连接、监管域、SELinux、系统扫描节流开关或代理。

### GitHub 更新

设置 → 检测更新 → 下载更新 → 安装并重开。`update/GitHubUpdateManager.kt` 使用公开 GitHub Releases latest API；不携带令牌、不在启动时联网检查。仅接受本仓库 HTTPS APK、有效 SHA-256 摘要和大小范围，下载后校验字节数、摘要、包名、版本名、递增 versionCode 与当前签名一致，验证成功才提供安装入口。`AppVersion` 数字比较，忽略草稿和预发布，不把 0.10 错当成小于 0.3。

`update/UpdateInstaller.kt` 通过 PackageInstaller Session 提交，要求系统交互确认。首次安装来源未授权时跳转系统“允许安装未知应用”，返回后继续。安装成功后的 MY_PACKAGE_REPLACED 接收器仅在用户发起更新后请求重开；部分系统后台启动策略可能阻止自动重开，可点击安装器“打开”。不提供静默安装或绕过系统安装确认。APK 不兼容签名时拒绝覆盖安装。

GitHub Release APK 采用 Release 优化构建，并沿用本机此前 0.2.0 的调试密钥以保持本次覆盖升级兼容；这是内部使用的兼容签名，不是新建生产密钥。私钥不提交、不打包进源码。未来构建更新必须使用同一密钥，否则会被系统和应用签名校验拒绝。命令：`.\gradlew.bat assembleRelease '-Phamon.compatibleSigning=true'`；不传该参数时 Release 保持未签名，供维护者配置正式签名。

## 第二阶段界面

- `MainScreen.kt`：深冷灰 Material 3 界面，显示 AP 总数、刷新与设置；全部 / 2.4 / 5 / 6 GHz 筛选、SSID/BSSID 搜索、RSSI 降序 / 数字信道升序。筛选、搜索、排序与当前页通过 `rememberSaveable` 保留。
- `WifiListItem.kt`：突出 dBm、绿/黄/橙/红四档动态信号条、等宽 BSSID、安全方式、协议徽章、信道和带宽标签；按连接回调返回的 BSSID 高亮，绝不只比较 SSID。
- `ChannelGraphCanvas.kt`：Compose Canvas 原创双二次贝塞尔抛物线，半透明渐变填充、稳定 BSSID 配色和文字描边；横轴保持真实频率间隔，2.4 GHz 信道 14 的特殊间距不会被抹平。纵轴为 -100 到 -30 dBm。
- `SpectrumGeometry.kt`：独立的曲线区间与文字避让计算。宽信道按 centerFreq0/1 画包络，80+80 保持两段，缺少中心频率不猜测。拥挤时优先已连接及较强 AP，标签在峰附近错位并连接引导线；空间不足时仍保留曲线与完整图例。
- 图表支持 2.4 GHz 信道 1–14、5 GHz 信道 36–165，以及新增 6 GHz 信道 1–233（含特殊信道 2），横向滚动查看。
- 状态横幅区分精确位置缺失、定位关闭、Wi-Fi 关闭、本地请求间隔、系统拒绝、结果未更新和超时。公开 API 不提供每次拒绝的确定原因，因此显示“可能系统节流或硬件繁忙”，不会假称已经确诊节流。
- 曲线为扫描 RSSI 与名义带宽的示意，不是频谱仪测得的实际射频功率。图表外的 5 GHz 主信道仍可在列表查看。

信号档位：强 ≥ -55 dBm；良好 -67 至 -56；较弱 -80 至 -68；弱 < -80。数值和条数同时呈现，不只依赖颜色。

## Compose Preview

Android Studio 打开上述三个 UI 文件切换到 Split / Design 可预览：完整列表、完整频谱、缺权限横幅、已连接 Wi-Fi 7 卡片、隐藏弱信号卡片、2.4 GHz 叠加曲线和 5 GHz 宽信道。

假数据集中于 `PreviewFixtures.kt`，为本项目手工构造的确定性样本；实际 Activity 从未使用假数据。Preview 没有启动扫描、申请权限或注册网络回调。`MainScreen`、`WifiListItem` 和 `ChannelGraphCanvas` 均通过参数注入数据，可以单独复用。

`MainScreenComposeTest` 用相同假数据运行真实 Compose 点击、搜索、频段与导航测试，并在 `app/build/reports/ui-previews` 保存渲染 PNG，作为验证产物而非应用图片资源。

## 构建与运行

环境：JDK 17、Android SDK Platform 35、Build Tools 35.0.0。Android Studio 打开本目录，配置本机 SDK 后同步。命令行在本目录创建不提交的 `local.properties`，例如：

```properties
sdk.dir=C:/Android/Sdk
```

Windows：

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

macOS / Linux：

```sh
chmod +x gradlew
./gradlew assembleDebug testDebugUnitTest lintDebug
```

调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。首次运行点击“授权访问”，选择**精确位置**，并开启 Wi-Fi 和系统定位。永久拒绝后通过权限横幅的“设置”进入系统授权页。标准扫描、OUI 和分析离线工作；INTERNET 只用于主动更新操作，REQUEST_INSTALL_PACKAGES 用于用户确认的更新安装。不需要前台服务、后台位置或外部存储权限，Root 是可选项。

本项目固定一组兼容 API 35 的稳定依赖，未宣称采用当前最新版本：AGP 8.9.2、Gradle 8.11.1、Kotlin/Compose Compiler 2.0.21、Compose BOM 2025.04.01、Material Icons Extended 1.7.8、Activity 1.10.1、Lifecycle 2.8.7、Core 1.15.0、Coroutines 1.9.0。`compileSdk=35`、`targetSdk=35`、`minSdk=26`。

## 代码导航

```text
app/src/main/java/dev/hamon/wifi/
  MainActivity.kt                     权限请求、系统设置跳转、前台生命周期
  domain/
    WifiNetworkInfo.kt                 不可变 BSSID 快照、协议与观测时间
    WifiFrequencyUtils.kt              频段、信道、PSC、带宽与边界数学
    WifiSecurity.kt                    独立能力字符串解析器
  data/
    WifiScanResultMapper.kt            Android ScanResult 到领域模型
    WifiScannerRepository.kt           权限快照、广播、StateFlow、定时与清理
    ScanRequestBudget.kt               单仓库实例的扫描请求预算
    WifiConnectionRepository.kt        连接 BSSID 回调、权限处理与清理
  ui/
    HamonViewModel.kt                  仓库所有权与最终销毁
    MainScreen.kt                      筛选、搜索、排序、状态横幅与导航
    WifiListItem.kt                    接入点卡片与动态信号条
    ChannelGraphCanvas.kt              原创 Canvas 信道包络
    SpectrumGeometry.kt                曲线区间、坐标与标签避让
    WifiPresentation.kt                纯函数筛选、排序与信号档位
    PreviewFixtures.kt                 仅供 Preview 和测试的假数据
    HamonTheme.kt                      深冷色 Material 3 主题
```

领域层不依赖 Android；映射层集中处理 API 版本差异。Repository 不持有 Activity，不弹权限窗口，不自动修改 Wi-Fi 或定位开关。Activity 在 `onStart()`/`onStop()` 成对启动和停止；ViewModel 清理时永久关闭仓库。`StateFlow` 对外只读，Compose 使用 `collectAsStateWithLifecycle()` 收集。所有仓库变更入口限定主线程，避免广播和定时器并发修改状态。

## 权限与系统状态

| 系统版本 | 本项目运行时请求 | 扫描必要条件 |
| --- | --- | --- |
| Android 8–11 / API 26–30 | COARSE + FINE_LOCATION | 精确位置、Wi-Fi、系统定位开启 |
| Android 12 / API 31–32 | 同时请求 COARSE + FINE_LOCATION | 用户选择精确位置；仅大致位置不够 |
| Android 13+ / API 33+ | 上述权限 + NEARBY_WIFI_DEVICES | 扫描仍需要 FINE_LOCATION 与系统定位 |

`NEARBY_WIFI_DEVICES` 单独呈现状态；仅拒绝附近设备权限不阻断 `startScan()` / `getScanResults()`，避免把连接管理 API 的权限规则错误套到扫描 API。按第一阶段要求保留该权限声明与请求，未来可用于附近 Wi-Fi 连接管理。该声明的 `neverForLocation` 对应本应用不推导地理位置的行为；不免除扫描所需的 FINE_LOCATION。Manifest 的 FINE_LOCATION **没有** `maxSdkVersion=32`。

系统定位通过 `LocationManagerCompat.isLocationEnabled()` 检测总开关，无需 GPS 获取卫星定位，也不单独要求 GPS provider。普通权限 ACCESS_WIFI_STATE / CHANGE_WIFI_STATE 在 Manifest 声明。

## 扫描与缓存语义

- 注册 `SCAN_RESULTS_AVAILABLE_ACTION`、Wi-Fi 开关及定位模式变化广播；接收器仅监听受系统保护的动作。
- 前台每 35 秒尝试扫描，手动请求共用预算；至少间隔 35 秒，125 秒滚动窗口最多四次。预算在同一 ViewModel 中跨暂停恢复保留。系统仍可能根据系统范围配额、进程重建、其他应用、空闲状态或厂商策略拒绝请求。
- `startScan()` 返回 false 不宣称一定是节流，而显示“可能节流、空闲或硬件忙”。true 仅表示请求被接受；15 秒未收到广播进入等待状态。
- Android 10+ 可收到系统或其他应用触发的扫描广播。成功广播记录 `lastSystemUpdateAt`，不声称该结果由本应用独占触发。
- 首次读取标记 CACHE；广播根据 EXTRA_RESULTS_UPDATED 区分 SYSTEM_UPDATED 与 SYSTEM_NOT_UPDATED。无更新广播读取的仍为缓存。
- 每个 BSSID 使用 `ScanResult.timestamp` 的开机单调时钟微秒时间，计算真实观测年龄，再近似重建 `lastUpdatedAt: Instant?`。无效、零或未来时间戳返回 null，不伪造“刚刚更新”。`lastResultsReceivedAt` 是接收时间，不替代观测时间。
- 同 SSID 多个接入点保持独立；同 BSSID 只保留最新观测。Wi-Fi 关闭后保留旧快照，状态提示受阻；位置权限撤销后清空列表。
- stop 幂等注销广播并取消轮询及等待任务；close 进一步取消协程作用域。捕获权限检查与系统调用之间的撤权竞争及运行时服务异常。
- 设备在前台恢复时重新检查权限，运行中由广播和扫描前检查刷新状态。应用未后台持续扫描，不绕过系统限制。

## 频率、信道与带宽

`primaryFrequencyMhz` 明确表示主 20 MHz 信道中心，即 Android `ScanResult.frequency`。宽信道中心另存 `centerFrequency0Mhz/1Mhz`，不能直接用主信道频率 ± 总带宽的一半来画宽信道。

| 频段 / 特例 | 信道到 MHz 的公式 |
| --- | --- |
| 2.4 GHz，信道 1–13 | `2407 + 5 × channel` |
| 2.4 GHz，信道 14 | `2484` |
| 5 GHz 数学编号 1–179 | `5000 + 5 × channel` |
| 4.9 GHz 公共安全编号 182–196 | `4000 + 5 × channel` |
| 6 GHz，信道 1–233（特例 2 除外） | `5950 + 5 × channel` |
| 6 GHz，独立特殊信道 2 | `5935` |

工具执行整数网格校验；非网格或范围外输入返回 null。6 GHz 的 5960 MHz 不作为信道 2 返回；信道 2 对应独立的 5935 MHz 20 MHz 特例。

以上是**编号数学**，涵盖主信道和组合信道中心索引，不是任一国家允许使用的主信道表。比如 6 GHz 常规 20 MHz 主信道为 `1 + 4n`，由 `is6GhzPrimary20Mhz()` 单独判断。5 GHz 的离散主信道、DFS、地区授权、硬件支持应交由平台监管域处理，不能从数学换算推断可发射。

PSC 为 6 GHz `5 + 16n`，n=0..14，共 15 个：5、21、37、53、69、85、101、117、133、149、165、181、197、213、229。`is6GhzPsc()` 只标记这些主信道，`pscFrequenciesMhz()` 返回其频率。普通应用的 `WifiManager.startScan()` **不能指定 PSC 扫描顺序或强制扫描 6 GHz**。

带宽区分 20/40/80/160/320/80+80/UNKNOWN。连续信道名义边界为 `center ± bandwidth/2`；80+80 返回两个独立 80 MHz 区间，保持中间空隙。宽中心缺失不猜测边界。边界是信道名义分配范围，不是实测频谱或 IEEE 发射频谱掩模。

## 协议与安全方式

Android 11+ 调用 `getWifiStandard()`，映射 11n→Wi-Fi 4、11ac→Wi-Fi 5、11ax→Wi-Fi 6；11ax 且 6 GHz→Wi-Fi 6E；11be→Wi-Fi 7。另保留 Legacy、11ad/WiGig 与 UNKNOWN。API 26–29 无可靠标准字段时明确显示未知，不根据带宽或频段猜协议。AndroidX/SDK 的常量值可内联，真正的方法调用经过版本保护。

加密能力解析支持 SAE、PSK+SAE 过渡、WPA2 PSK/EAP、WPA3 Enterprise Suite-B、OWE、OWE transition、WPA 与 WEP。保留原始 capabilities 供后续详情页使用。空字符串、未知 AKM、未识别能力组返回 UNKNOWN；不会因为缺少 PSK 就把企业网络或新安全模式误判为 Open。能力字符串不足以证明完整 WPA3 Enterprise 认证策略时不作过度推断。

隐藏网络（空或全 NUL SSID）与 SSID 不可用（null / `<unknown ssid>`）分别建模。列表使用 BSSID 识别接入点。

## 验证范围

项目包含频率全编号往返、特殊频率、PSC、分段边界、加密方式、扫描预算和 Android API 映射 / 权限 / 生命周期测试。构建结果见交付目录中的验证报告。Robolectric 测试使用其 Android 模拟框架，不等同于真实 Wi-Fi 射频验证。

用户已反馈此前基础扫描和频谱正常。本次扩展未执行真实手机 Root/iw、6 GHz/320 MHz 射频和实际覆盖安装验收；这不由 Robolectric 模拟测试替代。实际 Activity 使用真实扫描引擎；假数据仅供 Preview 与测试。应用不含抓包或噪声测量。

已连接标记由 `WifiConnectionRepository` 提供：API 31+ 使用带 `FLAG_INCLUDE_LOCATION_INFO` 的 Wi-Fi transport 网络回调读取 `WifiInfo`，API 26–30 使用兼容的连接信息，使用普通权限 ACCESS_NETWORK_STATE。连接回调随 Activity 停止注销，丢失网络、缺权限、脱敏 BSSID 或权限撤销时不保留虚假连接标记。多 STA 设备可以同时标记回调报告的多个已关联 BSSID，不将其混同于默认互联网出口。

## 官方依据

- [扫描流程、缓存与节流](https://developer.android.com/develop/connectivity/wifi/wifi-scan)
- [Android 13+ 权限例外：扫描仍需精确位置](https://developer.android.com/develop/connectivity/wifi/wifi-permissions)
- [ScanResult：frequency、centerFreq0/1、带宽、协议及 timestamp](https://developer.android.com/reference/android/net/wifi/ScanResult)
- [API 35 对应的 AGP 8.9 / JDK 17 / Gradle 8.11.1](https://developer.android.com/build/releases/agp-8-9-0-release-notes)
- [Kotlin 2.0+ Compose Compiler 插件](https://developer.android.com/jetpack/androidx/releases/compose-kotlin)
- [Material Icons Extended 使用说明](https://developer.android.com/develop/ui/compose/resources)

依赖及图标来源说明见 `THIRD_PARTY_NOTICES.txt`。
