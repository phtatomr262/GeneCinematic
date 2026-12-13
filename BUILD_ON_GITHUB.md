# GeneCinematic：一键上传 GitHub 并在线编译

做法与 GeneDungeonInspector 相同：Windows 上传脚本 `upload_to_GeneCinematic.bat` + GitHub Actions 自动构建。

| 项目 | 值 |
| --- | --- |
| 仓库名 | **GeneCinematic** |
| 地址 | https://github.com/phtatomr262/GeneCinematic |
| 分支 | `main` |
| 工作流 | `Build GeneCinematic`（`.github/workflows/build.yml`） |

## 使用步骤

1. 打开 https://github.com/new ，仓库名填 **GeneCinematic**，建议 **Private**，创建空仓库。
2. 安装 Git for Windows（若尚未安装）：https://git-scm.com/downloads
3. 解压本 ZIP，确认 `upload_to_GeneCinematic.bat` 与 `.github`、`GeneCinematicBridge`、`GeneCinematic-Mod` 在同一个目录。
4. 双击 `upload_to_GeneCinematic.bat`，首次按提示登录 GitHub。
5. 打开 https://github.com/phtatomr262/GeneCinematic/actions ，等待 **Build GeneCinematic** 完成。插件约 1~2 分钟；MOD 第一次要下载 Minecraft 和 Forge，约 5~10 分钟，之后有缓存会快很多。
6. 在运行记录底部 **Artifacts** 下载：
   - `GeneCinematicBridge-plugin` → `GeneCinematicBridge-1_0_1.jar`，放进服务器 `plugins/`
   - `GeneCinematic-mod` → `gene_cinematic-1.0.6.jar`，放进客户端 `mods/`
   - `GeneCinematic-server-config` → MM / DungeonPlus 的改动文件

仓库里不需要放任何别的 jar：
- 插件只依赖 paper-api（repo.papermc.io）和 netty（Maven Central，编译期）。MythicMobs 的接口用 `src/mmstubs` 里的空壳编译，签名是照你们的 MythicMobsPremium-5.7.2.jar 抄的，运行时用服务器上的 MM。
- MOD 只依赖 Forge 1.20.1-47.3.0（maven.minecraftforge.net）。

## 编译失败时

打开失败的那一步（**Build plugin** 或 **Build mod**），把第一处 `error:`、`What went wrong` 或 `Could not resolve` 附近的日志发给我。
