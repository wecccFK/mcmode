# 弹跳靴 / Bouncy Boots

Minecraft Java **1.21.1**, **NeoForge 21.1.172 或更新的 21.1.x**，Java **21**。

穿在脚部装备栏：提高起跳速度（在原版速度上加 0.35），并取消摔落伤害。
防御、韧性、耐久与钻石靴相同。背包图标为自制绿色靴子，穿戴模型沿用原版钻石靴。
脱下或损坏后不再提供免摔落保护。不会免疫虚空、火焰等其他伤害。

## 合成（工作台）

```
黏液球    空      黏液球
黏液球  钻石靴    黏液球
  空     兔子脚      空
```

消耗 4 个黏液球、1 双钻石靴、1 个兔子脚。输出全新物品，不继承输入装备附魔等数据。

创造模式：战斗栏，或启用作弊后执行：

```
/give @s bouncyboots:bouncy_boots
```

## GitHub 云端编译

1. 在 GitHub 创建空仓库（建议名称 `mc-bouncy-boots`，公开或私有均可）。
2. 将本项目内容上传到仓库根目录；必须包括 `.github/workflows/build.yml`、`gradle/wrapper/` 和 `gradlew`。不要把整个项目多套一层目录。
3. 打开仓库 Actions，选择 Build Minecraft Mod；上传后会自动运行，也可用 Run workflow 手动运行。
4. 成功后在该次运行底部 Artifacts 下载 `BouncyBoots-1.21.1-NeoForge`。
5. 解压下载包，将其中的 `.jar` 放到对应游戏实例的 `mods` 目录。

GitHub Actions 不需要个人访问令牌。多人游戏需服务端和客户端均安装本模组。

## 本地编译

安装 JDK 21。Linux/macOS：`chmod +x gradlew && ./gradlew build`；Windows：`gradlew.bat build`。
输出位于 `build/libs/`。本项目使用官方 NeoForge MDK 的 Gradle wrapper。

首次运行建议新建测试存档，并备份重要存档。
