# Android 媒体客户端 V0.0.1 开发计划

原版固定在 [033de08](https://github.com/dracu-lah/TMPlayer/commit/033de08f0597c983c247eeab1d37390c333c3465)。开发分支 dev/v0.0.1 与基线分支 baseline/v0.0.1 分开。保留 main 供同步。此文档仅记录计划。

## 先验证原版

在基线分支手动运行 Android check，记录运行编号和 head_sha。分别核对共享 JVM、JS、Android 五组单测、Debug APK 与 Preview 压缩检查。构建无凭证。APK 产出不能代替全部测试通过。运行失败时保留首个失败步骤、日志和受影响任务，先复现，不改写基线。

## 第一批改动聚焦播放

1. 复用 app 中 PlaybackRecorder 和 PlaybackMarks。按首帧、播放中断、拖动、切轨分别采集。先用确定性时间序列做回归，避免每次短暂缓冲都算成网络故障。
2. core 的 RebufferTarget 已按吞吐与近期卡顿选择恢复门槛。首次使用 1.5、2.5 或 4 秒，最近一分钟已有一次时用 4 秒，已有两次时用 8 秒。StarvedStall 还有单独的等待字节判断。两者需分组比较。
3. 对照 TdByteWindow、StreamWarmup、DownloadWindow 和 HotSliceCache，测试频繁 seek、尾部索引、弱网切换和同时下载。仅在测得收益后改默认参数。保留开关与回退路径。
4. Android 手机与电视分别做触屏和遥控器回归。共用逻辑变更检查 JVM 和 JS。桌面与网页维持原有 UI，不新增后台任务。

## 媒体库与搜索

扩展 LibraryIndex、LibraryIndexDisk 及 HashtagSearchTest。先测 CJK 子串、标签实体和相册跨消息说明。以账号作用域的 WatchLaterStore 为引用收藏参考，区分 BookmarkStore 时间点和 SettingsStore 收藏聊天。受限内容只保存允许的最小引用，禁止将失效引用作为离线文件恢复。跨设备同步要单独审查。

先接入本地查询和已加入来源。Inline 和普通机器人分别提供适配器，逐次明确向谁发送查询。外链图片使用静态规则分类，不自动请求第三方。推荐用合成计数验证缺失值、重复来源和排序稳定性。

## 发布之前

核对品牌、API 凭证、签名、外部服务、赞助消息、账号数据库密钥迁移、依赖和对应源码。正式发布须另行决定。测试过程中不推送 v 开头的版本标签，不调用部署或公告工作流。
