# DDL 雷达 · DDL Radar

把群通知里的作业和日常琐事放进一张清单。蓝色标记作业，青绿色标记日常，点选类别和状态就能看到今天要做的事。

Track assignments and everyday tasks on Android. Read Chinese screenshots offline, review suggested deadlines and set local reminders.

**[下载 Android 1.3 APK · Download APK](https://github.com/IIIIIIIIIIIII9527/ddl-radar/releases/download/v1.3/DDL-Radar-1.3.apk)**　·　[更新记录 · Releases](https://github.com/IIIIIIIIIIIII9527/ddl-radar/releases)　·　[English](#english)　·　[Build & tests](#build-and-tests)

| 全部待办 · All tasks | 日常任务 · Everyday task | 截图提取 · Offline OCR |
| :---: | :---: | :---: |
| ![按时间排列的两种待办](docs/tasks.png) | ![日常任务编辑与提醒](docs/daily.png) | ![识别模拟群通知中的两项作业](docs/ocr-demo.png) |

## 中文

### 安装与使用

1. 用 Android 8.0 或更高版本的手机打开上方 APK，按系统提示安装。已安装同签名旧版时直接覆盖，已有记录会归入作业。卸载会删除本机数据。
2. 点 **添加待办**。选择蓝色「课程作业」填写课程、标题和截止时间，或选择青绿色「日常任务」只填标题。日常任务可以加备注、设置或清除期限。
3. 点 **全部、作业、日常** 切换清单，再点顶部数字筛选状态。点卡片可编辑、切换类别或删除，勾选完成，再点可撤销。无期限任务排在有期限的未完成事项之后。
4. 有期限的待办默认提前 2 小时提醒。可改为 15 分钟、30 分钟、1 小时、6 小时、24 小时或关闭。请允许发送通知。系统省电策略可能延迟提醒。

### 从通知创建作业

点 **通知提取**，选一张微信或 QQ 群通知截图，也可以粘贴文字。手机在本地识别中文和时间，生成可编辑的草稿。请逐项检查，尤其注意旧截图里「明天」对应的日期。只有确认后才会保存。

复杂通知可选用 DeepSeek。在 **密钥设置** 填入[自己的 API Key](https://platform.deepseek.com/api_keys)，删除文本中的个人信息，再点 **AI 提取草稿**。每次最多生成 8 项，按个人账户用量计费。手动录入、截图识别、本地解析和提醒均无需密钥。

### 数据和权限

- 待办存放在手机本地。系统选图器仅向应用提供你选中的图片。应用不读取聊天记录或其他应用的通知。
- 仅点击 AI 提取时，应用才向 DeepSeek 发送整理后的通知文字、参考日期及提取指令。截图和任务库留在手机上。Android Keystore 保护用于加密 API Key 的密钥。
- 应用声明联网、发送通知、接收开机完成广播三项权限。重启后会恢复提醒安排。详见[安卓说明](docs/android.md)和[验收标准](docs/spec.md)。

## English

### Install and use

Download the signed APK above on Android 8.0 or later. Install it over a previous release with the same signature to keep existing assignments. Uninstalling clears local data. The app interface is in Chinese.

1. Tap **添加待办** to add an item. Blue **课程作业** requires a course, title and deadline. Teal **日常任务** only needs a title. Notes and a deadline are optional for everyday tasks.
2. Filter by **全部** (all), **作业** (assignments) or **日常** (everyday), then tap a status count to narrow the list. Tap a card to edit it or a checkbox to mark it done and undo.
3. Dated items default to a reminder two hours before the deadline. Allow notifications to receive alerts. Battery restrictions can delay delivery. Clearing a deadline also removes its reminder.

### Import a notice

Open **通知提取** and choose a screenshot or paste text. Chinese OCR and basic date parsing run on the device. Review each draft before saving, especially relative dates in older screenshots.

For complex notices, add [your own DeepSeek key](https://platform.deepseek.com/api_keys) under **密钥设置**. Remove private details and tap **AI 提取草稿** to request up to eight drafts. Your account may incur charges. All other features work offline.

### Privacy and permissions

Tasks stay in local SQLite storage. The system picker grants access to the selected image. The app has no chat or notification-reading access. Only an explicit AI request sends cleaned text, date context and extraction instructions to DeepSeek. Screenshots and the task database stay on your device. Android Keystore protects the key used to encrypt the API credential.

The app declares internet access, notification posting and boot completion to restore reminders.

## Build and tests

**Android** · Windows PowerShell, JDK 21, Android SDK Platform 36, Build Tools 36.0.0, Platform Tools. Set `JAVA_HOME` and add the JDK bin directory to `PATH`. Replace the SDK path and emulator serial as needed.

```powershell
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
.\android\build.ps1 -Sdk $sdk -Jdk $env:JAVA_HOME
.\android\test.ps1 -Sdk $sdk -Serial emulator-5554
```

首次构建会下载并校验 OCR 依赖，输出 `android\DDL-Radar.apk`。测试需要已启动的安卓模拟器。自行构建使用本机签名，无法直接覆盖不同签名的发布版。

The first build downloads and verifies OCR dependencies. It signs the APK with a local key. A build with a different key cannot update an installed release. Tests require a running emulator.

**本地网页版 · Optional web app** · Python 3.11+. 网页版只管理作业，与手机数据独立。The local web app handles assignments only and does not sync with Android.

```powershell
python -m venv .venv
.\.venv\Scripts\python -m pip install -r requirements.txt
.\.venv\Scripts\python -m pytest -q
.\.venv\Scripts\python app.py
```

打开 [localhost](http://127.0.0.1:8000)。可在启动前设置 `DEEPSEEK_API_KEY`。Open the local page in a browser. Optionally set the environment variable before starting the server.

**1.3 验证 · Verification** — Android 15 模拟器通过 86 项检查，网页版通过 26 项测试。86 Android checks and 26 web tests passed. Physical devices and paid DeepSeek requests were not tested for this release.

## 许可证 · License

项目代码采用 [MIT](LICENSE) 许可。PP-OCRv4 模型和 ONNX Runtime 保留原有许可，声明随 APK 分发。

Project code is licensed under [MIT](LICENSE). The APK includes separate notices for the PP-OCRv4 models and ONNX Runtime. See [third-party credits](android/assets/NOTICE.txt).
