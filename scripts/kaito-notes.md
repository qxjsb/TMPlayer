# Kaito Media 0.0.1

这是基于 TMPlayer 修改的独立 Android 客户端，沿用原项目的 GPL 许可，源码见本次发布对应的 Git 标签。与原版分开安装，不迁移登录会话。

- 手机媒体库增加双列视频、群组导航和标签浏览。
- 搜索支持中文简介、机器人查询和 Telegram 帖子预览。普通机器人模式会向所选机器人发送私聊消息。
- 加入引用式收藏、弱网重试调整和预加载控制。

多数安卓手机请选择 arm64-v8a。老款 ARM 设备可选 universal。首次使用需在手机上输入自己在 https://my.telegram.org/apps 申请的 API ID 和 API Hash。请勿向他人提供登录验证码或 API Hash。

首版限量读取媒体，尚未实现全量历史索引。无原帖的部分内联结果仅支持预览。签名证书指纹和文件 SHA-256 随包提供。

本版本使用 Maven Central 的 nextlib，未包含上游定制的部分老格式解码器。未在实体手机上验证 Telegram 登录及长时间播放。对应源码见 https://github.com/qxjsb/TMPlayer/tree/android-0.0.1 。
