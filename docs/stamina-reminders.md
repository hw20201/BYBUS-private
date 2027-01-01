# 体力满通知

## 开启和校准

1. 打开「设置与工具 → 体力满通知」，开启提醒。Android 13 及以上会请求通知权限。如果已拒绝，可通过「打开通知设置」允许应用通知和「体力满通知」频道。
2. 从归途巴士启动游戏。回到提醒页可查看预计回满时间和上次记录。自动估算按每 6 分钟恢复 1 点计算，第一次取值不知道本轮已过多久，可能晚一个恢复周期。
3. 没读到数值、切换账号或换设备游玩后，点「手动校准」，填入当前体力和上限。下一点剩余秒数可填 1 至 360，留空按 360 秒计算。例如体力为 118 / 120，距下一点还有 90 秒，则预计 7 分 30 秒后回满。
4. 「取消本次提醒」保留开关。相同读数和正常恢复不会重新开启本次提醒。消耗或补充体力后重新估算。关闭开关会清除记录、待发闹钟和已发通知。

## 排程与隐私

提醒默认关闭。开启后，仅在本机游戏位于前台时尝试读取当前体力和上限，变化时交给宿主进程，记录保存在应用私有的免备份目录。每台设备只维护一个提醒，不能同步其他设备上的操作。体力已满或超过上限会撤销待发提醒。

宿主使用 Android 的非精确闹钟，未申请精确闹钟权限。系统省电和厂商后台限制可能延迟送达。到期时只提示一次，点击通知打开归途巴士。重启解锁后、覆盖升级后和启动应用时会恢复待发提醒。强行停止应用会清除系统闹钟，重新打开应用后才能恢复。到期时若没有通知权限或频道已关闭，本次通知不会补发。

## 原版通知从哪里来

对 Android 版 `com.ProjectMoon.LimbusCompany` 1.121.1（511）的静态检查支持 Unity 本地定时提醒。这个版本没有找到可供宿主可靠转发的 Firebase Cloud Messaging（FCM）投递入口。

- 游戏清单声明了 `POST_NOTIFICATIONS` 和不对外导出的 `com.unity.androidnotifications.UnityNotificationManager` 广播接收器，`com.unity.androidnotifications.exact_scheduling` 为 0。清单包含 Firebase Auth、Installations 和 Crashlytics 等组件，未见 Messaging 注册器、`com.google.firebase.MESSAGING_EVENT` 服务或 `com.google.android.c2dm.intent.RECEIVE` 接收器。
- 游戏元数据中有 `StaminaManager.ReserveFullStaminaPush`、`CancelFullStaminaPush`、`PushNotificationManager.ReserveStaminaPush`、`STAMINA_PUSH_CHANNEL` 和 `AndroidNotificationCenter.SendNotification`。只在 Firebase 模块名称列表中看到了 `Firebase.Messaging.FirebaseMessaging` 字样，未找到对应类型或体力推送的 FCM 令牌获取、刷新和上报逻辑。
- [Unity 参考实现](https://github.com/Unity-Technologies/com.unity.mobile.notifications/blob/67e2fa130522cd77cb3a2d636857bebc8dd24914/com.unity.mobile.notifications/Runtime/Android/Plugins/mobilenotifications.androidlib/src/main/java/com/unity/androidnotifications/UnityNotificationManager.java) 先保存通知，再用 `AlarmManager` 定时发送带通知 ID 的广播，接收器按 ID 取回内容并调用 `NotificationManager.notify`。单凭这个广播无法识别体力频道。此流程用于解释静态证据，未在真机跟踪该游戏的完整调用链。

## 容器边界

`VirtualAppContainerRuntime` 安装内置 microG，`LimbusActivityCompat` 处理 Google 登录。登录成功不代表游戏已注册 FCM 令牌或建立了下行投递通道。现有 `AlarmManagerStub`、`LimbusNotificationReceiverContext` 和 `NotificationManagerStub` 分别处理本地闹钟、Unity 接收器上下文和系统通知兼容性。宿主的体力提醒使用本地排程，不依赖登录，也不读取、转发或保存 Google 令牌。
