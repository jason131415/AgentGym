# AG-BEG-03 章节作者简报（子代理必读）

你负责为 AgentGym 全课程初学者改造写**一个章节**的作者文件。你写的文件会被主构建器组装进
Schema V1.2 内容包，最终跑在一台 Android 学习应用里。质量要求以已验收的第 1–2 章为基准：
`content-src/beginner-full/ch01.json` 和 `ch02.json`（先完整读一遍，模仿其质量、密度和语气）。

## 工作流（必须按序）

1. 读本简报全部内容。
2. 读 `content-src/beginner-full/ch01.json`（质量基准，注意它的结构和笔法）。
3. 读你要写的章节对应的原课程文件 `content-src/hello-agents/chapters/chNN.json`
   ——它包含该章全部知识点的标题、摘要、正文卡片和**题目（这是必须覆盖的事实来源）**。
4. 写 `content-src/beginner-full/chNN.json`（格式见下）。
5. 自检并迭代直到全绿：
   - `python -c "import json; json.load(open('content-src/beginner-full/chNN.json', encoding='utf-8'))"`
   - `python tools/content_ag3/build_full_pack.py --batch NN`（NN=章号，两位）
   - `python tools/content_ag3/validate_pack.py`
   构建器报的每一条 GATE FAILURE 都要修，直到 build + validate 全绿。
6. 只提交章节 JSON 文件本身，不改任何其他文件。

## 教学原则（每条都是硬要求，构建器会抽查部分）

每个知识点的正文必须体现学习逻辑：**实际场景 → 为什么需要 → 通俗解释 → 标准定义（term 块）→
具体应用 → 易错点（misconceptions）→ 练习反馈（题目）→ 进阶选读（advanced）**。

1. 术语首次出现必须用 `term` 块解释（每个 KP 的 intro 至少 1 个 term 块）。
2. 场景先用初学者熟悉的生活例子，再过渡到 AI 工程案例。
3. 不牺牲技术准确性；原课程的核心事实、限制条件、反例必须保留（题目是事实核对依据）。
4. 写作多样化：不同类型知识点用不同方法（理论重理解、机制重过程、工程实践重可操作）。
   **严禁每课都是同一个模板腔。**
5. 严禁元话语：不得出现“原文指出”“本案例不代表”“教材提醒”“正如原文”“根据原文”等。
   可以自然地引用事实（“这套分类出自经典教材《人工智能：现代方法》”这类是允许的）。
6. 与已写章节呼应时用具体课号（如“第 1 章的四要素”“第 4 章的账本”），不要空喊“前面讲过”。
7. 每个知识点的 KP 序号引用规则：第 N 章第 M 个知识点 = “第 M 课”（章内计数）。

## 作者文件格式（严格遵守 JSON 语法）

```json
{
  "title": "第N章 章名（可微调，保持原意）",
  "summary": "本章导读，2 句以内",
  "sections": {},
  "kps": [
    {
      "origId": "ha.chNN.sMM.kpKK",   // 必须与原课程文件中的知识点 id 完全一致
      "title": "吸引初学者的新标题（保留原意，可加副题）",
      "summary": "一句话导读",
      "difficulty": "foundation|intermediate|advanced",  // 默认沿用原课程该 KP 的难度
      "prerequisites": ["ha.beg.chNN.kMM"],              // 可选；只能引用包内存在的新 id
      "goal": ["…", "…", "…"],                            // ≥2 条，动词开头，可检验
      "intro": [ /* 块数组，见下 */ ],
      "misconceptions": [ {"wrong": "…", "right": "…"} ], // ≥3 组
      "advanced": [ /* 块数组，≥2 块 */ ],
      "selfCheck": ["…", "…", "…"],                       // ≥2 条
      "questions": [ /* 恰好 2 题，见下 */ ]
    }
  ]
}
```

### intro/advanced 块类型（t 字段）

- `{"t": "p", "x": "段落"}` 段落（支持 `**加粗**` 行内标记，两个星号紧贴文字）
- `{"t": "h", "x": "小节标题"}` 卡内小标题（intro 里通常 2–5 个）
- `{"t": "ul", "items": ["…"]}` 无序列表
- `{"t": "ol", "items": ["…"]}` 或 `{"t": "steps", "items": ["…"]}` 有序列表/步骤
- `{"t": "note", "style": "key", "x": "…"}` 关键结论卡（style: key/warn）
- `{"t": "term", "term": "术语", "en": "English 或空串", "x": "定义"}` 术语卡
- `{"t": "table", "headers": ["…"], "rows": [["…"]]}` 表格（**headers 每项都要加引号**）
- `{"t": "code", "language": "text|python|bash", "code": "…"}` 代码块
  **code 内容里的换行必须写成 `\n` 转义**（JSON 字符串不允许裸换行！）

### 题目格式（每个 KP 恰好 2 题）

```json
{
  "no": 1, "type": "single_choice", "difficulty": "easy",
  "stem": "题干（第 1 题入门理解，easy；第 2 题应用迁移，medium 或 hard，场景必须不同于正文）",
  "options": [
    {"id": "a", "text": "正确项", "misconception": ""},          // 正确项 misconception 必须是空串
    {"id": "b", "text": "干扰项", "misconception": "误解分析"}   // 每个错误项必须有误解分析
  ],
  "correct": ["b"],
  "explanation": "完整解析（≥40 字），说明为什么对、别的为什么错"
}
```

硬规则：no==1 必须 difficulty=easy；no==2 必须 medium 或 hard；single_choice 恰好 1 个正确项；
正确项不得带误解分析；每个错误项必须带误解分析（说清它错在哪、对应什么误解）；
题干不得照抄定义；第 2 题必须用**新场景**（不能只是把正文案例换名字）；
全章所有题干不得重复。

## JSON 语法陷阱（主提示词作者踩过的坑，务必避免）

- `"correct": ["b"]` 数组必须闭合；不要写成 `"correct": ["b",` 直接接下一行。
- 不要在 option 对象里塞多余键（如 `"misconception " : ""` 带空格或重复键）。
- 代码块/表格内容中的换行：**必须用 `\n` 转义**，文件里不允许字符串内出现真实换行。
- 表格 headers 的每一项都要双引号包裹。
- 中文引号“”『』直接用没问题；ASCII 双引号 `"` 在字符串内必须转义——**正文一律用中文引号**。

## 长度基准（参照 ch01/ch02）

- intro：14–24 块（约 1300–1900 字），含 2–4 个小标题、1–5 个 term 块、至少 1 个 note。
- misconceptions：3–4 组，每组 wrong 简短、right 说透。
- advanced：2–4 块，衔接后续章节或给工程视角。
- 每题：题干 40–120 字；4 个选项；误解分析 40–120 字；解析 60–150 字。

## 完成定义

build + validate 全绿，且你逐条核对过：原课程该章**每个知识点**都有对应作者条目（origId 一一对应），
原课程题目中的**核心事实**（正确项+解析）都在你的正文或题目中得到覆盖。
