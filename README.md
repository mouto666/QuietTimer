# 晚安暂停 · QuietTimer

给音乐、播客、视频和直播设置一次性暂停时间。支持 Android 8.0 及以上，无需 Root、注册或联网。**不接入安卓系统闹钟**，不创建、读取或修改闹钟，不响铃、不改音量、不锁屏。应用会请求播放器暂停，无法强行停止其他应用。

[下载 Android 安装包 v1.3.0](https://github.com/mouto666/QuietTimer/raw/refs/heads/main/downloads/QuietTimer-1.3.0.apk) · [核对 SHA-256](downloads/SHA256SUMS) · [查看构建方法](#源码构建)

应用使用本地测试签名，尚未在小米真机上验证。建议先用「10 秒试停」检查常用播放器是否响应。

<p align="center">
  <img src="docs/preview.png" alt="晚安暂停的时间设置和运行界面设计预览" width="660">
</p>

**从旧版升级前，请先在旧版取消正在运行的定时。** 更新后重新设置时间，旧版计划不会迁移。

## 第一次使用

1. 把 APK 传到手机，确认来源后安装。播放一段音乐或播客，切回晚安暂停，点「立即暂停」。确认声音停止后再继续播放。这个按钮不会取消已有定时。
2. 试一次「10 秒试停」。开始后切回播放器，观察到点后画面和声音是否停止。Android 13 及以上首次计时可能询问是否允许发送通知。允许后可在静默通知中查看倒计时、取消定时，拒绝后仍可计时。
3. 正式使用时，选择「倒计时」或「指定时刻」，滑动滚轮、点相邻数字或选常用预设，再点「开始」。出现倒计时圆环后即可切回播放器。首次用来听音乐或播客，建议先锁屏试 1 分钟。
4. 到点后查看底部的最近一次记录。「已发送」表示已发出请求，播放是否停止还要看具体应用。若只在锁屏时失败，见下方「小米后台排查」。

倒计时可设置 1 分钟至 24 小时，按实际经过时间计算，手动调时不会改变剩余时长。指定时刻选择启动时所在时区的下一次对应时间，跳过夏令时缺失的时刻。跨时区后仍在原定时间点执行。每次只运行一个定时，可取消或延长 10 分钟。「重置」把当前模式恢复到 30 分钟或 23:00。

## 暂停范围与音频保护

- **当前播放器**默认发送系统暂停键，由手机决定哪个播放器接收，可能影响投放设备。应用不会发送能把已暂停内容重新播放的切换键。
- **多个播放器**可在「暂停范围」→「管理通知使用权」中为晚安暂停授权。应用会逐个请求本机活动媒体会话暂停，若只支持停止则请求停止。直播可能需要重新进入。已暂停或标为远程的会话会跳过。若没有发出请求，手机仍报告媒体活跃，且未发现受保护、远程或无法识别来源的会话，才尝试系统暂停键。对仍在播放的原会话可能再试一次。
- **保护范围**取决于安卓报告的音频模式和用途。检测到闹钟、来电铃声、通话等受保护音频，或无法检查音频状态时，会跳过本次操作。标为媒体、游戏或用途未指定的音频仍可能被控制，系统按键音不会单独阻止操作。若第三方闹铃使用媒体通道，或手机漏报音频状态，无法保证不受影响。

通知使用权和发送计时通知是两项独立权限。通知使用权允许接触其他应用的通知内容，本应用只用它查询媒体会话，不处理通知正文。只控制当前播放器时可不授予。

## 前台视频辅助（可选）

如果系统暂停键无法停住前台视频，可点「前台视频」→「去设置」，在系统无障碍服务中启用「晚安暂停 · 前台视频」。然后点「10 秒试停」，切到下列应用之一播放有声视频，保持亮屏解锁。**其他播放器仍可使用常规暂停功能。**

| 前台应用 | 精确匹配的安卓包名 |
| --- | --- |
| [红果免费短剧](https://app.mi.com/details?id=com.phoenix.read) | `com.phoenix.read` |
| [哔哩哔哩国内版](https://app.mi.com/details?id=tv.danmaku.bili) | `tv.danmaku.bili` |
| [哔哩哔哩概念](https://sj.qq.com/appdetail/com.bilibili.app.blue) | `com.bilibili.app.blue` |
| [哔哩哔哩 HD](https://app.mi.com/details?id=tv.danmaku.bilibilihd) | `tv.danmaku.bilibilihd` |

先尝试常规媒体暂停，约 1.4 秒后复查。只有两次检查时都亮屏解锁、手机均报告媒体活跃、前台仍是同一应用的同一窗口且音频保护检查通过，才尝试一次返回桌面（HOME）。

**手机报告媒体活跃，并不能证明声音来自前台视频。** 若后台音乐仍在播放，即使正在浏览上述应用的其他页面，也可能返回桌面。静音视频若未被系统报告为活跃媒体，可能不会触发。返回桌面后，小窗、画中画或后台播放仍可能继续。开启多播放器模式后，应用可向原应用仍在播放的本机会话补发暂停。若仍继续播放，可在播放器设置里关闭自动小窗或后台播放再试。

无障碍授权允许访问窗口信息。此功能只核对活动窗口的包名和窗口编号，不读取页面文字、不截图、不模拟点击。只在信任应用并需要该功能时授权，随时可在系统设置中关闭。应用没有联网权限，仅在本机保存计时偏好、通知授权提示状态、当前计划和最近一条结果。

## 小米后台排查

计时期间使用安卓前台服务，结束后短暂复查播放状态并退出计时服务。息屏时会分段申请保持 CPU 运行，长时间计时可能增加耗电。系统休眠、后台清理或强行停止都可能导致延迟或中断，**无法保证服务一直存活**。服务持续运行但延迟超过 5 分钟时不再补发。手机重启或计时中断后请重新开始。

若锁屏后定时失效，按机型检查以下选项，每次调整后锁屏试一次。不同 MIUI 和澎湃 OS 版本的菜单可能不同。

1. 点「后台保护」→「电池设置」，找到晚安暂停，必要时把应用省电策略设为「无限制」。
2. 在系统设置中搜索「后台自启动」，允许晚安暂停自启动。
3. 若有后台锁定功能，在最近任务中长按晚安暂停卡片并点锁形图标，或在手机管家的加速设置中锁定该应用。计时中避免一键清理或手动停止服务。

## 建议真机验收

| 场景 | 操作与预期 |
| --- | --- |
| 音乐、播客 | 分别测试立即暂停、10 秒试停、锁屏 1 分钟和长时间息屏。记录实际停止时间。 |
| 指定时刻 | 设为几分钟后，确认今天或明天的提示，锁屏观察到点是否暂停。 |
| 多播放器 | 在支持多路音频的机型上同时播放两路媒体，授权后分别核对。已暂停内容不应恢复播放。 |
| 红果与 B 站 | 分别测试亮屏前台、切换到其他应用、画中画和后台播放。切换应用后不应被带回桌面。 |
| 音频保护 | 用非重要的测试闹铃与计时重叠。系统正确报告闹铃用途时，应跳过暂停与返回桌面。 |
| 取消、延长与重启 | 检查通知取消和应用内取消，延长后确认增加 10 分钟，重启后不应继续旧定时。 |

四组桌面 JVM 逻辑测试覆盖时间计算、定时状态、音频控制策略和前台视频判断。尚未在小米真机或安卓模拟器上验证后台存活、实际暂停效果和耗电。界面图为设计预览，实际排版会随屏幕和系统设置变化。

## 源码构建

使用 Java、Android SDK 36 和原生控件，无第三方运行时依赖。两种构建方式任选其一。

- 在 Windows 上，准备 PowerShell 7、JDK 17、Android SDK Platform 36 与 Build-Tools 36.0.0，设置 JAVA_HOME 和 ANDROID_HOME。在源码根目录运行 `./build.ps1` 即可执行四组测试并生成 `.local/QuietTimer-1.3.0.apk`。也可显式传入 `-JavaHome`、`-AndroidJar`、`-BuildTools`。该脚本会在 .local 里生成本地测试密钥和密码，请勿分享此目录。
- Android Studio 可打开包含 settings.gradle 的根目录，使用 JDK 17、Gradle 8.11.1 和 Android Gradle Plugin 8.10.1。未附带 Gradle Wrapper。已安装 Gradle 时可运行 `gradle :app:assembleDebug`，此方式不运行上述独立测试。

提供的 APK 使用本地测试签名，源码包不含私钥。自行构建的安装包签名不同，无法直接覆盖安装。若需要切换安装包，卸载会清除本机定时和设置。

## 字体与许可

数字使用 [Inter](https://github.com/google/fonts/tree/main/ofl/inter)，中文使用 [Noto Sans SC](https://github.com/google/fonts/tree/main/ofl/notosanssc)。滚轮和倒计时采用等宽数字，秒数变化时位置保持稳定。APK 未打包苹果的 SF Pro 或苹方。

项目只保留界面所需的字形，将生成的字体子集命名为 Evening UI。两款源字体均采用 [SIL 开放字体许可证 1.1](https://openfontlicense.org/open-font-license-official-text/)。分发时请保留 `app/src/main/res/raw/` 下的 `inter_license.txt` 和 `noto_license.txt`，内含各自的版权声明与许可全文。

源码已包含生成好的字体，正常构建无需 Python。新增界面文字后，如需重建子集，可从上方两个字体链接下载可变字体 TTF，在源码根目录运行以下命令。请把示例路径换成实际位置，先传中文字体，再传 Inter。

```powershell
python -m pip install fonttools
python tools/fonts.py "C:\fonts\NotoSansSC[wght].ttf" "C:\fonts\Inter[opsz,wght].ttf"
```

脚本会从 Java 源码提取界面文字，更新 `app/src/main/res/font/` 中的五个字体文件。之后重新构建 APK 即可。

## 参考

- [Android 媒体会话管理](https://developer.android.com/reference/android/media/session/MediaSessionManager)
- [Android 媒体暂停指令](https://developer.android.com/reference/android/media/session/MediaController.TransportControls#pause())
- [Android 前台服务](https://developer.android.com/develop/background-work/services/fgs?hl=zh-cn)
- [Android 唤醒锁与耗电](https://developer.android.com/develop/background-work/background-tasks/awake/wakelock?hl=zh-cn)
- [小米妙播适配说明](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=1602)
- [小米 14T 后台自启动设置](https://www.mi.com/uk/support/faq/details/KA-507608/)
- [小米 15 应用电池设置](https://www.mi.com/global/support/faq/details/KA-538010/)
- [REDMI Note 14 Pro+ 5G 后台锁定](https://www.mi.com/my/support/faq/details/KA-524985/)
- [开源 Sleep Timer 的功能参考](https://github.com/SimonMarquis/SleepTimer)
