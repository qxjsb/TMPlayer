# V0.0.1 架构设计

## 1. 技术基线

保留上游 Kotlin / Compose / TDLib / Android Media3 (ExoPlayer) 路径。以现有 Android app、共享 core/ui 为基础，暂不重构 desktop 或 iOS，也不迁移到 Flutter。当前 Linux 构建包含 app、core、ui 和 desktop，iOS 为条件启用；下表为规划新增的逻辑边界，第一轮优先包划分，验证依赖方向后才拆独立 Gradle module。

| 边界 | 责任 | 依赖 |
|---|---|---|
| upstream adapter | 封装会话、聊天、消息、文件更新与现有 TDLib 事件；维持单账号单客户端实例 | 上游 core 与 TDLib |
| media-domain | MediaRef、MediaItem、Tag、SortPolicy、SearchHit、AccessPolicy；纯函数 | 无 Android API |
| media-index | 本地表、变更队列、增量同步、文本/标签索引、引用集合 | domain, adapter |
| media-stream | 下载仲裁、连续字节区间、恢复、诊断；桥接现有 TdDataSource/TdByteWindow | domain, adapter, Media3 |
| media-search | SearchProvider、查询会话、分页、限流、bot 结果解析 | domain, index, adapter |
| phone-ui | 原创 Material 3 首页、动态双栏、搜索、收藏与播放器 | 上述公开接口 |
| diagnostics | 本地匿名指标、测试注入接口；用户手动导出前脱敏 | domain |

```mermaid
flowchart TD
 UI[手机与平板界面] --> Search[统一搜索]
 UI --> Index[媒体索引与引用]
 UI --> Player[播放器与下载仲裁]
 Search --> Index
 Search --> TG[TDLib 适配器]
 Index --> TG
 Player --> TG
 TG --> Net[Telegram 网络]
```

已核实 Android 入口为 `app/src/main/java/com/tmplayer/player/TdDataSource.kt`，其下游 TdByteWindow；当前公开 ARCHITECTURE.md 还描述了上游 RemedyLadder/RemedyRunner/DecoderPolicy。

## 2. 播放管线

TDLib 是 Telegram 文件字节、权限及校验的唯一授权来源；Media3 负责解析、解码及时间缓冲。每账号每文件一个协调者，播放、预取、封面与完整下载共享下载请求仲裁，避免同一 file_id 多个偏移请求相互覆盖。文件 ID 由 TDLib 维护，不当长期收藏主键。纯策略与 IO 分离，FakeByteSource 可模拟数据延迟与损坏，不伪造真实 TDLib 性能。

状态：Idle → Opening → Buffering → Playing；Seek 时取消旧代请求并重建目标窗口；网络短暂中断进入 Recovering；重试失败进入 Failed。关闭、切换文件、退出登录都必须取消任务和释放 DataSource。以 generation 确认过期回调无法改变新播放状态。

- 下载窗口按当前读取位置及连续可读字节设置。小读合并，估算持续吞吐 EWMA 与播放码率；保留已有 RebufferTarget 的恢复阈值。起播候选 3 至 8 秒，网络波动时前向预取目标候选 15 至 30 秒，进度稳定后回缩，所有参数可实验配置；不得把已下载文件长度等同于可读连续区间。具体 TDLib offset/limit API 以锁定版本为准。
- 优先级：正在播放的阻塞读/seek > 当前前向缓冲 > 下一视频低优先预热 > 缩略图 > 主动完整下载/后台索引。限速失败、FLOOD_WAIT 等按服务端建议暂停，退避带抖动。
- Seek 按播放器真实请求偏移（容器索引或关键帧）定位，不能直接以时长比例替换字节索引。MP4 尾部 moov 和 MKV 稀疏索引必须测试；不能将不连续段拼作可播放前缀。
- 每次读取检查授权、读位置范围、连续可用长度、读超时及取消；读取未就绪需等待而非返回 EOF；只在真实结尾返回 EOF。校验职责维持在 TDLib，失败回退到官方支持的下载/刷新文件引用，禁止关闭完整性检测。动态缓冲在不同码率下配置内存、磁盘上限并真实统计。
- 断网恢复：保留最后可信播放位置，网络恢复重新确认引用与文件状态，仅重试可恢复错误，失败提供重试/关闭/外部播放器（只有可保存、许可的内容才允许导出）。
- 充分使用现有上游 decoder remedy 路径；网络等待与解码失败分别计量，网络卡顿不得无证据地切换软件解码。V0.0.1 不直接接管 CDN 与原始 DC，不关闭 Telegram 校验；对照 #3701、#3262、#1498 的测试后另立实验分支。

