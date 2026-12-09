# 民大课表 Android

青海民族大学课表 app（Android 版），与 iOS 版同为深色 Liquid Glass 界面：今日 / 周课表 / 设置。

## 功能

- **手机上直接登录**：设置页填学号 + 统一认证密码，直连学校 CAS（RSA 加密提交）登录教务系统拉取本学期课表，不经过任何第三方服务器。
- **课表自动更新**：凭证加密保存在本机（AndroidKeyStore AES/GCM）；打开 app 时若距上次拉取超过 6 小时或已跨天，后台自动重新登录拉取，界面先显示缓存、拉到后无感刷新；设置页有「立即刷新课表」和上次更新时间；拉取失败保留旧数据并提示。
- **切换学期**：设置页「课表数据」里点选学期，按所选 semester.id 拉课表与校历（学期列表来自教务 dataQuery 接口），各学期缓存分开保存；数据地址模式只有一个学期，不支持切换。
- **离线可用**：课表缓存本地，打开即看。
- **app 自更新**：设置页「检查更新」或启动时静默检查 GitHub Releases，有新版弹窗下载安装。
- 退出登录清除凭证与缓存。

## 构建

无 Gradle Wrapper，CI 用 `gradle/actions/setup-gradle` 提供的 gradle（8.9）直接构建：

```bash
gradle assembleRelease
```

- AGP 8.7.3 / Kotlin 2.0.21 / compileSdk 35 / minSdk 26
- 版本号由环境变量注入：`APP_VERSION_CODE`、`APP_VERSION_NAME`（默认 1 / 1.0.1）

## 签名

Release 签名从环境变量读取，CI 中由 GitHub Secrets 注入：

| Secret | 说明 |
| --- | --- |
| `KEYSTORE_BASE64` | keystore 文件的 Base64 内容 |
| `KEYSTORE_PASSWORD` | keystore 密码 |
| `KEY_ALIAS` | 密钥别名 |
| `KEY_PASSWORD` | 密钥密码 |

未配置时自动回退 debug 签名（仅供本地/临时构建，正式分发请配置签名，否则覆盖安装会因签名不一致失败）。

