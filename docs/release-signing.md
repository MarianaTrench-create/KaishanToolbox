# Release 签名说明

`v1.0.0`、`v1.0.1` 是课程实践与开源展示构建，`assembleRelease` 默认使用 Android
Debug 证书签名，因此可以直接安装，但**不适合作为长期正式发布密钥**。

Debug 证书 SHA-256：

```text
978153a205fc8d16c19419e3b3ab82edabb2b54debc9743a47c2d98dfa513866
```

正式发布时请在本地生成自己的密钥库，并确保 `*.jks` 与 `keystore.properties`
不进入 Git。后续版本应改为读取环境变量或 `keystore.properties`；替换签名后，
已安装 Debug 证书版本的设备需要卸载旧包才能安装。

