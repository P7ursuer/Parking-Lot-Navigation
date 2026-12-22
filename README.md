# Parking Lot Navigation（停车场导航）

基于 Kotlin + Jetpack Compose 的 Android 应用，集成高德导航 SDK，支持室外导航与室内蓝牙信标定位。

## 环境要求

| 项 | 版本 |
|----|------|
| Android Studio | 较新稳定版（支持 AGP 9.x） |
| JDK | 17+ |
| Android SDK | compileSdk 37 |
| Gradle | 9.6.0（已内置 wrapper，无需手动安装） |

> 构建时会通过 Gradle Toolchain 自动解析 JDK；若本机未装 JDK 17，Android Studio 需在 SDK Manager 或项目结构里指定。

## 本地运行

### 1. 拉取代码

```bash
git clone <仓库地址>
cd Parking-Lot-Navigation
```

### 2. 创建 `local.properties`

该文件被 gitignore 忽略、不会随仓库分发，需要每位开发者自行创建，放在项目根目录：

```properties
# 本机 Android SDK 路径（Windows 注意反斜杠转义）
sdk.dir=C:\\Android\\SDK

# 高德开放平台 Key，见下一步申请
AMAP_API_KEY=你的高德Key
```

- `sdk.dir`：改成你自己机器的 Android SDK 安装路径。
- `AMAP_API_KEY`：**不能直接复用他人的 Key**，因为高德 Key 绑定「签名 SHA1 + 包名」，需按下一步申请。

### 3. 申请高德 Key

1. 注册/登录[高德开放平台](https://lbs.amap.com/)，进入「控制台 → 应用管理 → 我的应用」。
2. 创建应用 → 添加 Key，服务平台选择「Android 平台」。
3. 填写：
   - **发布版安全码 SHA1**：调试阶段填调试签名 SHA1（获取方式见下）。
   - **包名**：`com.example.parkinglotnavigation`
4. 将生成的 Key 填入 `local.properties` 的 `AMAP_API_KEY`。

获取本机调试签名 SHA1（Windows）：

```bash
keytool -list -v -keystore "%USERPROFILE%\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
```

### 4. 启动后台管理系统（默认数据源）

App 默认连接同仓库的「backend system」（Spring Boot + MySQL），接口前缀为 `/api/app`：

| 功能 | 接口 |
|------|------|
| 获取验证码 | `POST /api/app/auth/sms-code` |
| 手机号登录 | `POST /api/app/auth/login` |
| 车场/车位快照 | `GET /api/app/snapshot`（每 5 秒轮询） |
| 预约 / 取消 / 到达 | `POST /api/app/reservations`、`DELETE /api/app/reservations/{id}`、`POST /api/app/reservations/{id}/arrive` |

启动步骤：

1. 启动 MySQL（默认 `localhost:3308/parking_lot`，账号 root/123456）。
2. 首次使用请执行 `backend system/src/main/resources/db/schema.sql` 与 `data.sql`；老库执行一次 `backend system/src/main/resources/db/upgrade_mobile.sql` 补字段与表。
3. 启动后端：`cd "backend system"` 后 `mvnw spring-boot:run`（或直接运行打好的 jar）。后端要求 JDK 17，若 `JAVA_HOME` 仍指向 JDK 8 需先切换。
4. 后端启动时会自动补齐 App 室内地图对应的两个车场（`gaoke`、`huigu`）的楼层与车位数据。

演示验证码固定为 `123456`；登录用户存放在 `app_user`，预约记录存放在 `space_reservation`，可在 MySQL 中直接查看，与后台管理端共用同一套车场/车位数据。

默认后端地址为 `http://127.0.0.1:8080`，需配合端口反向映射使用（真机/模拟器通用）：

```bash
adb reverse tcp:8080 tcp:8080
```

或在构建时覆盖地址（模拟器用 `10.0.2.2`、真机用电脑局域网 IP）：

```bash
./gradlew assembleDebug -PAPI_BASE_URL=http://10.0.2.2:8080
```

> 未启动后端时，可在登录页右上角或「我的 - 设置」切换到「本地演示数据」离线体验。

### 5. 构建与运行

命令行：

```bash
# Windows
gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

或用 Android Studio 直接打开项目，点击 Run 运行。

## 常见问题

- **提示「高德 Key 无效 / 鉴权失败」**：确认 `AMAP_API_KEY` 绑定的 SHA1 与本机调试签名一致，包名为 `com.example.parkinglotnavigation`。
- **定位/导航无反应**：检查是否已授予定位、蓝牙权限；真机需开启定位服务。
- **连接后端失败**：确认后台管理系统已在 8080 端口启动、MySQL 可连接，并已执行 `adb reverse tcp:8080 tcp:8080`（或已用 `-PAPI_BASE_URL` 指向正确地址）。
