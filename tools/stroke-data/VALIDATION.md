# 笔画共存测试版验证清单（未运行产品测试）

此文档列出后续**获授权后**在云端/一次性模拟器执行的验证。不是执行记录；不在手机本地编译，不在原版包上运行测试，不需要卸载原版。现有Direct Rime CI新增C++源码清单已上传测试分支，尚未触发。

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
- 首字连续笔顺、零匹配撤清、展开/收起保持，换方案/编辑框/布局清除；全/字不错误重置；截断提示可见。
- 筛选后点击/空格/回车/数字/KP、分页/重名候选/删除/排序，必须选到对应原候选且保留引擎学习。
- 按键行为开关默认关闭；开启后中文组合字母键区五类轨迹/折线；短按/长按/空格光标/退格、CANCEL、多指、跨键、布局变化、快速连续笔画。
- 真实设备上验证最窄侧栏、低高度上下栏、AbovePreedit外栏、分体和浮动；确认点捺字形与触摸区可用。

## 不应隐瞒的限制

当前前2000候选扫描、缺笔顺不匹配；无法安全识别的特殊快捷键/标点在筛选中先被消耗并退出筛选。任意第三方外部引擎、复杂Lua方案、设备误触率/延迟未获验证。没有签名APK交付或永久调试签名承诺。
