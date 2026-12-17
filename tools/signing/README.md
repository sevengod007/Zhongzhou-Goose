# 中州鹅 FX 固定 Release 签名

## 固定身份

此策略移植自已授权测试分支 `44aa068d`，沿用原 FX 公开证书及 `sevengod007/Zhongzhou-Goose` 分发仓库，不生成或轮换任何密钥。应用分支为 `Zhongzhou-Goose-fx`；工作流仅允许在该仓库、该分支手动勾选发布，并等待四 ABI 和全部单测门禁。不会因为 push 自动发布。

应用内检查保持关闭；关于页不联网检查新版本，版本入口直接打开个人仓库 Releases。源码链接固定本次 APK 修订，手册、隐私说明及致谢仍指向上游。新版工具检查、分层 PR、设备回归和共享 JVM action 均保留，不照搬旧 CI。

- 应用包名：`io.github.sandyyur.zhongzhougoose.fx`。
- 密钥别名：`zhongzhou-goose-fx`。
- 证书 SHA-256：`7b961ee3d4961d59eca6a6e4b8f26169d61a5eaa2530df71bf1d9b277da9ff88`。
- 公开策略：[`release-signing.json`](release-signing.json)。证书不是私钥，公开摘要可安全进入源码。

Release 构建与性能比较的真实产品出包入口统一使用长期 FX 密钥。GitHub Actions 使用仓库 Secrets：

| Secret | 用途 |
| --- | --- |
| `FX_SIGNING_KEY` | PKCS12 密钥文件的 Base64 |
| `FX_KEY_ALIAS` | 固定别名 |
| `FX_KEY_PASSWORD` | 密钥库及私钥密码 |

缺失、错误密码、别名错误或证书不匹配时，`build-release.sh` 会在其调用 Gradle 和子模块准备前失败，**不再生成临时密钥**。CI 的前置 SDK 准备不注入正式签名 Secrets。证书正确还须用私钥成功生成 CSR，防止误把公开证书当成签名私钥。

密钥仅在 runner 临时私有目录解码，权限为 `0600`，脚本退出时清除，不进入 APK artifacts。不得使用 `set -x`，不得打印密码/Base64，不得提交或上传私有目录。GitHub Secrets 写入后无法读回；本地离线备份不可省略。此前 `ZZG_TEST_KEYSTORE_*` 作为历史测试用途保留，但不用于 FX Release。

## 本地构建

在安全环境中设置 `SIGN_KEY_FILE`、`SIGN_KEY_ALIAS`、`SIGN_KEY_PWD`，或将文件替换为 `SIGN_KEY_BASE64`。两个文件来源不能同时设置，避免隐藏覆盖。不要把密码写进命令行、源码或日志。然后运行：

```sh
bash tools/foxy-perf/build-release.sh /absolute/path/to/release-output
```

该入口只接受固定 FX 密钥。普通 Debug/AndroidTest 仍用调试签名和 `.debug` 独立包名，不是 Release 更新包；不能用临时 Debug 证书代替此 Release 签名。

## 成品和发布门禁

`release_signing.py verify-apk` 调用 Android build-tools **36.1.0** 的 `apksigner verify --verbose --print-certs`、`aapt2 dump badging` 和 `aapt2 dump xmltree`。只有真实签名验证成功、唯一证书摘要匹配、包名精确相等、非 debuggable、非 testOnly、无 instrumentation 且版本码达到对应 ABI 下限才通过。保留新版四 ABI：`armeabi-v7a=111`、`arm64-v8a=112`、`x86=113`、`x86_64=114`；未降低原测试版 ARM64 的 112 下限。ABI 必须唯一，发布聚合还会与 ZIP 中实际原生库目录交叉核对。

```sh
python3 tools/signing/release_signing.py verify-apk /path/to/direct.apk
```

上传 artifacts 前核验一次；`prepare-release-assets.py` 从真实 APK 再验一次，不信任 sidecar 自报通过。产物与发布目录记录公开 `signing-verification.json`，含证书/包名/版本码和 APK 摘要，无密码或私钥。

版本码最低值是防误降的基线，**不是自动递增器**。当前 ARM64 版本码为 112；后续发布不得低于用户已安装版本，按 `Versions.baseVersionCode` 管理。相同版本码的手动侧载可能被系统允许，但商店/更新渠道可能要求递增。仅固定签名不能保证包名变化、降级或异签名旧包可覆盖。

## 密钥维护及旧包

2026-12-08 为 FX 新建专用 RSA-4096 / SHA256withRSA 长期密钥，经用户明确选择创建。私有原件及密码保存在源码仓库之外，由持有人另做离线加密备份；源码仓库只保留公开证书指纹。不要因清理工作文件而删除密钥备份，不要每次运行重新生成。

新密钥**无法让已有异签名 FX 安装直接升级**；保留旧安装兼容性需要其原私钥（只有 APK/证书不能恢复私钥）。不得以卸载或清数据作为自动修复。本配置没有卸载、安装或迁移用户数据。

更换密钥是一次发布身份变更，不能只改策略摘要或覆盖 Secrets；须专门授权并规划 Android 支持的签名轮换与兼容性验证。密钥丢失会丧失继续签出兼容更新的能力；密钥泄露可能被用于冒签。

## 验证

```sh
python3 -B -m unittest discover -s tools/signing -v
python3 -B -m unittest discover -s tools/input-perf -p test_apk_signers.py -v
bash -n tools/foxy-perf/build-release.sh
actionlint .github/workflows/ci.yml .github/workflows/foxy-release-perf.yml
```

这些 Python 回归和密钥预检不等于实际 APK 编译/验签/设备覆盖安装。第一次授权的云构建仍需检查真实 APK 的上述报告和实际包身份。
