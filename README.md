# 归途巴士

Android《边狱巴士》非官方汉化启动器，免 Root。基于 [BYBUS](https://github.com/gravere/BYBUS)，参考 [LimbusLocalizer](https://github.com/KONGT1AO/Limbus-Company-Localization-Sandbox) 的文本呈现思路；与游戏官方、原汉化组及 BYBUS 上游无隶属关系。

[正式版下载](https://github.com/hw20201/BYBUS-private/releases/latest) · [本次变更](docs/release-notes.md) · [构建与签名](docs/building.md) · [反馈](https://github.com/hw20201/BYBUS-private/issues)

## 精简首页

- 新拟态圆润功能面板，常用入口统一尺寸。底部大按钮负责启动或返回游戏，右下角的 ⓘ 打开运行状态。
- 在「更新与副本」手动检查 Google Play 增量更新。断网或检查失败不阻止已有游戏启动。
- 移除上游社区、内嵌竖屏和巡航入口，关闭旧版相应偏好；保留汉化、字体、Mod、游戏副本、账号与数据维护。
- 无商业加速器推广、广告图片及赞助入口；[网络帮助](docs/network-partner.md)仅提供中立排查步骤。

## 开始使用

需要 Android 8.0 及以上的 64 位 ARM 设备。安装后从首页或「设置与工具」准备游戏和汉化包。

| 你的情况 | 操作 |
| --- | --- |
| 首次安装游戏 | 点「导入游戏」，导入完整的 ARM64 安装包，或先安装桌面原版再从桌面创建副本 |
| 希望在启动器里更新 | 已有独立副本时，点「更新与副本 → 检查 Google Play 更新」，核对版本和流量后下载补丁 |
| 希望继续跟随桌面原版 | 保持「跟随系统」，桌面原版更新后下次启动同步 |
| 已有完整游戏备份 | 在「维护与关于 → 数据迁移」导入，不必先解压 |

在汉化中心下载[都市零协会](https://github.com/LocalizeLimbusCompany/LocalizeLimbusCompany)中文包，或导入自己的 ZIP / 7z 汉化包，再点「启动游戏」。实际译文依赖汉化包，不会凭空补写缺失内容。

build.456 的固定 UI 标签和首页播报字幕已获用户真机确认正常。公告缺译仍待截图排查；图片横幅不会自动变成中文。

## 体力满通知

在「设置与工具 → 体力满通知」开启提醒并允许通知。归途巴士根据本机游戏中记录的体力变化估算回满时间，只保留最近一次提醒。未能读取数值或换设备游玩后，可以手动校准。系统省电可能延迟通知。详见[体力提醒说明](docs/stamina-reminders.md)。

## 游戏字体与 Mod

在「设置与工具 → 游戏字体」选择内置字体，或导入 TTF / OTF / TTC。字体仅保存在本机；选择后完全结束游戏再启动，不能只返回旧进程。中文覆盖、字宽、换行、裁切与性能仍需真机确认。内置字体保留各自许可证。

Mod 与音乐沿用现有资源替换机制，不执行导入包中的 DLL、脚本或安装器。仅使用有权使用的内容。详见[支持格式](docs/mod-package-format.md)。

## 安装与更新

保留包名 `io.github.gravere.bybus`，使用专属固定签名。首次不能直接覆盖上游签名版；迁移前备份重要数据并确认游戏账号已绑定。之后用本仓库同签名 APK 覆盖安装，**不要先卸载或清除数据**。

游戏本体、启动器和汉化包分别更新。

- [游戏本体](docs/multichannel-game-updates.md)仅支持在线下载匹配的增量补丁。没有合适的补丁时，请先更新桌面原版再同步，或导入新版完整安装包。
- 更新归途巴士时，从本仓库 Releases 下载 `GuituBus-Android.apk` 覆盖安装。上游 APK 使用不同签名。
- 汉化包可在汉化中心更新或重新导入。

需要修复、换机或导出数据时，先停止游戏，再使用「维护与关于」里的诊断、修复或数据迁移。备份资源不等于绑定账号，游客账号尤其要先绑定。

## 反馈与贡献

请在本仓库 Issues 反馈，附机型、系统、启动器版本、游戏版本、汉化包版本和复现步骤。必要时导出诊断包，上传前检查个人信息；不要上传密钥、账号密码、完整游戏资源或存档。公开附件所有人均可访问。

[构建指南](docs/building.md) · [项目架构](docs/project-architecture.md) · [Android 适配](docs/android-runtime-portability.md) · [第三方声明](THIRD_PARTY_NOTICES.md)

历史文档可能描述上游完整功能，不代表精简版仍开放这些入口。保留兼容类、协议字段、历史记录和署名不等于开放上游社区或自动化功能。

## 许可证

沿用 [GPL v3](LICENSE)，BYBUS 原创代码及第三方组件、字体、翻译保留各自版权与许可。感谢 BYBUS、LimbusLocalizer 与相关汉化贡献者。本项目与 Project Moon 无隶属关系。
