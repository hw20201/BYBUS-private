# 游戏字体

设置与工具 → 游戏字体，可选择默认更纱黑体、思源黑体、思源宋体，或导入自备 TTF、OTF、TTC 字体（不超过 64 MB，需含常用汉字；TTC 使用首个字面）。切换后完全停止容器中的游戏再启动。此设置不更改启动器自身字体。

设置入口复用原有 ModStore 字体导入、GameFonts 校验与暂存、原生 Unity/TMP 字体注入及缺字回退，不另建字体引擎。独立字体开关不会启用其他 Mod。高级模组页中已分别设置的标题与正文字体仍可读取；在此选择字体会统一两个用途。恢复默认只清除字体选择，不删除字体库或其他 Mod。

## 内置字体与许可

- 默认字体沿用项目已有 runtime/ChineseFont.ttf。
- 思源黑体：Adobe Source Han Sans，fonts/SourceHanSansSC-Regular.otf，SHA-256 f1d8611151880c6c336aabeac4640ef434fa13cbfbf1ffe82d0a71b2a5637256。
- 思源宋体：Adobe Source Han Serif，fonts/SourceHanSerifSC-Regular.otf，SHA-256 78aa7a328fd974df2d688c8a9fd74a33d8334dfa84ab24d9d11efb2ffc464117。

思源字体按 SIL Open Font License 1.1 再分发，原许可随应用保存在 assets/licenses/SourceHanSans-LICENSE.txt、assets/licenses/SourceHanSerif-LICENSE.txt。字体文件未经改名或修改。自定义字体仅在设备本地导入，玩家需确认拥有相应使用权。
