# 潜渊 Undertow 1.4.1 统一工程

参阅 [玩家指南](玩家指南.md) 了解装备、设置指令与演示方法。

一份源码为三个游戏环境各生成一份完整包和一份纯客户端环境包。完整包包含全部环境效果。每个实例只安装一个匹配的 JAR。完整版联机时两端同步安装，环境版仅装在客户端。

| Minecraft | 运行环境 | 已验证的加载器和依赖 |
|---|---|---|
| 1.20.1 | Java 17 | Fabric Loader 0.16.10，Fabric API 0.92.3+1.20.1 |
| 1.21.1 | Java 21 | Fabric Loader 0.16.10，Fabric API 0.116.6+1.21.1 |
| 1.21.1 | Java 21 | NeoForge 21.1.219，无需 Fabric API |

## 开发入口

在本机工程目录运行 `.\build.cmd --test`，构建并测试两个版本的三个目标。只想重新打包时可以双击 `build.cmd`。输出在 `build/libs`。版本号只改根目录的 `VERSION`，构建时自动写入文件名、清单和两个加载器的模组信息。

| 改动内容 | 维护位置 |
|---|---|
| 水洞判定、普通游泳六向扰动及短时扬沙 | ambience/src 下的 CaveWater 和 Sediment |
| 本地状态、呼吸时钟、环境设置和细沙绘制 | ambience/src 下的 AmbientState、Breathing 和 AmbientOptions |
| 读取世界、渲染及设置页 | ambience/mc-各版本/src 下的 WaterMap、AmbientClient 和 AmbientScreen |
| 环境版独立入口和水雾 | ambience/mc-各版本下的 fabric、neoforge 和 lite |
| 气体、灯具、心理压力、失明和溺水计时 | core 下的 Dive.java |
| 水下每刻行为、补给、泥沙、流速、操作与状态同步 | DiveSession.java、DiveFrame.java |
| 卡住概率、碰撞截面、脱困与保护计时 | Snag.java、各版本 Passage.java |
| 预设与世界配置 | DiveRules.java、各版本 Station.java、RuleCommands.java 和 DiveSettings.java |
| 手电筒电池与物品数据 | FlashlightPower.java、各版本 Flashlight.java |
| 引导绳路径和自动回收 | Guideline.java |
| 备用气瓶容量及指示条 | CylinderGas.java |
| 水洞生成和演示关布局 | Karst.java、CourseLayout.java |
| HUD、音效时机、绳段绘制、缺氧渐黑 | DiveHud.java、DiveView.java |
| 贴图、模型、声音、语言 | resources/assets/undertow |
| 合成配方和水洞放置参数 | resources/data/undertow |
| Minecraft 1.20.1 接口与 Fabric 事件 | mc-1.20.1/fabric |
| Minecraft 1.21.1 共用接口 | mc-1.21.1/common |
| 1.21.1 加载器注册、事件及网络 | mc-1.21.1/fabric、mc-1.21.1/neoforge |

环境功能在 `ambience/src/main/java/dev/undertow/ambient`，玩法核心在 `core/src/main/java/dev/undertow`。两者只依赖 Java 17 标准库。构建时各编译一次，三个完整包复用玩法和环境代码，三个环境包仅保留环境代码。环境版与完整版分别有独立客户端入口和水雾注入。打包时检查环境版是否混入玩法类及数据包。两代游戏的物品存储、世界查询、注册事件、渲染接口和战利品表仍各自适配。新增物品、按键或数据包时应检查每个目标的注册入口。若修改网络消息的格式，应同步更新协议版本和客户端、服务端的对应测试。

新增机制可以先改共享逻辑并添加测试，再运行 `.\build.cmd --target core` 快速检查。需要新游戏接口时再改对应的适配代码。发布前运行一次完整测试。

## 构建选项

默认构建全部六个包。`--edition ambient` 只构建环境版，`--edition full` 只构建完整版，均可与 `--target` 和 `--test` 组合。

```powershell
.\build.cmd --test
.\build.cmd --target core
.\build.cmd --target 1201-fabric --test
.\build.cmd --target 1211-fabric --test
.\build.cmd --target 1211-neoforge --test
```

完整版沿用 dive_v3 与 controls_v3，扬沙和视距按 1.3.0 的服务端状态计算。接通背具时，环境版的额外颗粒、面镜和水雾会让位给经典效果。环境版没有自定义网络通道。设置页面读写沿用服务端权限校验，改动存档前会比对页面打开时的配置。

环境测试覆盖六向扰动、材质、洞穴识别、短时消退、视距、原地换装、音效调度和旧配置读取。`ClassicSiltTest` 对照 1.3.0 检查黏土水道中 480 刻的面镜扬沙时长、峰值附近的颗粒数、遮罩透明度和视距。核心测试覆盖通道宽度、脱困扬沙、灯具、预设、倒计时、应急补气、气量消耗、自动收线、HUD、音效和数据帧。完整测试会对每个目标检查水洞生成、演示关连通和密封。发布时还单独做了加载器无窗口初始化检查，日常构建无需启动游戏。

## 换电脑或从源码压缩包恢复

本机工作目录已配置好。源码包不包含个人路径、JDK、Minecraft 客户端和第三方依赖。

1. 准备 Python 3.12、JDK 17 和 JDK 21，使用启动器安装并启动过上表的目标环境。完整构建依赖启动器的 libraries 目录，以及 NeoForge 21.1.219 安装时生成的已映射 1.21.1 客户端和映射数据。
2. 复制 `local.example.json` 为 `local.json`，填入两个 JDK 根目录和游戏库目录。也可以使用 JAVA17_HOME、JAVA21_HOME、MC_LIBRARIES。确保命令行可运行 Python。
3. 在工程根目录运行 `python build.py --test`。首次构建从 Mojang 和 Fabric 仓库获取缺失的客户端、映射、API 和转换工具并验证摘要。缓存默认放在 .cache，可以在 local.json 添加 cache 指向独立目录。
4. 本机预设的 .python-path 和 local.json 只在当前电脑使用。若更换 Python 安装位置，更新 .python-path 或移除它并改用系统 Python。更换 JDK 或游戏目录时更新 local.json。

旧发布包和存档保持原样。尚未验证跨版本存档迁移、完整图形客户端通关及真实多人联机。
