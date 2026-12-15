# 开山工具箱 v1.0.1

修复 Release 版本使用“抠图 → 人像 AI 分割”时闪退的问题。

## 问题原因

R8 在压缩 Release 时裁剪了 ML Kit 人像分割依赖的运行时 JNI 注册方法
`com.google.android.gms.internal.mlkit_vision_mediapipe.zzhr.zzb(long)`。
设备加载 `libxeno_native.so` 时注册失败并触发 `SIGABRT`；Debug 构建不启用 R8，
因此没有复现。

## 修复与验证

- 在 `app/proguard-rules.pro` 中完整保留 ML Kit 内部 `mlkit_vision_*` 类和成员。
- 新增 `scripts/verify_release_mlkit_jni.ps1`，直接检查 Release DEX；旧 v1.0.0
  失败，新 v1.0.1 通过并保留 `byte[][] zzb(long)`。
- Android CI 增加 Release 构建和 JNI 回归守卫。
- vivo V1981A（Android 12 / API 31）真机复测：人像分割完成、结果页正常、
  透明 PNG 保存成功，应用进程保持存活，Dropbox 无新增 native crash。
- JVM 单元测试 13 项通过，`lintDebug` 0 error，Release R8 构建通过。

## 下载

- `KaishanToolbox-1.0.1-arm64-v8a.apk`（95,767,641 字节，推荐）
- `KaishanToolbox-1.0.1-armeabi-v7a.apk`（75,186,917 字节）
- `SHA256SUMS.txt`

## 升级说明

`v1.0.1` 与 `v1.0.0` 使用同一 Android Debug 证书签名，可直接覆盖安装，无需卸载。
如系统仍提示签名冲突，请先备份数据再卸载旧版本。

Debug 证书 SHA-256：

```text
978153a205fc8d16c19419e3b3ab82edabb2b54debc9743a47c2d98dfa513866
```
