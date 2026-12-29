<p align="center">
  <img src=".github/assets/wechatduo-icon.png" width="128" alt="WeChatDuo 图标">
</p>

<h1 align="center">WeChatDuo</h1>

<p align="center">
  <strong>微信 8.0.81 液态玻璃界面增强模块 · LSPosed (libxposed API 102)</strong>
</p>

<p align="center">
  基于 <a href="https://github.com/AieXile/WeChat_LiquidGlass">AieXile/WeChat_LiquidGlass</a> 二次开发，由 <a href="https://github.com/llllLzDanny">llllLzDanny</a> 持续维护，专为微信打造 iOS Liquid Glass 风格视觉与交互体验。
</p>

> [!WARNING]
> 本项目仅供学习、研究与个人测试，与腾讯、微信及 Apple 无任何官方关联。修改宿主界面可能触发账号风控，请优先使用测试账号并做好数据备份。

<p align="center">
  <a href=".github/assets/wechat-duo-home.png"><img src=".github/assets/wechat-duo-home.png" width="44%" alt="WeChatDuo 模块首页"></a>
  &nbsp;
  <a href=".github/assets/wechat-duo-bar.png"><img src=".github/assets/wechat-duo-bar.png" width="50%" alt="微信液态玻璃底栏"></a>
</p>

## 核心功能

### 1. 液态玻璃悬浮底栏
- **通透悬浮材质**：采用 Android `RenderNode` / `RenderEffect` 与 AGSL 实时折射着色器，在微信底部标签栏上呈现通透的微磨砂玻璃胶囊，后方列表内容柔和透出。
- **跟手玻璃滑块与果冻动效**：支持任意位置起手拖拽，按下膨胀、跟手实时折射，单点切换时以平滑弹簧阻尼滑动吸附，收缩回当前页灰底时自然无黑边、无抽搐。
- **玻璃内外双态裁剪**：滑块覆盖范围内的图标与文字实时呈现完整微信绿填充态，滑块之外保持干净的镂空黑色线条态；未读红点与数字角标完整保留原生红色，切换与返回不闪烁。
- **自定义强调色**：支持在微信设置中自由切换预设色、RGB 或 `#RRGGBB` 十六进制颜色。

### 2. 聊天页视觉与交互增强
- **渐变磨砂顶栏**：进入聊天页即刻生效，顶栏采用多层渐进模糊与平滑淡出过渡，消除硬边切线，兼顾标题清晰度与滚动通透感。
- **悬浮液态玻璃输入栏与按钮**：底部输入栏与顶部圆形按钮均适配尺寸自适应 AGSL 边缘折射，四周折射均匀自然。
- **沉浸式底部导航条**：聊天页自动匹配系统手势导航栏与页面背景色，消除底部分割感，退出聊天页后自动恢复。
- **长按消息防错位悬浮窗**：长按消息弹出操作菜单时自动锁定底层列表滑动，避免手指微动导致菜单与消息分离，并同步适配液态玻璃风格。

### 3. 通讯录与菜单主题适配
- **通讯录纯白分组头与 iOS 分割线**：将通讯录拼音首字母、`星标朋友`、`我的企业` 等分组栏由原生灰底调整为与联系人一致的纯白底色，并在分组结尾增加贴近 iOS 风格的细分割线。
- **实时磨砂「+」更多功能菜单**：首页右上角「+」弹窗适配实时采样背景的通透磨砂表面，保持原生干净的顶栏按钮布局。

### 4. 精简模块应用与框架管理
- **MIUIX 风格模块首页**：基于 Compose + Miuix 构建，顶部配备平滑渐变磨砂标题栏，集中展示 LSPosed 框架连接状态、使用指南与详细设置入口。
- **隐藏桌面图标**：可在详细设置中一键隐藏桌面启动图标，隐藏后仍可通过 LSPosed 模块页直接进入管理界面。

## 主题与视觉变化一览

| 页面 / 区域 | 微信原生表现 | WeChatDuo 液态玻璃主题 |
|---|---|---|
| **首页底栏** | 实色不透明底栏，无跟手交互 | 通透悬浮液态玻璃胶囊 + 跟手折射滑块 + 滑块内全绿填充 / 滑块外镂空黑线 |
| **聊天页顶栏** | 实色顶栏与内容硬分割 | 进入即生效的渐进式渐变磨砂顶栏，无横向切线 |
| **聊天页输入栏与导航条** | 实色底栏，小白条背景易割裂 | 悬浮液态玻璃输入栏与圆形按钮 + 沉浸式同色底部导航条 |
| **消息长按菜单 & 首页「+」菜单** | 常规实色弹窗，长按滑动易错位 | 液态玻璃 / 实时磨砂背景，长按时锁定列表滚动防错位 |
| **通讯录分组** | 灰色底分组栏 | 纯白底分组栏 + iOS 风格分组分割线 |
| **深色 / 浅色模式** | 各自独立配色 | 全模块自动跟随系统与微信深浅色主题切换玻璃底色、高光与阴影 |

## 安装与使用

1. 确保设备已安装支持 **libxposed API 102** 的 LSPosed 框架（建议 **Android 13+**，完整 AGSL 折射需硬件加速）。
2. 安装 WeChatDuo APK。
3. 在 LSPosed 中启用 **WeChatDuo**，作用域勾选 **微信**（支持范围：**微信 8.0.81**）。
4. 强行停止并重新打开微信即可生效。

### 微信内开关位置

| 功能 | 入口路径 | 开关名称 |
|---|---|---|
| 首页悬浮底栏 | 我 → 设置 → 界面与显示 →「支持横屏模式」下方（或 App 首页） | 首页悬浮底栏 |
| 全局液态玻璃通透度 | 我 → 设置 → 界面与显示（或 App 首页） | 全局液态玻璃通透度（0%–100%，默认 60%） |
| 聊天顶栏与悬浮输入栏 | 我 → 设置 → 聊天 →「可按住 转文字」下方（或 App 首页） | 聊天悬浮输入栏 |
| 底栏强调色 | 我 → 设置 → 底栏图标和文字颜色（或 App 首页） | 预设色 / RGB / `#RRGGBB` |

> 为兼容既有 LSPosed 作用域与配置迁移，`applicationId` 保持为 `io.github.aiexile.liquidglass`。

## 本地构建

需要 **JDK 21**、Android SDK Platform **37.2**、Build Tools **36.0.0**。

```bash
./gradlew :app:assembleDebug
```

产物输出至 `app/build/outputs/apk/debug/app-debug.apk`。

## 致谢

- **[AieXile](https://github.com/AieXile)** (`WeChat_LiquidGlass`) & **[liuran001](https://github.com/liuran001)** (`WeChat-LiquidGlass`)：上游模块与渲染架构基础
- **[Kyant0](https://github.com/Kyant0)** (`AndroidLiquidGlass`)：Backdrop / Shapes 渲染基础
- **[HaperWu](https://github.com/HaperWu)**、**[3bdul7akim](https://github.com/3bdul7akim)**、**[tiann](https://github.com/tiann)**：液态玻璃交互与弹簧物理参考
- **[Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)** & **libxposed / LSPosed**：模块界面组件与框架支持

详见 [LICENSE](LICENSE)。
