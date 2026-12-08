# 笔画功能验证与历史共存测试记录

**2026-12-08 身份变更**：当前为「中州鹅 FX」，release 包名 `io.github.sandyyur.zhongzhougoose.fx`、Debug 后缀 `.debug`、诊断包 `.fx.lab`。SDK 锁改用自己的 `sevengod007/librime`，精确保留 `3d94e2e`。以下开发时间、HEAD、run 与“未执行”描述为历史记录，不代表此次改名和 SDK 切换的产品编译或设备验证。当前源码门禁按 FX 名称、更新禁用与自家 SDK 来源检查。

此文档列出后续**获授权后**在云端/一次性模拟器执行的验证；不在手机本地编译，不在原版包上运行测试，不需要卸载原版。现有Direct Rime CI新增C++源码清单已上传测试分支，尚未触发。

## 已有云端基线与本轮待验证改动

### 最新本地：九键分词单引号可作为划动起点

当前HEAD为`bed3321`。普通辅助笔画复用音节显示的改造已推送并触发run`47847051711`；本轮不查询旧任务终态，也不将旧构建当作本次验证。最新只修改`StrokeGestureStart.kt`的输入资格：单个ASCII单引号与字母/数字共用判断，覆盖Fcitx的`apostrophe`/`quoteright`/`'`及符号动作、Android单键宏`KEYCODE_APOSTROPHE`和单字符文本`'`。不按显示标签猜分词，不开放其他标点、多步/多键宏、修饰快捷键或功能键；字母滑入交接保持独立。

短按仍执行原分词动作，达到原接管条件后只发送笔画、取消原点击/下滑；有编码时的`composeOverride`和样式重绑复用现有绑定。开关、组合可用性、长按、CANCEL、多指和残留UP保护未改。新增4项纯规则与6项真实BaseKeyboard绑定/触摸回归源码，共10项；两类现分别为13项和12项。所有新增Kotlin/Android回归均未执行；本轮只做定向源码/分隔符/空白检查，不是Kotlin语法、类型、编译或产品验证。

本轮尚未提交、推送、触发新CI、本地编译、安装或发布。`bed3321`及此前的任何云构建均不包含此次未提交的分词起笔修正。识别几何与阈值、引擎/前2000候选扫描、辅助显示和云工作流不变。

### 已推送历史：普通辅助笔画直接复用音节项

以下为该次改造提交前的记录；该改造现已推送为`bed3321`并触发run`47847051711`，不要将历史中的“未提交”当作当前状态。

当前HEAD为`6a7822b`，下节四行固定键与九键划动工作已推送。本轮按最新用户要求，仅改普通辅助栏Left/Right/Top/Bottom：去掉其独立`StrokeFilterBar/ScrollView`，五笔画作为带`StrokeActionTarget`的`AuxBarAction`走原`RecyclerView + AuxBarAdapter`显示和布局路径。Left/Right复用原行高函数，可见数量固定5；配置末键继续由原pinLastKey路径提供。字体、字号、边距、背景及按压样式跟随音节项；无编码回原快捷键、零匹配保留五项、可用性与旧会话保护不变。AbovePreedit、候选展开、识别规则及云工作流本轮不改。

新增`AuxBarStrokeReuseTest`共8项源码（SDK28/35），覆盖共用视图/字体/主题样式、笔画与音节动作分流、上下文切换、取消/移出/标记取消/多指、不可用再恢复、回收及双向模式重绑的残留UP。已有`StrokeAuxBarVisibilityTest`9项及`VerticalAuxBarPinnedKeyTest`12项改为验证共享列表，保留五类字形、门禁、末键原视图/动作等断言。不再要求普通辅助笔画无视音节主题强制无背景，也不再使用独立可滚动五笔画视口断言。

本轮改造仅在本地，未提交、推送、编译或运行上述Kotlin/Android测试；只做定向连接/分隔符/空白静态检查，不等于编译或产品测试。`6a7822b`及其云任务不能验证本轮未提交改造；本轮未查询旧任务终态。

### 已推送历史：笔画模式保留配置末键，九键与各布局支持划动

用户最新反馈四行九键有编码时五笔画替换了底部已配置固定键，并要求九键和所有布局支持划动。本轮恢复Left/Right普通辅助栏的pinLastKey设置：不是在五项筛选里加命令，仍使用原来的末辅助键视图、动作和占高，五类在剩余区域显示并兼顾低高度。关闭固定键、无自定义键或无编码时不额外显示固定键，Top/Bottom/AbovePreedit/候选展开不复制它；此前“有编码时笔画模式绝不附加pinLastKey”的说明/断言以此处新要求为准。拼音固定行高规则不变。

