# Hamon · Wi-Fi 扫描与信道分析

从零编写的 Android Wi-Fi 扫描引擎、接入点列表与原创 Canvas 信道包络图。应用名称为 Hamon，包名为 `dev.hamon.wifi`，当前版本 0.2.0。项目未以第三方 Wi-Fi 分析器为参考；仅使用官方平台 API 与声明的通用依赖。所有界面图标来自 AndroidX Material Icons Extended，桌面图标也是同一套 `Icons.Rounded.Wifi` 的矢量路径，无网络图片或位图资源。

## 第二阶段界面

- `MainScreen.kt`：深冷灰 Material 3 界面，显示 AP 总数、刷新与设置；全部 / 2.4 / 5 / 6 GHz 筛选、SSID/BSSID 搜索、RSSI 降序 / 数字信道升序。筛选、搜索、排序与当前页通过 `rememberSaveable` 保留。
- `WifiListItem.kt`：突出 dBm、绿/黄/橙/红四档动态信号条、等宽 BSSID、安全方式、协议徽章、信道和带宽标签；按连接回调返回的 BSSID 高亮，绝不只比较 SSID。
- `ChannelGraphCanvas.kt`：Compose Canvas 原创双二次贝塞尔抛物线，半透明渐变填充、稳定 BSSID 配色和文字描边；横轴保持真实频率间隔，2.4 GHz 信道 14 的特殊间距不会被抹平。纵轴为 -100 到 -30 dBm。
- `SpectrumGeometry.kt`：独立的曲线区间与文字避让计算。宽信道按 centerFreq0/1 画包络，80+80 保持两段，缺少中心频率不猜测。拥挤时优先已连接及较强 AP，标签在峰附近错位并连接引导线；空间不足时仍保留曲线与完整图例。
- 图表支持 2.4 GHz 信道 1–14、5 GHz 信道 36–165，横向滚动查看。6 GHz 可正常筛选和显示列表，本阶段不提供 6 GHz 图表；选择 6 GHz 后明确显示说明。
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

APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。首次运行点击“授权访问”，选择**精确位置**，并开启 Wi-Fi 和系统定位。永久拒绝后通过应用内“设置”进入系统授权页。运行不需要互联网权限、Root、前台服务、后台位置或外部存储权限。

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

未进行本机连接手机的安装、真实 AP 扫描或各厂商后台策略测试。交付包含第二阶段 AP 列表与 2.4/5 GHz 信道包络，不包含最佳信道推荐、抓包或 6 GHz 图表。实际 Activity 使用真实扫描引擎；假数据仅供 Preview 与测试。

已连接标记由 `WifiConnectionRepository` 提供：API 31+ 使用带 `FLAG_INCLUDE_LOCATION_INFO` 的 Wi-Fi transport 网络回调读取 `WifiInfo`，API 26–30 使用兼容的连接信息。新增普通权限 ACCESS_NETWORK_STATE，不需要 INTERNET。连接回调随 Activity 停止注销，丢失网络、缺权限、脱敏 BSSID 或权限撤销时不保留虚假连接标记。多 STA 设备可以同时标记回调报告的多个已关联 BSSID，不将其混同于默认互联网出口。

## 官方依据

- [扫描流程、缓存与节流](https://developer.android.com/develop/connectivity/wifi/wifi-scan)
- [Android 13+ 权限例外：扫描仍需精确位置](https://developer.android.com/develop/connectivity/wifi/wifi-permissions)
- [ScanResult：frequency、centerFreq0/1、带宽、协议及 timestamp](https://developer.android.com/reference/android/net/wifi/ScanResult)
- [API 35 对应的 AGP 8.9 / JDK 17 / Gradle 8.11.1](https://developer.android.com/build/releases/agp-8-9-0-release-notes)
- [Kotlin 2.0+ Compose Compiler 插件](https://developer.android.com/jetpack/androidx/releases/compose-kotlin)
- [Material Icons Extended 使用说明](https://developer.android.com/develop/ui/compose/resources)

依赖及图标来源说明见 `THIRD_PARTY_NOTICES.txt`。
