# FX EVO 接手卡 · Zhongzhou-Goose

只要说「读取 AGENTS.md，按规范同步 FX EVO」即可。提交 SHA 由 Git 查询，标题编号是功能标识而非固定哈希。

- 上游 `SandyYuR/Zhongzhou-Goose:Zhongzhou-Goose` → 个人镜像 `sevengod007/Zhongzhou-Goose:Zhongzhou-Goose`，严格对齐上游，不保留个人提交。用户已授权上游重写时也对齐，无需追加非快进授权；推前核验最新远端旧 SHA，非快进只用绑定该值的 `--force-with-lease`，远端竞态重新核验，不用裸 force。docs、site 与引擎镜像按用户明确的跨仓范围分别处理，不混入本 EVO 补丁。
- 个人开发分支 `Zhongzhou-Goose-fx-evo` = 主线 + 以下线性补丁。冻结 `Zhongzhou-Goose-fx-base` 不改名、不提交、不推送。用户特意要求其他操作时另行核对授权。
- 新机器先 `git clone -b Zhongzhou-Goose-fx-evo https://github.com/sevengod007/Zhongzhou-Goose.git`，进入仓库。推荐完整历史、Python 3.9+、Git 2.45+。新窗口不要假设 origin 指向个人仓库。

## A · 个人独有，按编号维护

- FX-01：应用 ID `io.github.sandyyur.zhongzhougoose.fx`，企鹅图标、FX 名称、个人渠道与独立缓存。保留更新开关默认关闭、上游署名与个人发行地址分离。
- FX-02：`tools/signing/` 的同签名校验、工作流、产物命名和发行限制。不得轮换证书或扩大发版权限。EVO 推送只做 CI，不发布 APK。
- FX-03：`native/rime-sdk.lock.json` 指向个人 librime 已发布 SDK。不能用主线锁覆盖；不能因引擎变基自行替换锁内 SHA。
- FX-04：候选栏全／字默认关，个人内置引擎、候选版本和会话保护、同次合成复位及测试；不要误删上游普通筛选。外置 EVO 不冒充此能力。
- FX-05：个人预设升级指纹、旧包样本及改动保护。保留历史，不把个人试用指纹提交上游。
- FX-06：WebDAV `fx-layouts-v1.json` 与个人 `sevengod007.github.io/ZzG-see-me/` 网页入口。
- FX-07：本维护规范与脚本。PR #154 和 #156 已在主线，不要作为个人补丁重复重放。

### 必须逐项保留的细节

- FX-01：正式 FX 共用包名与证书，Debug 有 .debug 后缀。保留各密度、圆形、单色及 Debug 企鹅，关于页全彩不染色；更新关闭时手动跳转个人 Releases，使用 update_release_cache_sevengod007_fx_v1，手册及原作者链接不改为个人地址。
- FX-02：签名校验、只允许指定证书、临时材料清理、拒绝临时证书、聚合二次校验与测试；arm64-v8a / x86_64 版本码下限 112 / 114，不得降低。保留 PR、性能构建与独立工作流分支限制。
- FX-03：版本以锁文件和公开资产为准，标签必须指向构建时的源码，而非重组后的新提交。SDK 发布与 APK 发布分开。
- FX-04：保留设置搜索、全／字状态高亮、隐藏不占位、网格与流式 40dp 行高、候选刷新队列、过期会话拒绝，关闭或离开时清理。单字优先不删除词组。
- FX-05：万象旧九键十四键、R2/R3、普蓝试用版配色/图标/布局；保留同长度修改保护及来源说明。个人样本与主线部分测试样本不同，投稿时不能替换上游测试。

## B · 主线已包含，核查行为而非重复移植

- 音节辅助栏高度按容器与可见数计算，少时靠上留白，不拉伸；笔画五格。InputView 销毁调用窗口 onScopeTeardown 解除监听；activeSelection 保留 @Volatile 或等效可见性。
- PR #154/#156：布局与主题分离、按项绑定和回退、图标大小写、通用 T9 和万象IME、布局对象操作、助手保护、内置水彩/普蓝及水彩 R4 的 LF/CRLF 指纹。WebDAV 快照功能共有，文件名与网页入口才是个人差异。