划动资格从单字母移交规则中分离：新增canStartStrokeGesture，允许普通字母/数字、数字小键盘符号以及单步单输入键/单字符输入宏；绑定覆盖普通/分体/子布局及组合态重绑。内置数字键盘接入同一开关/组合可用性门禁；编辑预览仍禁用。功能键、空格光标、退格、修饰快捷键、多步宏、长按/重复/双击等保护保留，数字不获得字母滑入交接能力。未改StrokeShape、采样阈值、抬手末点保留或引擎筛选规则。

本轮仅本地源码与回归源码，尚未提交/推送、触发云构建或运行Kotlin/Android测试。此前0f37034及run47781471072不含这两项新改动；本轮没有查询其终态，不能将上次in_progress记录当当前状态，也不能将旧产物当此次验证结果。定向静态检查不等于产品测试。

2026-12-07中断收尾已完成：相对0f37034新增22项测试源码（起点规则9、真实BaseKeyboard绑定/触摸6、可见性3、四行固定键测量/触摸4）；两个已有类分别为9和12项。主代理仅运行限定差异/资源/代码连接检查，未运行下方历史全量检查，也没有新云测结果。

### 已推送历史：划动抬手末点保留（0f37034）

用户反馈撇偶尔被识别为竖。源码确认竖容差为向下方向左右各20°，方向读取起点与终点；此前ACTION_UP也走1.5dp采样过滤，可能忽略跨越方向边界的最后一小段。本地在StrokeGestureInput为UP传入finalPoint，在StrokeGestureTracker只对中间点做间距过滤；相同点不重复存储，已有取消、长按、超时、容量限制不变。StrokeShape与所有阈值未修改，也未新增灵敏度档位。

新增4项Tracker和2项MotionEvent回归源码：末段跨撇/点与竖边界、回到竖范围、密度缩放、重复UP、取消、无效坐标、超时及满容量。两个测试类各8项，不以数值示例代替Kotlin/Android验证。该修正已提交推送为0f37034并触发run47781471072；本轮未查询其终态。2662c39及run47759478079不包含该末点修正；也没有任何旧run能验证本轮尚未提交的固定键/九键改动。没有用户实际轨迹，不保证此项修复解释所有误判。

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
   - `input.keyboard.StrokeAuxBarVisibilityTest`（现9项宿主回归，SDK 28/35；原6项保留，新增3项覆盖pinLastKey开关往返、空配置/换键、拼音与笔画共用原底部键及动作；现改为断言五项字形/共用音节适配器/编码显隐/零匹配/外置栏，未执行本轮改造后的用例）。
   - `input.keyboard.AuxBarStrokeReuseTest`（8项新增共享适配器回归源码，SDK28/35；普通辅助栏复用音节项的样式和动作分流，含会话更新、双向重绑、回收、可用性变化及取消/多指；未执行）。
   - `input.keyboard.StrokeFilterBarStyleTest`（10项既有控件回归，SDK 23/28；该控件仍供AbovePreedit和候选展开使用，普通辅助栏已不再实例化它）。
   - `input.keyboard.AuxBarTabLayoutTest`（8项算法用例；按用户确认的新规则更新2项旧预期，新增4项单音节、数量切换、视口变化和异常配置回归，尚未执行）。
   - `input.keyboard.VerticalAuxBarPinnedKeyTest`（现12项宿主用例，SDK 28/35；原8项保留，新增4项覆盖四行笔画区/底部键不重叠、低高度第五项可访问并可点、固定键原动作/最大占半、状态更新不打断按压、composeOverride与注册清理；新增未执行）。
   - `input.keyboard.StrokeGestureStartTest`（现13项纯规则源码，新增4项覆盖分词单引号的Fcitx/Android/符号/文本表示、其他标点排除、抬手/修饰/多步/多键保护及不参与字母移交；未执行本轮用例）。
   - `input.keyboard.StrokeGestureLayoutTest`（现12项真实BaseKeyboard绑定/dispatch源码，保留原6项，新增6项覆盖分词Fcitx/Android/文本绑定、不按标签授权、短按保留、接管不泄漏/残留UP、全选→分词组合态/样式重绑、开关/可用性门禁及接管前后CANCEL；SDK28，本轮未执行）。
   - `ui.main.settings.behavior.data.LayoutCandidateFilterModeTest`（12项源码用例）。
   - `direct-rime`的Snapshot回归及原有候选/布局共享/保存测试。
