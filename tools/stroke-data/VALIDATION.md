# 笔画共存测试版验证清单

此文档列出后续**获授权后**在云端/一次性模拟器执行的验证；不在手机本地编译，不在原版包上运行测试，不需要卸载原版。现有Direct Rime CI新增C++源码清单已上传测试分支，尚未触发。

## 已有云端基线与本轮待验证改动

### 最新本地：划动抬手末点保留（尚未提交）

用户反馈撇偶尔被识别为竖。源码确认竖容差为向下方向左右各20°，方向读取起点与终点；此前ACTION_UP也走1.5dp采样过滤，可能忽略跨越方向边界的最后一小段。本地在StrokeGestureInput为UP传入finalPoint，在StrokeGestureTracker只对中间点做间距过滤；相同点不重复存储，已有取消、长按、超时、容量限制不变。StrokeShape与所有阈值未修改，也未新增灵敏度档位。

新增4项Tracker和2项MotionEvent回归源码：末段跨撇/点与竖边界、回到竖范围、密度缩放、重复UP、取消、无效坐标、超时及满容量。两个测试类各8项，全部新增用例**尚未执行**，不以数值示例代替Kotlin/Android验证。没有用户实际轨迹，不保证此项修复解释所有误判。2662c39及run47759478079均不包含此次本地修改；本轮未查询该run终态、未编译、推送、触发新CI或安装。

### 前一轮显示与行高修改的历史记录

`e81a1fd`的Commit CI（run `47752452206`）已完成：ARM64 Release构建及APK资源/原生依赖/ART检查成功，App JVM 3587项中14项失败，build-logic 24项通过。旧7项失败已消除：StrokeGestureInputTest 6项、SubLayoutStorageLabelTest 10项全部通过；PreeditStrokeDisplayTest 12项、CandidateFilterSourceTest 6项也全部通过。

新14项失败集中在五笔画标签为空：StrokeAuxBarVisibilityTest跨SDK执行12项/10失败，StrokeFilterBarStyleTest执行20项/4失败。用户实测反馈辅助筛选栏与展开栏均可操作但笔画不显示，与测试一致。共用StrokeFilterBar先赋字形再设置单行，后一步经TextView转换逻辑用父类空文本覆盖AutoScaleTextView自绘文本。

本地已定向改为先设置单行、再赋`㇐㇑㇓㇔㇖`；原测试断言全部保留，并增加三种样式初始化后立即检查字形的断言。**该修正尚未编译或实际重跑，不能称14项已通过；已生成的e81a1fd APK仍有空白问题，不含此修正。** 不改点击、筛选、编码显隐、字体或背景规则，修复后的云测和设备显示均待验证。

用户确认“统一固定行高”后，本地另将左右音节辅助栏改为始终按`可用音节区高度 / tabVisibleCount`计算每项高度，移除少量音节均分铺满的分支。单音节只占顶部一行，不足留空、超出滚动；九键和二十六键共用规则。底部固定键占用空间的算法、空闲快捷键、上下/外置/展开栏及五笔画栏均不改。已调整旧算法预期，新增4项算法与2项键盘宿主回归源码；**这些测试尚未执行，现有e81a1fd APK不包含此改动。**

## 当前允许且已运行的检查

```sh
python3 -m unittest discover -s tools/stroke-data -v
python3 tools/stroke-data/check_sources.py
bash -n tools/test-direct-rime-frontend.sh
```

15项Python回归（8项数据+7项ZIP资产检查器）、258个XML解析、JSON/Python AST、资源重名、源代码包名与Provider隔离、JNI构造签名静态对照、git diff --check。以上不证明Kotlin/C++可编译或真实APK可安装。

## 待云端验证

