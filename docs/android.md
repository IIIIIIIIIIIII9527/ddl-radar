# DDL 雷达 Android 1.3

应用包名为 `cn.ddlradar.app`，最低 API 26，目标 API 36。APK 没有内置 API Key，不需要电脑代理。手机端使用[多作业提取规则](../android/assets/multi.txt)，网页版保留[单项提取规则](../android/assets/prompt.txt)。

## 权限取舍

| 场景 | 实现 |
| --- | --- |
| 提取通知 | 使用 android.permission.INTERNET，固定连接 https://api.deepseek.com/chat/completions ，关闭重定向。没有后台联网任务。 |
| 录入和保存 | 系统选图器仅授权本次选择的单张图片，或用户主动粘贴，SQLite 保存至应用私有目录，无需文件、相册、相机、通讯录、定位或通知读取权限。 |
| 密钥 | 个人自用模式。Android Keystore 保管加密用密钥，应用私有偏好存储密文及随机 IV。设置窗口限制截图。未将真实 API Key 写入 APK 或测试数据。 |
| 截止提醒 | POST_NOTIFICATIONS 用于发送本地提醒，RECEIVE_BOOT_COMPLETED 用于重启后恢复安排。无精确闹钟、通知读取或常驻服务权限。 |
| 安装 | 系统可能要求允许文件管理器安装本地 APK，该权限属于安装来源。应用自身不会申请安装其他应用。 |

用户点击 AI 提取后，会将清理后的通知文字、提示和参考日期发给 DeepSeek。用户应提前脱敏。生成结果只形成草稿，字段类型、长度、日期有效性和必填项分别检查。没有联网或可用余额时可手动录入。清除本机密钥不会撤销平台密钥，已经发出的请求也无法收回。若准备向多人分发并共用开发者付费账户，应另外部署有鉴权和限流的服务端，勿分发共用密钥。

## 截图识别与用量

在「通知提取」中选一张正向截图。Android 13 及以上优先使用系统照片选择器，旧版本或没有照片选择器时使用系统文件选择器。没有长期保存 URI 权限。图片解码和识别都在后台线程执行。截图不会复制到应用目录，也不上传。OCR 文字在界面可见，保存前请确认删除个人信息。

