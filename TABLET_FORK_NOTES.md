# Oime 平板九宫格改造说明（2026-12-24）

基于 AZNixl/Oime 的本地定制版，面向小米平板 1（mocha / Android 11 / 1152×1536）与横屏双手输入。
版本：`versionCode 217` / `versionName 1.0.9-tablet3`（debug 签名，产出 `armeabi-v7a` 与 `arm64-v8a` 两个 APK）。

## 本分支改动

### 1. 平板九宫格布局 `tablet9`（横竖屏通用）
参考「左数字九宫格 + 右字母九宫格」分体式平板键盘：
- 最左窄符号列：`¹ / 。 / ？ / ⌫`
- 左 4×4 数字区：`1 2 3 +`／`4 5 6 −`／`7 8 9 ×`／`符 0 . /`（直接上屏，不吃拼音）
- 中间大空隙（分体式双手握持）
- 右 3×3 字母九宫格：`@ ABC DEF`／`GHI JKL MNO`／`PQRS TUV WXYZ`
- 右底行：`空格` / `中英` / `⏎(搜索)`（蓝色高亮）
- 键间加 0.07 宽度 spacer + 行距 +6dp，按键稀疏、间距均匀

主菜单路径：○ → 主键盘 → 平板九宫格。

### 2. 顶栏重排与手势
- ○ 圆环移到最左，收起键盘键固定在最右
- 表情 / 剪贴板 / 符号 / 数字等工具图标：点一下打开、再点一下关闭
- 工具栏左右滑动 = 移动光标（18dp/步，与 ○ 圆环拉力同阈值）
- 26 键主键盘键高从 54dp 提升到 64dp（横屏 52dp 上限），键区面积更大

### 3. 翻译（仅翻译，其余 AI 仍关闭）
- `AiManager.F_TRANSLATE` 默认开启；润色 / 续写 / 对话 / 指令仍关闭
- 顶栏恢复 ✦「翻译」工具，复用语音提供商配置（小米 MiMo `mimo-v2.6-flash`）
- 实测：`你好` → `Hello` 上屏

### 4. HTTP 文件传输（○ 菜单 → 文件传输）
- 零第三方依赖 `ServerSocket` 小服务，端口 8899，随传输页开关启停
- 局域网浏览器打开 `http://<平板IP>:8899` 上传/下载文件
- 保存目录：`/sdcard/Download/Oime传输`；实测 GET 200 + multipart 上传成功

### 5. 打赏（○ 菜单 → 打赏）
- 显示收款码图片；把图片命名为 `oime_donate.png`（或 .jpg / OimeDonate.png）放到 `/sdcard/Download/` 即可显示

### 6. 其它
- 图标新增 `transfer` / `donate` / `collapse`
- `Key.bigText` 字段：允许功能键使用主字号与主键底色（平板数字键用）

## 已知限制
- 九宫格字母键目前直接输出数字（2–9），因为设备仅部署了 26 键拼音 `pinyin_simp` 方案；要真正用 T9 打中文，需另装 T9 拼音 Rime 方案（如 rime-ice-t9-phone，依赖 librime-lua 与大词库）或实现 T9 映射引擎。26 键拼音中文输入正常。
- 翻译模式进入时若输入框已有文本，会把已有文本带入 AI 编辑条，上屏译文时可能重复原文本。

## 构建与装机
```
gradle.bat assembleDebug --no-daemon --console=plain
adb -s <设备>:5555 install -r app/build/outputs/apk/debug/app-armeabi-v7a-debug.apk
adb -s <设备>:5555 shell ime enable/set com.oime.input/com.azime.input.ime.AZimeService
```