## C · 主动变化及已知限制，不能擅自恢复

- API 23 四 ABI → API 30 双 64 位；全／字由默认提供改为手动启用。不要恢复旧专用万象数字盘、末键全宽特例或重复编辑入口。
- 冻结 Base 的 Nightly 仍限旧 fx；EVO 的 Nightly 仅允许 fx-base。两者均不能从自身发布。发布前重新核对并单独确认策略，禁止为发版解冻 Base 或放宽 EVO。README 的 FX Test 旧称不是当前分支名。

## 同步流程

1. 先看 `git status -sb`、`git worktree list`、分支、远端归属和 Actions/待发 SDK。不要覆盖脏树、隐式 stash 或打断在途发布；记录正在构建的原始提交。新功能用 `FX-编号 中文说明` 独立提交，同步维护本清单及检查；避免 merge 提交。原有功能的后续调整可以沿用对应编号。
2. `python3 tools/fx/sync.py check` 离线检查关键标记；`python3 tools/fx/sync.py plan` 只抓取两端到隔离引用，从旧 EVO 顶端识别连续、线性的 FX 补丁后缀，列出其旧基线与最新上游，不修改工作区或服务器。浅克隆先补历史；镜像非快进本身不是停止理由，旧基线之前的下游提交不当作个人补丁。脏树、非规范补丁或远端竞态先核查。
3. 获准本地整理后运行 `python3 tools/fx/sync.py prepare`，自动重查并在旁边新建 review 工作区，仅重放个人补丁。若已同步则不新建。冲突、空提交或检查失败时停在副本；只在副本中查看 `git status`、`git rebase --show-current-patch`，按功能融合后指定文件 `git add`，再 `git rebase --continue`；必要时只在副本 `git rebase --abort`。不要全选 ours/theirs 或盲目 skip。
4. 核验上游是候选祖先，比较 `git range-diff 旧基线..旧EVO 新主线..候选`、`git diff 新主线 候选`、候选提交次序及 `python3 tools/fx/sync.py check`。脚本只查关键标记，不证明行为正确。按变更和用户要求选择测试，默认不重复长回归，不声称真机通过。报告变更、遗漏风险、待处理冲突与实际验证。
5. 脚本永不推送。按当前阶段授权执行，复核个人与上游 SHA；镜像严格对齐无需追加非快进授权，个人 EVO 只推已验证的完整重放结果，不先推裸上游。改写限定 `--force-with-lease=refs/heads/<分支>:<核验过的远端旧值>`，显式候选 SHA 和完整目标引用，不用裸 force，不自动更新 lease。若同仓多分支均获准更新，优先原子推送，禁止推到上游。远端有变化先调查。回读远端；确认本地原分支仍干净且指向原旧值后才用 `git reset --keep` 对齐已核验的新值，检查 tracking；冻结和其他 worktree 不动。

## 跨仓 SDK 交接

只有获准构建和发布才操作。先检查 `sevengod007/librime` 的 `fx-evo` 同 SHA 的 Android SDK 工作流及既有 Release，防止重复派发。重写历史前确认排队任务和已发布标签的归属；不得把旧产物冒充新提交。双 ABI、宿主测试和打包成功后核对 `sdk-manifest.json`、源码、官方基线、工具链、依赖、文件清单、链接测试、SHA256SUMS。用对应原始源码提交打唯一 `android-sdk-日期-fx-evo-序号` 标签，上传 ZIP、清单和摘要，默认预发行、不设 latest。公开回下载确认后才单独更新中州鹅个人 EVO `native/rime-sdk.lock.json` 的 tag、sha256、librime_commit、upstream_commit；保留个人仓库、文件名和双 ABI。只推授权范围，观察前端 CI，不发布 APK。若只是历史整理，源码未变不必重发 SDK，不改旧标签。
