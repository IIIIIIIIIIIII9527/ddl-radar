# DDL 雷达 · DDL Radar

把群通知里的作业和日常琐事放进一张清单。蓝色标记作业，青绿色标记日常，点选类别和状态就能看到今天要做的事。

Track assignments and everyday tasks on Android. Read Chinese screenshots offline, review suggested deadlines and set local reminders.

**[下载 Android 2.1 APK · Download APK](https://github.com/IIIIIIIIIIIII9527/ddl-radar/releases/download/v2.1/DDL-Radar-2.1.apk)**　·　[更新记录 · Releases](https://github.com/IIIIIIIIIIIII9527/ddl-radar/releases)　·　[English](#english)　·　[Build & tests](#build-and-tests)

| 全部待办 · All tasks | 日常任务 · Everyday task | 截图提取 · Offline OCR |
| :---: | :---: | :---: |
| ![首页与搜索](docs/home-15.png) | ![日常任务编辑与提醒](docs/daily.png) | ![识别模拟群通知中的两项作业](docs/ocr-demo.png) |

## 中文

### 2.1 新功能

支持 Android 8.0 及以上系统。从 2.0 升级前，建议先导出 JSON 备份，再覆盖安装。查看[升级说明与验收记录](docs/release-2.1.md)或下载 [SHA-256 校验文件](https://github.com/IIIIIIIIIIIII9527/ddl-radar/releases/download/v2.1/DDL-Radar-2.1.apk.sha256)。

| 从计划开始专注 | 核对学习时长 |
| --- | --- |
| ![计时页显示剩余时间和已学习分钟](docs/focus-21.png) | ![近七天的专注趋势及课程分钟数](docs/focus-stats-21.png) |

- 先给未完成作业填写预计分钟，再点「计划 → 开始专注」。一次可设 1 至 120 分钟，最多为作业剩余时间。支持暂停、继续和放弃，返回首页可重新打开。
- 结束后确认记录，整分钟会加到已学习进度并触发重新排期。计时结束不会自动提交或完成作业。
- 「统计 → 作业」按确认日期汇总本机专注时长。手填进度不计入计时统计。JSON 备份保留作业进度，计时和每日统计仅保存在本机。
- 首页和计划页每组最多显示 30 条。搜索、筛选、排序和排期仍覆盖全部记录。

### 2.0 新功能

支持 Android 8.0 及以上系统。建议从 1.7 升级前先导出 JSON 备份，再下载并覆盖安装。

| 批量识别 | 核对改期 | 学习计划 |
| --- | --- | --- |
| ![两张截图识别出三项](docs/batch-20.png) | ![对比原期限与新期限](docs/change-20.png) | ![未来七天学习安排](docs/plan-20.png) |

- **通知变更**。匹配到已有作业时，点「核对已有任务」查看原期限、新期限和通知依据。点「检查并修改」后还需保存。日期矛盾或不明确时手选新期限。取消通知需明确确认删除，删除会停止该项重复和提醒。
- **多图导入**。一次最多选择 8 张截图，整批文字最多 6000 字。可先编辑识别文字，将光标放在对应截图内补充发布日期。请保留截图分隔行。勾选完整且无冲突的新增草稿，核对后批量添加。相似任务与时间冲突要单独核对。
- **学习计划**。在课程作业中填写预计用时和已学习分钟。点首页「计划」调整每天学习时段，查看接下来七天的建议。保存进度后重新分配剩余时间。日常任务不参与排期。
- **可选 AI 拆解**。填写预计用时后点「AI 拆解学习步骤」，手动输入脱敏目标。确认发送后可核对步骤并追加到提交要求，保存作业后生效。排期本身无需密钥。
- 2.0 的 JSON 备份可以保存学习进度，也能读取 1.6 和 1.7 的备份。旧版应用无法读取 2.0 的备份。

### 1.7 功能

| 重复周期 | 学习统计 | 课程占比 |
| --- | --- | --- |
| ![重复周期选项](docs/repeat-17.png) | ![本周完成与七日趋势](docs/stats-17.png) | ![按课程查看作业数量](docs/courses-17.png) |

- 在作业或日常任务中设置截止时间，点「重复周期」选择每天、每周、每月，或自定义每隔 1 至 365 天、周或月。
- 完成本期后，系统保留完成记录并创建下一期，沿用原截止时刻、备注、优先级与提醒。错过多期时跳到下一个未来期限。月末不足天数时使用该月最后一天，之后恢复原定日期。
- 撤销完成会保留已生成的下一期。要停止重复，请将下一期改为「不重复」。日历和统计只包含实际创建的任务。
- 首页「统计」默认显示作业，可切换日常或全部。按时率只计算本周完成且有期限的任务。旧任务没有记录完成时间，仍计入课程总量，不计入完成趋势。
- JSON 备份保留周期和时间记录。1.7 可以恢复 1.6 的旧备份，1.6 无法读取新版备份。

### 1.6 功能

| 截止日历 | 分阶段提醒 | 备份与恢复 |
| --- | --- | --- |
| ![月视图](docs/calendar-16.png) | ![选择多个阶段](docs/reminders-16.png) | ![备份页](docs/backup-16.png) |

1. 点首页「日历」切换月视图或周视图。选中日期后点「当天添加」，默认截止时间为当天 23:59，可手动修改。格子显示未完成数，全部完成显示 ✓，不限时间的任务留在首页。
2. 编辑有期限的任务时，点「到期提醒」多选阶段，最早提前 3 天。多个阶段已经到达时合并提醒一次。点「设置」→「提醒与免打扰」可发送测试通知或设置静默时段。静默结束后已截止的任务不会补发。
3. 点「设置」→「备份与恢复」保存 JSON，或选取已有备份预览后合并。**备份是明文**，请保存在可信位置。课程、标题和截止时间相同的记录保留本机版本。仅 JSON 可恢复，CSV 用于查看清单，ICS 用于导入日历。卸载应用前请先备份。
4. DeepSeek 密钥入口移至「设置」→「密钥设置」。旧版单次提醒、已发送状态和任务优先级随升级保留。

### 1.5 功能

- 在首页搜索课程、标题或备注。点「★ 重要」只看重要与紧急任务，可叠加类别和状态。今日进度统计当前搜索、类别及重要筛选下今天到期的任务，切换状态只改变列表。
- 在编辑页选择低、普通、重要或紧急。点「按截止时间」切换为优先级排序，选择自动保存。横向滑过卡片宽度的三分之一可完成或撤销，也可以点复选框。
- 倒计时每分钟刷新，深色模式跟随系统。取消、延期未定、缺少明确新期限的通知需核对。AI 提取时保留本地草稿，比较两组建议后再保存。

### 安装与使用

1. 用 Android 8.0 或更高版本的手机打开上方 APK，按系统提示安装。已安装同签名旧版时直接覆盖，已有任务和优先级会保留，未设置优先级的旧任务默认为普通。卸载会删除本机数据。
2. 点 **添加待办**。选择蓝色「课程作业」填写课程、标题和截止时间，或选择青绿色「日常任务」只填标题。日常任务可以加备注、设置或清除期限。
3. 点 **全部、作业、日常** 切换清单，再点顶部数字筛选状态。点卡片可编辑、切换类别或删除，勾选完成，再点可撤销。无期限任务排在有期限的未完成事项之后。
4. 有期限的待办默认提前 2 小时提醒。可改为 15 分钟、30 分钟、1 小时、6 小时、1 天、3 天，可多选或关闭。请允许发送通知。系统省电策略可能延迟提醒。

### 从通知创建作业

点 **通知提取**，选取 1 至 8 张微信或 QQ 群通知截图，也可以粘贴文字。手机在本地识别中文和时间，生成可编辑的草稿。请逐项检查，尤其注意旧截图里「明天」对应的日期。只有确认后才会保存。

复杂通知可选用 DeepSeek。在 **设置 → 密钥设置** 填入[自己的 API Key](https://platform.deepseek.com/api_keys)，删除文本中的个人信息，再点 **AI 提取草稿**。每次最多生成 8 项，按个人账户用量计费。手动录入、截图识别、本地解析和提醒均无需密钥。

### 数据和权限

- 待办存放在手机本地。系统选图器仅向应用提供你选中的图片。应用不读取聊天记录或其他应用的通知。
- 点击 AI 提取会向 DeepSeek 发送整理后的通知文字、参考日期及提取指令。学习步骤拆解另行确认发送手填目标、预计分钟、参考日期和拆解要求。截图和任务库留在手机上。Android Keystore 保护用于加密 API Key 的密钥。
- 应用声明联网、发送通知、接收开机完成广播三项权限。重启后会恢复提醒安排。详见[安卓说明](docs/android.md)和[验收标准](docs/spec.md)。

## English

Android 2.1 adds offline focus timers to the study plan. Confirm whole minutes to update assignment progress and recalculate the schedule. The statistics page groups recorded time by day and course. JSON backups include cumulative progress. Timer sessions and daily history stay on this device.

Download Android 2.1 above to import up to eight screenshots at once, review changes to existing assignments and plan seven days of study. Export a JSON backup before upgrading. Recurring tasks and weekly learning statistics remain available. Completing a recurring task creates one future occurrence. Undo keeps that occurrence. The app also supports monthly and weekly calendars, multi-stage reminders and JSON backup/merge. CSV and ICS exports are for viewing and calendar import only. Backups contain plaintext task data. Version 1.5 added support for four priority levels, search across courses, titles and notes, a daily completion summary, live countdowns and system dark mode. Swipe a card horizontally to complete or undo. Local suggestions remain available during AI extraction.

### Install and use

Download the signed APK above on Android 8.0 or later. Install it over a previous release with the same signature to keep existing assignments. Uninstalling clears local data. The app interface is in Chinese.

1. Tap **添加待办** to add an item. Blue **课程作业** requires a course, title and deadline. Teal **日常任务** only needs a title. Notes and a deadline are optional for everyday tasks.
2. Filter by **全部** (all), **作业** (assignments) or **日常** (everyday), then tap a status count to narrow the list. Tap a card to edit it or a checkbox to mark it done and undo.
3. Dated items default to a reminder two hours before the deadline. Allow notifications to receive alerts. Battery restrictions can delay delivery. Clearing a deadline also removes its reminder.

### Import a notice

Open **通知提取** and choose up to eight screenshots or paste text. Chinese OCR and basic date parsing run on the device. Review each draft before saving, especially relative dates in older screenshots.

For complex notices, add [your own DeepSeek key](https://platform.deepseek.com/api_keys) under **设置 → 密钥设置**. Remove private details and tap **AI 提取草稿** to request up to eight drafts. Your account may incur charges. Optional AI step suggestions also require a key. The scheduler works offline.

### Privacy and permissions

Tasks stay in local SQLite storage. The system picker grants access to selected images. The app has no chat or notification-reading access. Only an explicit AI request sends cleaned text, date context and extraction instructions to DeepSeek. AI study steps require separate confirmation and use the goal you enter, estimated minutes, date context and instructions. Screenshots and the task database stay on your device. Android Keystore protects the key used to encrypt the API credential.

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

**2.1 本地验证 · Local verification** — Android 15 模拟器通过 381 项检查，网页端通过 26 项测试。已验证 2.0 覆盖升级和 5000 条任务分页。No physical device or paid API was used.

**2.0 本地验证 · Local verification** — Android 15 模拟器通过 321 项检查，网页版 26 项测试通过。No physical device or paid API was used.

**1.3 验证 · Verification** — Android 15 模拟器通过 86 项检查，网页版通过 26 项测试。86 Android checks and 26 web tests passed. Physical devices and paid DeepSeek requests were not tested for this release.

## 许可证 · License

项目代码采用 [MIT](LICENSE) 许可。PP-OCRv4 模型和 ONNX Runtime 保留原有许可，声明随 APK 分发。

Project code is licensed under [MIT](LICENSE). The APK includes separate notices for the PP-OCRv4 models and ONNX Runtime. See [third-party credits](android/assets/NOTICE.txt).
