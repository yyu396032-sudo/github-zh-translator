# GitHub 实时翻译（简体中文）

把 GitHub 官方 Android App 里的英文**实时翻译成简体中文**的 LSPosed 模块。
只作用于 `com.github.android`，不改动系统或其他应用。

- 适配：GitHub App **1.287.0**
- 设备：Android 16 (API 36) / aarch64 / LSPosed 2.2.2
- 翻译：**不需要任何 API key**，联网即可（Google 翻译 gtx 端点，失败自动降级到 MyMemory）

## 翻译什么

GitHub App 自带简体中文界面，界面文案本来就是中文，会被过滤器自动跳过。
真正翻译的是**永远是英文的用户内容**：Issue、PR 描述、评论、Release Notes、通知正文。

不做改动的内容（改了会坏）：URL、邮箱、@用户名、commit SHA、文件路径、代码标识符、纯数字。

## 工作原理

```
GitHub App 进程
   └─ TextView.setText(CharSequence, BufferType, boolean, int)  ← hook 这里
        ├─ 过滤器：中文 / URL / 代码 / 数字 → 原样放行
        ├─ 缓存命中 → 立即替换（零延迟）
        └─ 未命中 → 先显示原文，异步翻译完成后回填中文
```

主线程只做查缓存和替换；同一句并发去重；列表复用时会校验控件当前内容才替换。

## 安装

1. 安装 `GitHubZhTranslator.apk`
2. LSPosed → 模块 → 勾选「GitHub 实时翻译」→ 启用
3. 作用域勾选 **GitHub**（`com.github.android`）
4. **强制停止 GitHub App**
5. 重新打开

## 验证

- 模块图标 →「测试翻译」能出译文 = 翻译通道正常
- 打开任意英文 Issue，正文 1~2 秒内变中文
- LSPosed 日志搜 `GitHubZh` 应出现 `已注入 com.github.android`

## 已知限制

- WebView 渲染的页面（README 正文、代码浏览）本版未覆盖；Issue/PR/评论/列表已覆盖
- 首次打开有 1~2 秒「先英文后中文」切换

## 与其他模块共存

- **palimpsest**：同类思路，但需 Vector 框架 + API key，与本模块不通用
- **Languager**：改界面语言，不改内容，不重叠
- **Xposed Translate Text**：会冲突（同样 hook `TextView.setText`），请只留一个
