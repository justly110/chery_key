# CheryKeyHook

LSPosed（libxposed API 102）模块：Hook 奇瑞车控 App 的 `CheryBleKeyClient.connect`，导出已解包的蓝牙钥匙会话材料。

## 构建

需要 JDK 17+、Android SDK（compileSdk 36）。在本目录执行：

```sh
./gradlew :app:assembleRelease --offline
```

产物：`app/build/outputs/apk/release/app-release.apk`（使用 debug 签名，可直接安装）。

## 安装与使用

1. 安装 APK，在 LSPosed 中启用模块，作用域勾选 `cn.wfsever.cherycontrol`。
2. 强行停止并重新打开奇瑞车控 App，进入蓝牙钥匙页点击「连接车辆」。
3. 导出材料（任选其一）：
   - root：`adb shell su -c cat /data/user/0/cn.wfsever.cherycontrol/files/chery_key.json`
   - 外部目录：`adb pull /sdcard/Android/data/cn.wfsever.cherycontrol/files/chery_key.json`

输出字段：`vin`、`rawBleId`、`advertisedName`、`pairCodeType`、`phone`、`dtspUserId`、`deviceId`、`role`、`fingerprint`、`rootKey`、`authorizationPayload`、`metadata`。

材料等同于车钥匙，仅用于自有车辆，勿上传或分享。