1. 使用仓库现有prepareRimeSdk和宿主CMake入口，执行原生engine-test（默认包含笔画）以及`--stroke`/CTest `stroke-filter-contract`。
2. `:app:testFxDebugUnitTest`（不只跑新测试，防止旧布局存储及候选接口回归）；新测试包括：
   - `core.StrokeFilterStateTest`、`core.DirectRimeInteractionContractTest`。
   - `input.keyboard.CandidateFilterSourceTest`、`StrokeGestureTrackerTest`、`StrokeGestureInputTest`、`TextKeyboardCandidateFilterFallbackTest`。
   - `input.preedit.PreeditStrokeDisplayTest`（12项显示用例，e81a1fd云测已通过，修复后仍需回归；涵盖指定五类字形、逐帧追加/撤清、编码不变时更新、无效状态清除、笔画独显、原数据/格式和UTF-16光标保持、截断提示移至编码区辅助文本行）。
   - `input.keyboard.StrokeAuxBarVisibilityTest`（6项宿主回归，SDK 28/35，覆盖四种内置位置与AbovePreedit、相同筛选状态只变编码显隐、无编码回退、零匹配、拼音及固定快捷键配置保留）。
   - `input.keyboard.StrokeFilterBarStyleTest`（10项控件回归，SDK 23/28，覆盖仅五项、无常驻背景、三种样式与字体、低高度滚动、按下时会话身份与取消/多指安全）。
   - `input.keyboard.AuxBarTabLayoutTest`（8项算法用例；按用户确认的新规则更新2项旧预期，新增4项单音节、数量切换、视口变化和异常配置回归，尚未执行）。
   - `input.keyboard.VerticalAuxBarPinnedKeyTest`（8项宿主用例，SDK 28/35；新增2项覆盖左右栏少量音节靠上留空、滚动后回到单音节、尺寸变化及底部固定键不受影响，尚未执行）。
   - `ui.main.settings.behavior.data.LayoutCandidateFilterModeTest`（12项源码用例）。
   - `direct-rime`的Snapshot回归及原有候选/布局共享/保存测试。
3. 仅编译交付 `arm64-v8a` 测试包，检查最终合并Manifest/权限/Provider、目标包名与签名；不能只凭build.gradle判定成品。Commit CI的构建矩阵与发布完整性校验均只要求此ABI；Direct Rime CI的x86_64模拟器仍可做内部测试，但不交付其APK。
4. 对每个生成APK执行`python3 tools/verify-direct-rime-apk.py <APK>`，包括笔画表摘要、同步descriptor与许可完整性。
5. 在一次性模拟器执行`tools/test-direct-rime-frontend.sh`，其中已包含`input.keyboard.StrokeFilterBarTouchTest`。脚本的诊断包名已改成`io.github.sevengod007.zhongzhougoose.stroketest.debug`。
6. 保留产品编译和测试日志，测试失败不得将APK标为通过；安装到用户手机需另获明确同意。

## 人工验收

- 原版与测试版同时存在；测试版独立数据，原版设置/词库不变；默认更新入口不推荐原版包。
- “布局设置→辅助筛选栏→位置”下有“候选筛选方式”；拼音显示原数量、笔画固定五类；来回切换不丢原数量；位置无仍记模式。
- 布局/子布局、普通/分体、metadata-only继承、显式覆盖、导入导出/复制/草稿保存一致；展开左栏继承当前来源布局。
- 首字连续笔顺、零匹配时仍可用退格撤笔、展开/收起保持，换方案/编辑框/布局清除；全/字不错误重置；截断时“结果不全”只出现在编码区辅助文本行，五笔画栏不添加状态项。
- 编码区、普通辅助栏和展开左栏统一 `㇐㇑㇓㇔㇖`；筛选区只五项，去掉“首字笔画”/序列标题/撤笔/清除/额外固定键；无常驻按键背景，仅按压反馈。拼音原样式和固定键配置不变。
- 本地或编辑框内嵌编码存在才显示笔画筛选；无编码恢复原辅助快捷键、AbovePreedit隐藏；仅剩候选不能保持五项常驻，零匹配但编码在则保留。验证上屏/清空/重新输入、切换普通与展开和布局重载。
- 编码区显示 `原编码 笔画`：点按与划动逐笔同步，撤销/清空立即更新，零匹配仍显示；结束筛选后无残留。普通/展开/浮动显示一致；原编码在编辑框内时只在键盘编码区提示笔画，绝不写入编辑框。中间光标、Unicode补充平面和原高亮样式不受后缀影响。
- 筛选后点击/空格/回车/数字/KP、分页/重名候选/删除/排序，必须选到对应原候选且保留引擎学习。
- 按键行为开关默认关闭；开启后中文组合字母键区五类轨迹/折线；短按/长按/空格光标/退格、CANCEL、多指、跨键、布局变化、快速连续笔画。
- 真实设备上验证最窄侧栏、低高度上下栏、AbovePreedit外栏、分体和浮动；确认点捺字形与触摸区可用。

## 不应隐瞒的限制

当前前2000候选扫描、缺笔顺不匹配；无法安全识别的特殊快捷键/标点在筛选中先被消耗并退出筛选。任意第三方外部引擎、复杂Lua方案、设备误触率/延迟未获验证。已有`e81a1fd`临时测试签名APK，包含编码区后缀与精简样式，但五笔画栏文字为空；不包含本次初始化顺序修正，不能作为修复后的验证产物；没有固定签名或跨构建覆盖安装承诺。
