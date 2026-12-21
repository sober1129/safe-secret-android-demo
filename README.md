# 随行凭证 Android Demo

产品目标是让手机持有发卡方授权发放的数字凭证，并在用户现有的读卡器上使用。首轮联调用一款安卓手机、一种凭证和一台现有读卡器验证发放和刷卡。详见下方的[合作方联调清单](#合作方联调清单)。

凭证钱包支持添加和管理多张卡。首页突出最近添加且已开通的凭证，其余卡片以列表展示。实体卡开通演示依次展示贴卡、核对卡片信息、发卡方核验与发放，发放成功后才入钱包。演示使用本地样例和模拟结果，无需实体卡、NFC 或外部服务。

## 功能交互演示

默认卡面分别使用地下车库、办公大堂、图书馆阅读室和健身工作室的原创场景背景。

![停车场、办公室、图书馆和健身中心的四种默认卡面](docs/demo/screenshots/card-scenes.png)

下方是 Android 模拟器中实际运行的开通流程。

| 贴卡引导 | 核对凭证信息 |
| --- | --- |
| <img src="docs/demo/screenshots/tap-card.png" width="300" alt="添加实体卡页面引导将卡片贴近手机背面"> | <img src="docs/demo/screenshots/add-confirmation.png" width="300" alt="读取样例卡后核对停车卡发卡方和使用地点"> |

| 发卡方发放 | 开通后入钱包 |
| --- | --- |
| <img src="docs/demo/screenshots/issuance.png" width="300" alt="核验通过后等待发卡方发放数字凭证"> | <img src="docs/demo/screenshots/enrollment-wallet.png" width="300" alt="发放成功后的停车场通行证显示在钱包里"> |

| 多卡钱包 | 删除确认 |
| --- | --- |
| <img src="docs/demo/screenshots/wallet.png" width="300" alt="钱包首页展示停车场通行证和另外三张凭证"> | <img src="docs/demo/screenshots/delete-confirmation.png" width="300" alt="删除确认面板显示将要移除的停车场通行证"> |

录屏展示停车卡从模拟贴卡、核对信息，到发卡方响应超时、重试、发放成功并入钱包。

[![随行凭证 Android Demo 录屏预览](docs/demo/credential-demo.gif)](docs/demo/credential-demo.mp4)

[观看完整录屏（MP4）](docs/demo/credential-demo.mp4)

## 第一次在手机上运行

1. 若手头有调试 APK，将它传到 Android 手机安装。自行编译时，生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。
2. 打开「随行凭证」，点「添加凭证」并选择卡型。按提示点「模拟贴卡」，核对发卡方和地点后点「确认并申请发放」。在「凭证已开通」页点「查看我的钱包」。
3. 要体验失败反馈，在贴卡页点「演示结果」可选择读卡失败、响应超时或发卡方拒绝。超时可重试，拒绝可返回选择其他凭证。
4. 打开任意卡的详情，进入「模拟刷卡」并再次点「模拟刷卡」。已开通的凭证应显示「模拟通行成功」。在详情里确认停用后，再次模拟刷卡应显示「模拟通行被拒绝」。停用的卡可以重新开通。
5. 在卡片详情点「删除凭证」并确认。回到钱包后可在底部提示条里撤销。关闭后重新打开应用，卡片和状态会保留。

在「NFC 标签调试」可以单独体验真实 NFC 扫描。开启手机 NFC，准备一枚写有 `DEMO-ASSET-001` 的 NDEF 文本测试标签，点「开始扫描」后贴近手机背面。测试编号范围为 `DEMO-ASSET-001` 到 `DEMO-ASSET-999`。也可使用内置样例测试录入和去重。

在 macOS 上用 USB 安装时，打开手机的开发者选项和 USB 调试，用数据线连接并在手机上确认调试授权。在项目目录下运行以下命令。`devices` 显示状态为 `device` 后即可安装。品牌不同，手机上的菜单路径也会不同。参见 [Android 真机调试指南](https://developer.android.com/studio/run/device)。

```sh
"$HOME/Library/Android/sdk/platform-tools/adb" devices
"$HOME/Library/Android/sdk/platform-tools/adb" -d install -r app/build/outputs/apk/debug/app-debug.apk
```

## 修改和重新构建

这是一个单模块的 Kotlin 项目。`MainActivity.kt` 包含凭证钱包和模拟刷卡界面，`WalletStore.kt` 负责保存卡片和状态，`TagReaderActivity.kt` 负责扫描和录入，`TestLabel.kt` 负责识别测试编号。

项目使用 Android SDK Platform 33、Build Tools 33.0.0 和 Gradle 7.5.1，命令行构建使用 JDK 17。可以在 Android Studio 中选择 `Open` 并打开本目录。若新版 Android Studio 提示升级 Android Gradle Plugin，可以先用下方命令行构建。对外发布前按目标应用商店要求更新构建配置。参见 [Android Studio 安装说明](https://developer.android.com/studio/install)。

在 macOS 上可以用 JDK 17 和 Android SDK 从项目目录构建。首次构建需要联网下载 Gradle 依赖。

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew :app:assembleDebug
```

## 版权与第三方许可

本项目自有代码、文档和演示素材的著作权归各权利人所有，保留所有权利。超出适用法律及 GitHub 平台条款允许范围的使用、修改或再分发，需事先取得相应权利人的书面授权。

随仓库和 Android 安装包分发的第三方组件适用各自的许可。详见[第三方许可声明](THIRD_PARTY_NOTICES.md)，也可在钱包首页底部打开「第三方许可」查看 App 所用组件的声明。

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
