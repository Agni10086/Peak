# Peak

个人自用的 AI 健身规划 App（安卓本地版，单机、无账号、数据只存手机本地）。

## 功能

- **AI 计划生成**：接入 DeepSeek，按健身目标、可用时间、身体条件、场地器械生成每日计划；支持预览、换一套、微调。
- **肌肉可视化**：每日计划详情页展示人体肌肉图（正面/背面），高亮当天目标肌群；点击肌群可筛选动作。
- **训练打卡与记录**：逐组打卡、改重量、组间休息倒计时、断点续训；训练结束出总结；历史记录支持按日期/肌群/动作筛选。
- **首页**：今日计划概览、今日目标肌群可视化、快速开始训练入口。
- **自动更新**：启动时检查本仓库 Releases 的最新版本，有新版本弹窗提示并引导下载安装包。
- **数据安全**：备份导出/恢复（JSON，不含 API Key）、清空数据需二次输入确认。

## 技术栈

Kotlin 2.0.21 · Jetpack Compose (Material 3) · Navigation-Compose · Room/SQLite · OkHttp · kotlinx.serialization
AGP 8.13.1 · Gradle 8.14.3 · compileSdk/targetSdk 35 · minSdk 26

## 构建

前置：JDK 21、Android SDK（platforms 35、build-tools 35）、`local.properties` 指向 SDK。

```bash
./gradlew assembleRelease        # 产物：app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest      # JVM 单元测试
./gradlew connectedDebugAndroidTest  # 设备测试（需连接模拟器/真机）
./gradlew lintDebug
```

签名依赖仓库外的 `peak-release.jks` 与 `keystore.properties`（两者均被 .gitignore 排除，不入库）。未提供时 release 包不签名，仅可构建不可发布。

## 发版

```bash
export GH_TOKEN=...              # repo + workflow 权限
python scripts/publish_release.py --repo Agni10086/Peak --tag v1.0.0 \
    --apk dist/Peak-v1.0.0-release.apk --notes-file docs/release-notes-v1.0.0.md \
    --message "完成 Peak v1.0.0"
python scripts/verify_release.py --repo Agni10086/Peak --tag v1.0.0 \
    --apk dist/Peak-v1.0.0-release.apk
```

发布走 GitHub REST API（Git Data API 建 commit/tag、Releases API 上传资产），不依赖 `git push`。

## 隐私

- DeepSeek API Key 由用户在应用内「设置」页填写，仅存本机 SharedPreferences，不入数据库、不入备份、不入仓库。
- 训练数据仅保存在本机 `peak.db`；卸载应用会一并删除，请先用「备份导出」。