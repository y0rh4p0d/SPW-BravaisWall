<div align="center">

# **SPW Bravais Wall**

#### 为 Salt Player for Windows (SPW 1.20+) 打造的 Bravais 拼贴封面墙 & 平面 Coverflow 插件

</div>

---

## 特性

- **双视图自由切换（内置配置开关 + 墙内悬浮一键切换）**
  - **Bravais 拼贴墙**：12×8 混合比例磁贴网格，自由双向平移或单列纵向滚动，点击就地 6×6 展开并重排相邻卡片。
  - **iOS 8 平铺 Coverflow**：还原 iOS 7/8 横屏音乐应用的无边框纯封面砖墙（默认 3 行，支持墙内 2/3/4 行切换），滚轮/拖拽惯性横向滚动，静置无文字遮挡、悬停显示信息与快捷播放、点击展开专辑曲目面板。
- **沉浸式全屏 & 随时进入播放控制**：
  - 墙内工具栏一键进入无边框全屏沉浸视图（自动隐藏侧栏、标题栏与底部栏，退出全屏自动恢复原窗口状态）。
  - 全屏底部常驻轻量播控浮条（迷你封面、上一首 / 播放暂停 / 下一首、`播放控制 ↗` 一键跳回 SPW 原生完整播放与歌词控制界面、`退出全屏`），普通模式下同样避让 SPW 底部迷你播放栏。
- **合并同专辑曲目（内置配置开关 + 墙内悬浮一键切换）**
  - 按专辑与专辑艺术家（缺省时按同目录回退）智能合并，自动按光盘号/曲目号排序；无专辑标签的曲目保持独立单曲卡片。
  - 参照 **Folia Bravais** 为多曲目专辑卡片绘制错开的**唱片叠页边**（悬停或展开时自动收起）与左上角曲目数角标。
  - **Folia 风格专辑曲目侧边面板**：在拼贴墙与平面 Coverflow 下均可展开专辑详情与曲目列表，支持一键播放整张专辑或点播任意单曲。
- **更高上限的墙内交互**
  - 墙面顶部轻量悬浮工具栏：切换拼贴墙 / Coverflow、切换合并专辑 / 单曲模式、排序（默认 / 标题 / 艺术家 / 年份 / 随机洗牌）、即时搜索过滤（歌名 / 专辑 / 艺术家 / 年份 / 流派）、一键定位当前播放（`◎`）。
  - 实时播放状态同步（`PlaybackExtensionPoint` + `WorkshopApi.playback.isPlaying()`）。
  - 分层返回逻辑：点击返回先依次关闭专辑面板 → 关闭搜索 → 收起展开卡片 → 退出墙面。
  - 已原生适配 **SPW 1.20.0**（`spw-workshop-api 0.1.0-dev25` / Compose `1.13.0` / SaltUI `3.1.0`），并保留旧版 SPW 混淆主题回退。

## 安装与使用

1. 在 SPW 中打开 **设置 → 创意工坊 → 模组管理 → 导入模组**，选择构建产物 `plugin-dev.spw.bravais-1.0.0.spmod`
2. 启用 **SPW Bravais Wall** 并授予「读取曲库」与「类变换」权限
3. 首次安装若按钮未出现或未生效，重启一次 SPW
4. 点击主窗口顶部标题栏图标打开墙面；可在墙面顶部工具栏或模组配置页随时切换 **平面 Coverflow** 与 **合并专辑** 开关

## 可配置项（与墙内工具栏双向同步）

- `view.coverflow`（默认关闭）：平面 Coverflow 模式
- `album.merge`（默认开启）：合并同专辑曲目
- `scroll.vertical_only`（默认关闭）：拼贴墙仅纵向滑动并改为单列
- `card.stack_edges`（默认开启）：合并专辑卡片显示 Folia 风格叠页边
- `card.corner_radius`（默认 `0`，范围 `0 ~ 32`）：卡片圆角
- `wall.show_toolbar`（默认开启）：显示墙面顶部悬浮工具栏

## 构建

需要 JDK 25。在仓库根目录执行：

```bash
./gradlew build plugin
```

产物位于 `build/libs/plugin-dev.spw.bravais-1.0.0.spmod`。

## 致谢

- 布局理念、网格模板、唱片叠页边与专辑侧边面板设计受 [Folia / Bravais](https://github.com/chthollyphile/folia-major) 启发（AGPL-3.0-or-later）
- 衍生自 [SPW-CollageWall](https://github.com/Inefy-03/SPW-CollageWall)（AGPL-3.0-or-later）
- 宿主字节码结构发现改编自 [SPW-Lyrics](https://github.com/GaBoron/SPW-Lyrics)（MIT）
