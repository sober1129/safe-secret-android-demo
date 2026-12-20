# 随行凭证 Android Demo

产品目标是让手机持有发卡方授权发放的数字凭证，并在用户现有的读卡器上使用。首轮联调用一款安卓手机、一种凭证和一台现有读卡器验证发放和刷卡。详见下方的[合作方联调清单](#合作方联调清单)。

Demo 用一张办公室通行证展示添加、开通、模拟刷卡、停用和重新开通。发卡和刷卡结果由 App 在本地模拟。体验主流程时，手机上无需开启 NFC，也无需准备实体卡。

## 功能交互演示

录屏展示从添加和开通办公室通行证，到模拟通行成功、停用后通行被拒绝，再到重新开通的完整流程。最后演示 NFC 标签调试页的内置样例录入和去重。

[![随行凭证 Android Demo 录屏预览](docs/demo/credential-demo.gif)](docs/demo/credential-demo.mp4)

[观看完整录屏（MP4）](docs/demo/credential-demo.mp4)

## 第一次在手机上运行

1. 若手头有调试 APK，将它传到 Android 手机安装。自行编译时，生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。
2. 打开「随行凭证」，点「添加凭证」和「开通演示凭证」。首页应显示「已开通」。
3. 点「模拟刷卡」，进入刷卡页后再点「模拟刷卡」。页面应显示「模拟通行成功」。
4. 返回首页，在「管理凭证」里确认停用。再次模拟刷卡应看到「模拟通行被拒绝」。首页可以重新开通。关闭后重新打开应用，凭证状态会保留。

在「NFC 标签调试」可以单独体验真实 NFC 扫描。开启手机 NFC，准备一枚写有 `DEMO-ASSET-001` 的 NDEF 文本测试标签，点「开始扫描」后贴近手机背面。测试编号范围为 `DEMO-ASSET-001` 到 `DEMO-ASSET-999`。也可使用内置样例测试录入和去重。

在 macOS 上用 USB 安装时，打开手机的开发者选项和 USB 调试，用数据线连接并在手机上确认调试授权。在项目目录下运行以下命令。`devices` 显示状态为 `device` 后即可安装。品牌不同，手机上的菜单路径也会不同。参见 [Android 真机调试指南](https://developer.android.com/studio/run/device)。

```sh
"$HOME/Library/Android/sdk/platform-tools/adb" devices
"$HOME/Library/Android/sdk/platform-tools/adb" -d install -r app/build/outputs/apk/debug/app-debug.apk
```

## 修改和重新构建

这是一个单模块的 Kotlin 项目。`MainActivity.kt` 包含凭证和模拟刷卡界面，`TagReaderActivity.kt` 负责扫描和录入，`TestLabel.kt` 负责识别测试编号。

项目使用 Android SDK Platform 33、Build Tools 33.0.0 和 Gradle 7.5.1，命令行构建使用 JDK 17。可以在 Android Studio 中选择 `Open` 并打开本目录。若新版 Android Studio 提示升级 Android Gradle Plugin，可以先用下方命令行构建。对外发布前按目标应用商店要求更新构建配置。参见 [Android Studio 安装说明](https://developer.android.com/studio/install)。

在这台 Mac 上也可以用现有的 JDK 17 与 Android SDK 从项目目录构建。本机 Gradle 缓存缺少部分依赖，现有 APK 通过本机 SDK 工具打包。首次完整 Gradle 构建需要联网补齐缺失依赖。

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew :app:assembleDebug
```

## 合作方联调清单

下面这段可以直接发给合作方。

> 我们的目标是让用户在我们的 App 中开通数字凭证，然后用手机刷现场现有读卡器。请先挑一个已支持的场景，用一款 Android 手机在同型号、同固件和同配置的读卡器上演示一次。演示请覆盖发卡方授权、发放凭证、手机开通和现场刷通，并确认读卡器后台收到预期记录。
>
> 请提供兼容的读卡器品牌、型号、固件和配置，说明现有设备是否需要开启移动凭证、升级固件或在管理后台登记。也请说明刷卡时是否要求联网、亮屏、解锁或打开 App。若你们支持 iPhone，请给出适用地区、所用平台和我们的 App 需要的授权。
>
> 请提供 Android SDK 或官方示例 APK、测试环境、支持的手机与系统版本，以及发放和撤销的接口文档与请求、响应样例。请说明实体卡贴手机这一步是否为发卡方规定的绑定步骤、谁能授权发放，以及 SDK 是否可以集成到我们自己的 App。测试请使用发卡方分配的测试账号和凭证。

## 首轮验证怎么做

1. **先确认现场条件。** 记录业务场景、读卡器型号和固件，确认能否在管理后台新增凭证、调整配置或升级。如果要求设备零改动，就用原固件和原配置验收。
2. **先用合作方的示例刷通一次。** 让发卡方为测试账号开通手机凭证。用指定的 Android 手机在原读卡器完成一次通行或交易，并核对后台业务记录。再验证按发卡方约定的时间完成撤销后，凭证会被拒绝。
3. **再接到自己的 App。** 原生 Android 首版做登录、开通、状态和撤销。发卡方决定谁可以领卡，合作方的 SDK 或获授权的平台负责把凭证发放到手机，读卡器按已有或厂商支持的流程校验。如果发放接口用服务端密钥，由自有后端调用它。输入可以是用户授权会话和一次性激活码，输出可以是 SDK 安装会话和发放状态，实际字段以发卡方文档为准。

## 平台可行性

- **Android**。常见的 HCE 路径支持 ISO-DEP。如果现有读卡器只认实体卡的固定 UID，Android HCE 的 UID 通常会变化。此时需要让读卡器厂商确认原设备是否支持其他正式的移动凭证方案。参见 [Android HCE 文档](https://developer.android.com/develop/connectivity/nfc/hce)。
- **iOS**。按发卡方支持的 Apple Wallet 集成或有资格的第三方 App 路径评估。Apple 的 NFC 与安全元件平台对地区、场景和资质有要求。若计划在中国大陆上线，Apple 当前公布的第三方 NFC 与安全元件平台适用地区未列中国大陆，需要确认发卡方是否已有适用该场景的官方集成。参见 [Apple Wallet 员工证](https://support.apple.com/en-asia/119901)、[Apple NFC 与安全元件平台](https://developer.apple.com/support/nfc-se-platform/)和 [Apple 欧洲经济区 HCE 路径](https://developer.apple.com/support/hce-transactions-in-apps/)。