3. 仅编译交付 `arm64-v8a` 测试包，检查最终合并Manifest/权限/Provider、目标包名与签名；不能只凭build.gradle判定成品。Commit CI的构建矩阵与发布完整性校验均只要求此ABI；Direct Rime CI的x86_64模拟器仍可做内部测试，但不交付其APK。
4. 对每个生成APK执行`python3 tools/verify-direct-rime-apk.py <APK>`，包括笔画表摘要、同步descriptor与许可完整性。
5. 在一次性模拟器执行 `tools/test-direct-rime-frontend.sh`，其中已包含 `input.keyboard.StrokeFilterBarTouchTest`。当前脚本诊断包名为 `io.github.sandyyur.zhongzhougoose.fx.debug`。
6. 保留产品编译和测试日志，测试失败不得将APK标为通过；安装到用户手机需另获明确同意。

## 人工验收

- 原版与测试版同时存在；测试版独立数据，原版设置/词库不变；默认更新入口不推荐原版包。
- “布局设置→辅助筛选栏→位置”下有“候选筛选方式”；拼音显示原数量、笔画固定五类；来回切换不丢原数量；位置无仍记模式。
- 布局/子布局、普通/分体、metadata-only继承、显式覆盖、导入导出/复制/草稿保存一致；展开左栏继承当前来源布局。
- 首字连续笔顺、零匹配时仍可用退格撤笔、展开/收起保持，换方案/编辑框/布局清除；全/字不错误重置；截断时“结果不全”只出现在编码区辅助文本行，五笔画栏不添加状态项。
- 编码区、普通辅助栏和展开左栏统一 `㇐㇑㇓㇔㇖`；筛选区只五项，去掉“首字笔画”/序列标题/撤笔/清除。普通辅助栏与音节共用视图、字体、边距和主题背景/反馈，不叠加笔画样式；AbovePreedit及候选展开本轮不改。左右普通辅助栏在pinLastKey开启且存在自定义键时保留底部原末键，关闭/空配置时不添加；候选展开及上下/外置栏不添加该固定键。四行九键与更低高度下五类应均可访问，固定键有独立空间，切换拼音/笔画/无编码/位置后不残留。
- 本地或编辑框内嵌编码存在才显示笔画筛选；无编码恢复原辅助快捷键、AbovePreedit隐藏；仅剩候选不能保持五项常驻，零匹配但编码在则保留。验证上屏/清空/重新输入、切换普通与展开和布局重载。
- 编码区显示 `原编码 笔画`：点按与划动逐笔同步，撤销/清空立即更新，零匹配仍显示；结束筛选后无残留。普通/展开/浮动显示一致；原编码在编辑框内时只在键盘编码区提示笔画，绝不写入编辑框。中间光标、Unicode补充平面和原高亮样式不受后缀影响。
- 筛选后点击/空格/回车/数字/KP、分页/重名候选/删除/排序，必须选到对应原候选且保留引擎学习。
- 按键行为开关默认关闭；开启后各文字/分体/九键及数字布局的字母/数字/ASCII分词单引号输入键可起笔，覆盖数字和分词宏、KP数字、Android单键宏、单字符文本宏和组合态重绑。分词短按保留原动作，接管后无单引号或下滑宏泄漏，退出组合态/重载后不保留失效起笔资格。五类轨迹/折线、短按/长按/空格光标/退格、CANCEL、多指、跨键、布局变化、快速连续笔画均需回归；关闭开关/组合不可用/编辑预览不可接管，数字和分词键不获得字母滑入交接，其余标点、多步/多键宏与修饰快捷键保留原行为。
- 真实设备上验证最窄侧栏、低高度上下栏、AbovePreedit外栏、分体和浮动；确认点捺字形与触摸区可用。

## 不应隐瞒的限制

当前前2000候选扫描、缺笔顺不匹配；无法安全识别的特殊快捷键/标点在筛选中先被消耗并退出筛选。任意第三方外部引擎、复杂Lua方案、设备误触率/延迟未获验证。已有`e81a1fd`临时测试签名APK，包含编码区后缀与精简样式，但五笔画栏文字为空；不包含本次初始化顺序修正，不能作为修复后的验证产物；没有固定签名或跨构建覆盖安装承诺。
