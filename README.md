<div align="center">

# **SPW Bravais Wall**

#### 为 Salt Player for Windows（SPW 1.20+）打造的 Bravais 拼贴封面墙 & iOS 8 平铺 Coverflow 开源插件

</div>

---

## 功能简介

- **双视图自由切换（配置页开关 + 墙内悬浮一键切换，双向同步）**
  - **Bravais 拼贴墙**：12×8 混合比例磁贴网格，支持自由双向平移或单列纵向滚动，点击就地 6×6 展开并重排相邻卡片；切换排序时封面当帧即时刷新。
  - **iOS 8 平铺 Coverflow**：还原 iOS 7/8 横屏音乐应用的纯正方形专辑封面平铺砖墙（默认 3 行，墙内可切换 `2 / 3 / 4 行`），支持滚轮与拖拽惯性横向滚动；静置纯净无文字遮挡，悬停显示专辑信息与快捷播放，点击展开曲目面板。
- **合并同专辑曲目（配置页开关 + 墙内悬浮一键切换，双向同步）**
  - 按专辑与专辑艺术家（缺省时按同目录回退）智能合并，自动按光盘号 / 曲目号排序；无专辑标签的单曲保持独立卡片。
  - 参照 **Folia Bravais** 为多曲目专辑绘制错开的**唱片叠页边**（悬停或展开时自动收起）与曲目数角标。
  - **Folia 风格专辑曲目侧边面板**：拼贴墙与平铺 Coverflow 下均可点击专辑展开，展示封面海报、年份/曲目数/总时长/流派、一键「播放整张专辑」以及可滚动单曲点播列表（普通模式下自动避让 SPW 底部迷你播放栏）。
- **墙内悬浮工具栏 & 沉浸式全屏**
  - 顶部轻量工具栏：视图切换、行数切换、合并专辑、排序（默认 / 标题 / 艺术家 / 年份 / 随机洗牌 / 重排）、即时搜索过滤、一键定位当前播放（`◎ 定位`）、无边框沉浸全屏（`⛶ 全屏`，按 `Esc` 或点击 `退出全屏` 恢复原窗口状态）。
  - 通过 `PlaybackExtensionPoint` 实时同步当前播放高亮。

## 兼容性与隐私

- **适用平台**：Windows 10/11 x64
- **适用版本**：Salt Player for Windows **1.20.0 及以上**（`spw-workshop-api 0.1.0-dev25` / Compose `1.13.0` / SaltUI `3.1.0`，同时保留对 SPW `1.19.3` 混淆主题的回退兼容）
- **完全本地、无混淆、不联网**：本插件源码完全公开且未混淆，不发起任何网络请求，不修改或写入本地音乐库文件。

## 权限声明与用途

| 权限 ID | 权限名称 | 用途说明 |
| --- | --- | --- |
| `library-read` | 读取曲库 | 读取 SPW 本地曲库曲目元数据（标题、艺术家、专辑、曲目号、时长等）与专辑封面用于渲染封面墙，不会修改或删除任何曲库数据 |
| `class-transform` | 类变换 | 通过官方 `WorkshopApi.hookRegistrar` 在 SPW 顶部标题栏添加墙面入口按钮并托管主内容区域，以原生 Compose 渲染拼贴墙与平铺 Coverflow |

## 安装与使用

1. 前往本仓库 [Releases](https://github.com/y0rh4p0d/SPW-BravaisWall/releases) 下载最新版本的 `plugin-dev.spw.bravais-*.spmod`（或按下方步骤自行构建）
2. 在 SPW 中打开 **设置 → 创意工坊 → 模组管理 → 导入模组**，选择下载的 `.spmod` 文件
3. 启用 **SPW Bravais Wall** 并按提示授予「读取曲库」与「类变换」权限
4. 首次安装若按钮未出现或墙面未生效，重启一次 SPW
5. 点击主窗口顶部标题栏图标打开墙面；插件日志位于插件数据目录下的 `spw-bravais.log`，可用于排查问题

## 可配置项

在 **设置 → 创意工坊 → 模组管理 → SPW Bravais Wall → 右键修改** 中可调整（保存后立即生效，且与墙内工具栏双向同步）：

- `view.coverflow`（默认关闭）：开启 iOS 8 平铺 Coverflow 模式
- `album.merge`（默认开启）：合并同专辑曲目为单张专辑卡片
- `scroll.vertical_only`（默认关闭）：拼贴墙仅纵向滑动并改为单列
- `card.stack_edges`（默认开启）：合并专辑显示 Folia 风格叠页边
- `card.corner_radius`（默认 `0`，范围 `0 ~ 32`）：卡片圆角
- `wall.show_toolbar`（默认开启）：显示墙面顶部悬浮工具栏

## 从源码构建

需要 **JDK 25**。在仓库根目录执行：

```bash
./gradlew build plugin
```

构建产物位于 `build/libs/plugin-dev.spw.bravais-<version>.spmod`。

## 许可证与致谢

本项目采用 [GNU Affero General Public License v3.0 or later (AGPL-3.0-or-later)](LICENSE) 开源，详细声明见 [NOTICE](NOTICE)。

- 布局理念、网格模板、唱片叠页边与专辑侧边面板设计受 [Folia / Bravais](https://github.com/chthollyphile/folia-major) 启发（AGPL-3.0-or-later）
- 衍生自 [SPW-CollageWall](https://github.com/Inefy-03/SPW-CollageWall)（AGPL-3.0-or-later）
- 宿主字节码结构发现改编自 [SPW-Lyrics](https://github.com/GaBoron/SPW-Lyrics)（MIT）
- 播放队列适配参考了 [spw-ai-playlist](https://github.com/AugustuXue/spw-ai-playlist) 与 [spw-folia](https://github.com/azkbzxf/spw-folia)
- 图标与创意工坊封面素材：[SVG 源文件](assets/CollageWall.svg) / [透明 PNG](assets/CollageWall.png)（< 1 MB）
- [SPW Workshop API 官方开发文档](https://saltplayer.com/workshop/)