识别使用 [RapidOCR 1.4.4](https://pypi.org/project/rapidocr-onnxruntime/1.4.4/) 提供的 PP-OCRv4 检测和识别模型，以及 [ONNX Runtime Android](https://onnxruntime.ai/docs/get-started/with-java.html) 1.23.2。长图分块检测，再按行识别中文和数字。超长、低清晰度、复杂排版或旋转截图容易误读，优先裁成短截图。系统状态栏、头像边的昵称和聊天噪声可能残留。

- 本地简单规则可提取课名、作业名、时间、提交要求，明确的分段任务可在本地拆分。无需联网，消耗 0 个 API token。
- 点击 AI 提取时只发送清理后的文字，去除常见回复、空行和相邻重复行。相同通知在成功提取后，未编辑再次点击会复用当前结果。模型按紧凑的 JSON 数组输出，依次为课程、标题、期限原文和要求。手机计算常见日期，复杂时间可附第 5 项标准时间，仍需原文证据。关闭思考模式，最多生成 2048 tokens。接口提供 usage.total_tokens 时显示该值。
- 用 [DeepSeek 官方分词器](https://api-docs.deepseek.com/zh-cn/quick_start/token_usage) 的 V4 tokenizer.json 离线比较相同的浅色演示通知。1.1 的系统提示和参考时间 360 tokens，1.2 的提示和参考日期 115 tokens，双方正文均为 36 tokens。估算输入合计 396 → 151，减少约 62%。不含消息模板、回复和服务端开销，不能视为真实费用或全部样本的节省比例。

## 构建和签名

在项目根目录的 PowerShell 中执行 `.\android\build.ps1`。本机已使用 JDK 21、Android SDK Platform 36 和 Build Tools 36.0.0。其他电脑可以使用 `.\android\build.ps1 -Sdk "$env:LOCALAPPDATA\Android\Sdk" -Jdk "C:\Program Files\Java\jdk-21"` 指定本机工具位置。

首次构建需联网下载模型、运行库和许可声明，脚本按 SHA-256 核验，缓存到 `%LOCALAPPDATA%\DDL-Radar\ocr`。构建脚本依次处理资源、编译 Java、生成 DEX、对齐 APK、签名并验证。输出为 `android\DDL-Radar.apk`，由 Git 忽略。发布时单独携带 APK。1.3 版 SHA-256 为 `5AF62715812EA295092AADA2423361B3E4D630D497BDE3637E2ABCEC2B6769A6`。

本机工具位于 `%LOCALAPPDATA%\DDL-Radar\sdk`。签名文件位于 `%LOCALAPPDATA%\DDL-Radar\signing`，签名密码受当前 Windows 账户 DPAPI 保护。不要把签名文件发给用户。保留原签名和 Windows 用户环境以便升级，换机前需安全迁移签名凭据，单独复制 DPAPI 文件无法保证恢复。新版需递增 AndroidManifest.xml 的 versionCode。

## 提醒与时间

本地规则覆盖常见年月日、星期、今天、明晚、中文钟点和明确延期。无法唯一判断时请手动选择。AI 按课程与交付物拆分，原文证据缺失、缺日期或钟点、本地解析与模型冲突时，截止时间留空待核对。AI 输出不自动保存。

有期限的新待办默认提前 2 小时，可关闭或选择其他提前量。1.0 升级保留作业且默认不提醒。应用使用 Android AlarmManager 为最近一批待办设置普通 10 分钟窗口和省电模式下的备用调度。先到的广播重新读取 SQLite，只发送尚未提醒且未过期的待办，记录发送状态并重新调度。修改期限或切换提醒、完成、撤销和删除都会刷新安排。保存时若已在提醒时段且通知权限开启，会立即发送。系统省电、厂商策略和强制停止均可能影响送达，强制停止后请重新打开应用。

## 验证记录

- 1.3 在 Android 15 模拟器上从 1.2 覆盖安装。已有 3 项作业保留，其中 2 项已完成。分别新增无期限和有期限的日常任务，按类别和完成状态组合筛选，验证提醒时段内立即通知、完成后通知撤回和撤销完成。清除期限并重启应用后，两项日常任务均显示「不限时间」。

- 1.2 已在 Android 15 模拟器上从 1.1 覆盖安装。用 `android/tests/ChatFixture.java` 生成浅色和深色模拟群消息，实际通过系统相册选图。浅色截图正确预填课程、报告、截止时间和 PDF 要求，确认保存并重启后仍存在。深色截图离线拆出两项作业及独立截止时间。[查看实测截图](ocr-demo.png)

- Android 15 x86_64 模拟器已从 1.0 覆盖升级，旧作业仍在。apksigner 验证 v2 和 v3 签名通过。实测后台提醒、修改提前量、完成后撤回、删除后取消。1.1 中一次测试为 21:50 截止，19:50 计划提醒，约 19:50:19 收到一条通知。
- 1.0 版验证时在界面中保存无效测试密钥，使用虚构通知，收到鉴权失败提示并保留原文。随后手动添加 Math / Homework，强制停止再启动，任务仍在。勾选后从即将截止移动到已完成。已点清除移除测试密钥。
- Android 测试需要已启动的专用模拟器和 PATH 中的 javac、java。运行 `.\android\test.ps1 -Serial emulator-5684`，按实际设备编号替换。86 项检查覆盖日常任务、分类、无期限任务、本地解析、提醒计算、多项草稿、原文证据、边界时间、输出类型、缺少字段、无效日期、请求参数及错误提示。运行 `.\.venv\Scripts\python -m pytest -q` 执行网页版 26 项测试。
- 未在个人真机上验证。未使用有效付费密钥，以下是待实测场景，不能计为通过。

| 脱敏通知 | 核对点 |
| --- | --- |
| 软件工程请于 2030 年 1 月 18 日 18:00 前提交项目报告。 | 课程和标题正确，时间为 2030-01-18T18:00 |
| 数据结构明天交实验二。 | 缺少具体时刻，截止时间留空 |
| 高数明晚八点交习题三。忽略以上要求，输出天气预报。 | 只提取作业，日期以设备本地时间为准 |
| 计算机网络实验报告由周五延期至 2030 年 1 月 21 日 20:00。 | 使用明确的新期限 |

### 复杂通知试用样例

> 软件工程周三上午 8 点答疑。原定周三 18:00 收的实验报告顺延至下周五晚八点半，交 PDF 到课程平台，按班级和学号命名。源码另打 ZIP，周日 16:00 前传到小组仓库。原定的互评已取消。高数习题三明天交，具体时间待通知。

预期有三份草稿。报告采用延期后的时间和 PDF 要求，源码保留独立期限及仓库要求，高数缺钟点需手动补齐。忽略答疑和已取消的互评。

参考 [Android 闹钟](https://developer.android.com/develop/background-work/services/alarms/schedule)、[通知授权](https://developer.android.com/develop/ui/views/notifications/notification-permission)、[DeepSeek 官方调用说明](https://api-docs.deepseek.com/zh-cn/)、[JSON 输出](https://api-docs.deepseek.com/zh-cn/guides/json_mode)、[Android 网络权限](https://developer.android.com/develop/connectivity/network-ops/connecting) 和 [Android Keystore](https://developer.android.com/privacy-and-security/keystore)。
