2026-12-02 容器取证（S1+S2 后）

环境：aarch64 宿主 + Docker x86_64 (qemu-user) + Xvfb 800x600 + openbox + Mesa llvmpipe，客户端 640x360。
方式：取证副本 /tmp/bqmite-ev 里的 GuiMainMenuEvidenceMixin 第 30 帧调用生产入口 openQuestList()，快照由 EvidenceQuestSnapshotHarness 注入 demo 数据。
观察：面板边框 bbox = (45,45)-(594,314)，等于 panelBounds(45,45,550,270)；文字起点 (51,51) = 面板原点+PADDING；画面其余部分不再被压暗。
证据等级：真实平台单帧渲染（软件 GL）；hotkey 分发与登录同步未在这些帧里验证。
