# silence

一个基于课程表的「上课自动静音」Android 应用。导入课表后，应用会在上课时间自动把手机切换为静音或振动，下课后自动恢复原来的铃声状态。

适合需要按课表自动保持手机安静、又不想每次手动切换铃声的用户（典型场景是学生上课）。

## 功能

### 核心：上课自动静音

- 依据课表自动计算每节课的静音 / 恢复时间点，用 `AlarmManager` 精确触发。
- 可配置提前 `N` 分钟进入静音、下课后延迟 `N` 分钟恢复。
- 静音方式可选「仅振动」或「完全静音」。
- 进入静音前记录原铃声 / 勿扰状态，下课后原样恢复，不破坏用户原有设置。
- 常驻通知展示「正在静音，预计 HH:mm 恢复」，支持一键「立即恢复」或「本次跳过」。
- 支持开机自启动，重启后自动恢复调度。

### 课程表管理

- 多课表：新建、切换、删除，可设置默认配置模板。
- 课程 + 多个上课时段：周次范围（如 `1-8,10-16`）、单双周、星期、起止节次、自定义起止时间、教室、教师、备注。
- 自定义节次时间表（每天节数、每节起止时间）。
- 周视图横向翻页切换周次，可调整当前周、学期周数、周六 / 周日显隐。

### 导入与导出

- 导入：Excel（`.xls` / `.xlsx`）、HTML 网页课表、ICS 日历（支持 `RRULE` 重复规则）、JSON 完整备份。
- 导出：ICS 日历文件、JSON 完整备份。

### 外观

- 课表外观可调：格子高度、圆角、字号、不透明度、背景。
- 背景支持预设渐变或自定义本地图片。

## 预览

| 周课表主界面 | 课前静音 |
| --- | --- |
| ![周课表主界面](docs/images/01-week.jpg) | ![课前静音](docs/images/02-silence.jpg) |

### 课表设置

| 图三 | 图四 | 图五 |
| --- | --- | --- |
| ![课表设置](docs/images/03-settings.jpg) | ![课表设置](docs/images/04-settings.jpg) | ![课表设置](docs/images/05-settings.jpg) |

## 下载

预构建的 APK 可在仓库的 Releases 页面（GitHub / Gitee）下载，也可以按下方「快速开始」自行构建安装。

> Releases 提供的 APK 为 debug 签名构建，下载后可直接安装；如需正式发布或上架应用商店，再配置 release 签名。

## 技术栈

- Kotlin 2.2 + Jetpack Compose（Material 3）
- Room + KSP（本地数据库）
- DataStore Preferences（配置持久化）
- Navigation Compose
- Kotlin Coroutines
- `AlarmManager`（精确闹钟调度）
- Jsoup（HTML 解析）、jxl（`.xls` 解析）

最低支持 Android 8.0（`minSdk = 26`），目标版本 `targetSdk = 37`。

## 快速开始

所有命令均在**仓库根目录**执行。

### 前置条件

- JDK 17 或更高（已在 JDK 17 与 JDK 25 下验证构建）。
- Android SDK（`compileSdk = 37`，需要 Platform 37 与对应 Build Tools）。
- Android Gradle Plugin 与依赖由 Gradle Wrapper 自动下载，无需单独安装。

### 构建 Debug APK

```bash
# macOS / Linux
./gradlew assembleDebug

# Windows
gradlew.bat assembleDebug
```

预期结果：`app/build/outputs/apk/debug/app-debug.apk`

### 运行单元测试

```bash
# macOS / Linux
./gradlew testDebugUnitTest

# Windows
gradlew.bat testDebugUnitTest
```

预期结果：测试通过，HTML 报告位于 `app/build/reports/tests/testDebugUnitTest/`。

### 安装到设备

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 项目结构

```
.
├── app/
│   ├── src/main/
│   │   ├── java/com/example/silence/
│   │   │   ├── data/        # Room 实体、DAO、数据库、Repository、DataStore
│   │   │   ├── domain/      # 课表 / 周次 / 时间计算逻辑
│   │   │   ├── io/          # Excel / HTML / ICS 导入、备份、ICS 导出
│   │   │   ├── scheduler/   # 静音调度、控制器、广播接收器
│   │   │   └── ui/          # Compose 界面（周课表、课程、设置等）
│   │   └── res/             # 资源与启动图标（mipmap-*）
│   └── src/test/            # 单元测试
├── gradle/                  # Gradle Wrapper、版本目录（libs.versions.toml）
├── build.gradle.kts         # 根构建脚本
├── settings.gradle.kts
└── gradle.properties
```

## 权限说明

应用申请以下权限（见 `app/src/main/AndroidManifest.xml`）：

| 权限 | 用途 |
| --- | --- |
| `ACCESS_NOTIFICATION_POLICY` | 切换 / 恢复系统勿扰（静音）状态 |
| `POST_NOTIFICATIONS` | 显示静音状态与操作通知 |
| `SCHEDULE_EXACT_ALARM` | 在课程边界精确触发静音 / 恢复 |
| `RECEIVE_BOOT_COMPLETED` | 开机自启动恢复调度 |
| `VIBRATE` | 「仅振动」模式 |