指标：首帧时间、等待字节时间、前向连续区间、缓冲事件数/时长、拖动恢复、恢复时间、下载浪费比（实际读/下载分别累计，计数边界明确）、解码掉帧、内存/缓存占用。诊断仅存本地，禁止包含文件内容、手机号、认证码、私有链接及完整聊天 ID。

## 3. 索引与权限

先测试 LibraryIndex 和 LibraryIndexDisk 在中日文及十万条数据下的召回率和延迟。仅在确认容量或检索瓶颈后评估 SQLite。每账号独立 DB/缓存命名空间。主键 (localAccountId, chatId, messageId)。MessageIndex 包含日期、类型、可保存状态、返回的浏览/评论/反应计数、可空成员数、相册 ID、更新时间；Tag 保存原文、规范化形式、别名与人工标签；MediaRefBookMark 最小导航引用。保护内容、秘密/自毁消息根据政策排除持久索引；私有数据仅应用沙盒。

同步由选定的聊天集合启动，分页游标保留在事务内，幂等 upsert、批量删除；更新事件处理编辑、删除、访问撤销，幂等重放。消息跳转前重新确认权限，不能成功校验时不播放保护内容。标签优先 Telegram 文本实体，处理 UTF-16 offset/length 及 emoji/surrogate pair；补充 Unicode hashtag 解析。搜索 NFC/NFKC 按明确规则配置（保留原貌）；中文/日文用 n-gram（2/3 字符）候选索引加原文本验证，单字走有界扫描或独立索引；英文大小写折叠，标签精确匹配。所有查询绑定参数，转义 FTS 特殊语法；不要假设 SQLite 默认分词支持 CJK。

## 4. 统一搜索

SearchProvider 负责能力标记、分页游标、超时、取消接口；本地与远端各自返回来源、类型、链接/引用和可选缩略图；错误按提供者隔离。语义相同的 (chatId,messageId) 去重，bot 文章保留 bot/result 标识；结果不自动转发或点击。

Inline：核验锁定的 TDLib 是否暴露 getInlineQueryResults 与分页字段、要求的聊天上下文及 query 超时，使用用户选定有效上下文；结果自带媒体可仅预览允许查看的内容，发送到聊天须显式确认。普通 bot：用户同意发送后按请求号、目标会话、reply-to、机器人 ID 关联回复；无可靠关联时限制一个在途请求并展示原会话，避免错误挂接。不自动执行 callback、付款或跨账号发送；限流、取消及异常分别处理。缩略图优先采用 bot 自带图片，链接补全按同账号权限、域名/路径校验及并发上限处理。第三方 URL 不自动请求，不将聊天上下文泄露给站点。

## 5. 排序 v1（初始实验参数）

V=views，N=可用的群成员数，R=反应总量，C=评论/回复计数。缺失字段为 null，不能当作零；浏览量包含重复/转发时不代表独立用户。对 N 已知且 N>0：
- 浏览信号 p=min(1,V/N)×V/(V+30)，平滑小样本。
- 互动信号 q=min(1,(R+3C)/(max(V,1)+30))，只计算已知计数；缺 R/C 时降低该项覆盖率。
- 新鲜度 t=exp(-ageDays/30)。
- 评分 = 可用项加权平均（p:0.35, q:0.50, t:0.15），另乘覆盖置信度 (0.5+0.5×可用项权重和)。N/V 缺失时跳过 p；V 缺失时跳过 q，标记数据不足；新内容探索单独时间排序而非造数。未来依据样本调整参数，互动权重较大。去重、来源配额与用户隐藏规则在排序后应用，官方赞助消息不进入此普通内容计算。
V=900,N=1000 与 V=1000,N=1000000 的 p 分别约 0.871 与 0.000971；需考虑其他项条件一致才有可比意义。

## 6. 账号安全与发行

使用自有 API ID/hash（APK 内 API hash 可被提取，因此区别于私密会话密钥）；不收集用户账号密码、验证码或 TDLib 数据库密钥。账号数据库、引用、日志仅本地；Android Keystore 保护可保护的密钥，并明确备份策略，先审查上游现有方案避免重复加密。退出登录时取消下载/索引并按授权删除账号本地数据。发布之前核验现有上游代理、崩溃上报、更新服务器、字幕、链接解析、第三方 SDK，默认关闭非必需网络服务；自有包名/签名/应用名与非官方说明；自有 API ID 不使用上游默认值。发布门禁包括官方赞助消息、状态/已读/自毁等正常行为，并保存许可声明和对应源码。
