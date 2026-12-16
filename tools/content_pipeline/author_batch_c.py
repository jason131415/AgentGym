"""Author the pinned P4-03C Ch8/Ch9 fragments from reviewed lesson copy.

This script only writes authoring fragments. It never changes the runtime asset.
"""

import json
import sys
from pathlib import Path
from urllib.parse import quote

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/content_pipeline"))
from provenance import _heading_scopes  # noqa: E402

AUTHOR = ROOT / "content-src/hello-agents"
SOURCE = ROOT / "build/source/hello-agents"
COMMIT = "5caceca4e4c9a3d25cd14627881436953f4d6912"
FILES = {
    8: ("docs/chapter8/第八章 记忆与检索.md", "0635cbdb9dd4d6994da06105ea407bf831e1d216"),
    9: ("docs/chapter9/第九章 上下文工程.md", "311817b07ade3e3806a14be573da5414e7c08f98"),
}


def ref(chapter, start, end):
    path, blob = FILES[chapter]
    lines = (SOURCE / path).read_text(encoding="utf-8-sig").splitlines()
    paths = [heading for first, last, heading in _heading_scopes(lines)
             if first <= start and end <= last]
    if not paths:
        raise ValueError(f"No heading scope: Ch{chapter} {start}-{end}")
    heading = max(paths, key=len)
    return {"repository": "jason131415/hello-agents", "path": path,
            "sourceSha": blob, "headingPath": heading,
            "lineStart": start, "lineEnd": end,
            "url": f"https://github.com/jason131415/hello-agents/blob/{COMMIT}/{quote(path)}",
            "attribution": "Based on Hello-Agents by Datawhale contributors",
            "license": "CC BY-NC-SA 4.0"}


def kp(title, summary, detail, consequence, refs, question, options, answer, explanation):
    return dict(title=title, summary=summary, detail=detail, consequence=consequence,
                refs=refs, question=question, options=options, answer=answer,
                explanation=explanation)


CH8 = [
    ("从认知科学到智能体记忆", [
        kp("智能体为什么需要外部记忆", "LLM 调用本身无状态，跨会话的交互经验需要外部记忆保存。",
           "一次请求不会使模型自动记住上次对话；长对话中的早期信息也可能越过上下文窗口。",
           "持久化用户偏好和过往经验，可让后续交互继续利用这些信息。", [(31, 39)],
           "用户重启会话后智能体忘了他的偏好，最直接的原因是什么？",
           ["LLM 调用本身无状态，偏好未被外部保存", "模型会自动跨会话保留全部偏好", "只要增加回答长度就能持久化偏好"], [0],
           "教材把每次模型调用视为独立计算。若偏好没有进入外部记忆，新会话便没有可恢复的状态；延长回答并不会保存它。"),
        kp("记忆与 RAG 的职责边界", "Memory 保存交互状态与经验；RAG 从外部知识库检索依据。",
           "两种工具在教材中独立设计：memory_tool 维护对话信息，rag_tool 检索用户知识库。",
           "检索结果可以写入记忆，协作并不意味着两者承担相同职责。", [(75, 77), (107, 122)],
           "助手既要记住用户偏好又要查阅手册，应如何分工？",
           ["Memory 保存偏好，RAG 检索手册证据", "仅用 Memory 代替手册检索", "仅用 RAG 自动保存每次交互状态"], [0],
           "偏好属于交互中积累的状态，手册属于外部知识。教材让记忆工具和检索工具分别处理两类信息，再在回答时协作。"),
    ]),
    ("记忆系统：让智能体拥有记忆", [
        kp("记忆生命周期", "记忆经历编码、存储、检索、整合与遗忘。",
           "编码把输入变成可存储形式；检索按需取回，整合将短期内容沉淀为长期记忆。",
           "遗忘清理不重要或过时信息，避免把每次交互无限追加为同等价值的长期记忆。", [(294, 303)],
           "系统长期累积大量过时交互，教材中的哪一步负责清理？",
           ["Forgetting", "Encoding", "Retrieval"], [0],
           "遗忘阶段会删除不重要或过时信息。编码负责转换输入，检索负责取回，因此都不能替代清理。"),
        kp("四种记忆类型及适用场景", "Working、Episodic、Semantic 与 Perceptual 按信息性质分工。",
           "Working 保存当前会话临时上下文；Episodic 留存具体交互事件；Semantic 留存抽象概念与规则。",
           "Perceptual 处理图像、音频等多模态信息。选型先看内容性质和生命周期，而非背实现默认值。", [(310, 318)],
           "需要长期保存一条抽象的用户偏好，最适合哪种记忆？",
           ["Semantic", "Working", "Perceptual"], [0],
           "语义记忆面向抽象知识、规则和长期偏好。工作记忆主要服务当前会话，感知记忆处理多模态数据。"),
        kp("MemoryTool 与 MemoryManager 的职责", "MemoryTool 提供统一操作入口，MemoryManager 管理不同记忆模块。",
           "工具入口可添加、检索、更新、遗忘和整合记忆；调用者按动作使用统一接口。",
           "管理器负责底层调度与核心管理逻辑，使接口处理与记忆模块管理分开。", [(365, 394), (632, 636)],
           "新增一种记忆模块时，哪个分工最符合教材？",
           ["MemoryTool 处理统一入口，MemoryManager 调度模块", "让 Agent 直接维护所有模块内部状态", "把检索和遗忘删除以简化接口"], [0],
           "教材把用户接口与底层管理分层。统一入口减少 Agent 的调用复杂度，管理器协调启用的记忆模块。"),
    ]),
    ("RAG系统：知识检索增强", [
        kp("RAG 的两阶段流程", "RAG 先准备可检索知识，再按查询检索并生成回答。",
           "准备阶段提取文档、分块、向量化并存储；应用阶段从问题出发检索相关片段。",
           "检索结果先进入上下文，模型随后生成，答案才有外部知识依据。", [(1091, 1099)],
           "文档尚未建索引就让模型回答资料细节，缺失哪一阶段？",
           ["先提取、分块和向量化，形成可检索知识", "先生成答案再决定要不要检索", "把所有会话写成长期记忆"], [0],
           "教材把数据准备放在应用检索之前。没有可检索文档，生成阶段就拿不到与问题相关的外部依据。"),
        kp("RAG 分层架构与文档处理", "文档处理、分块、嵌入、存储、检索和生成组成可替换的链路。",
           "教材示例将外部文档转换为 Markdown，再按标题结构切分并向量化。",
           "分块保持语义完整性，能帮助检索阶段定位相关片段；具体库与版本只是实现选择。", [(1183, 1199), (1233, 1240), (1293, 1297)],
           "文档切分把同一小节的解释拆散，首先会影响哪个环节？",
           ["检索片段的语义完整性", "模型是否能自动记住用户偏好", "MemoryTool 的遗忘策略"], [0],
           "教材按 Markdown 标题层次切分，以保留段落语义。若相关解释被切碎，后续检索虽有向量也可能只拿到不完整证据。"),
        kp("MQE、HyDE 与扩展检索", "MQE 扩展问题表达；HyDE 用假设答案文本帮助寻找真实文档。",
           "MQE 生成多种相关查询并合并结果，以覆盖不同措辞。",
           "HyDE 先生成假设性答案段落，用更像文档的语义表示检索；假设文本不是最终证据。", [(1523, 1529), (1549, 1553)],
           "用户问法与文档措辞差异很大，MQE 的作用是什么？",
           ["生成多种查询表述以扩大召回", "把假设答案直接当作真实文档", "省略检索直接生成"], [0],
           "MQE 用语义相关但表达不同的查询覆盖更多文档。假设答案用于 HyDE 的检索引导，也不能直接充当真实来源。"),
    ]),
    ("构建智能文档问答助手", [
        kp("文档问答中的 Memory 与 RAG 协作", "RAG 提供文档依据，Memory 保存交互历史与学习经验。",
           "教材案例把文档解析与高级检索接给 RAGTool，把当前任务、学习事件和概念笔记交给 MemoryTool。",
           "检索结果也可沉淀为记忆，但下次问答仍需区分来源证据与历史状态。", [(1660, 1676), (1841, 1865)],
           "问答助手应同时记住学习经历和回答 PDF 问题，哪种组合合适？",
           ["Memory 保存经历，RAG 检索 PDF 证据", "让记忆自动替代所有文档检索", "让 RAG 自动承担跨会话状态保存"], [0],
           "案例分别调用 MemoryTool 记录提问与学习事件，并用 RAGTool 对文档问答。两者共享流程，但输入和职责不同。"),
        kp("有依据问答的完整链路", "用户问题应先经过相关文档检索，再带证据进入生成。",
           "文档处理和索引让资料可检索；提问时 RAG 查询知识库并将相关片段组织为上下文。",
           "LLM 基于这些片段生成回答，必要的提问与学习结果再进入记忆。", [(1091, 1099), (1825, 1865)],
           "检索结果为空时仍声称答案来自文档，违反了什么原则？",
           ["回答应建立在检索到的外部依据之上", "所有问题都必须写入 PerceptualMemory", "生成应先于检索"], [0],
           "RAG 的核心是生成前检索并注入相关资料。没有相关文档片段，就不能把模型自行生成的内容说成文档证据。"),
    ]),
]

CH9 = [
    ("什么是上下文工程", [
        kp("Prompt Engineering 与 Context Engineering", "提示工程组织指令；上下文工程管理推理时可见的整体信息。",
           "整体信息包括系统指令、工具、外部数据和消息历史，也可以汇入记忆与检索结果。",
           "目标是在有限窗口内选择高价值信息，让每次推理看到足够且相关的状态。", [(27, 44)],
           "只改系统提示措辞，却不管理工具结果和历史，遗漏了什么？",
           ["本轮模型可见的完整信息集合", "模型参数的训练过程", "所有文件必须一次性加载"], [0],
           "教材将提示工程聚焦指令写法，而上下文工程还要挑选工具、外部数据及历史等进入窗口的信息。"),
    ]),
    ("为什么上下文工程重要", [
        kp("有限注意力预算与 Context Rot", "更长上下文可能降低信息定位效果，因此要提高信号密度。",
           "教材用 context rot 描述窗口变长时准确回忆下降，把上下文视为有限资源。",
           "筛选高价值内容，比无节制追加材料更符合长期任务的注意力预算。", [(48, 60)],
           "助手读入大量无关日志后难以找出关键错误，应先做什么？",
           ["筛掉低价值内容并提高相关信息密度", "继续无限追加日志", "只调大输出字数"], [0],
           "教材指出上下文增加会消耗注意力预算。无关日志挤占窗口，先筛选高信号片段才能改善定位。"),
        kp("JIT Context 与 Progressive Disclosure", "JIT 维护轻量引用，按需加载；探索结果引导下一步。",
           "文件路径、查询和 URL 可作为引用，智能体运行时再用工具取得具体内容。",
           "渐进式披露让文件名、层级等发现指导后续探索；相对预索引，运行时探索也可能更慢。", [(83, 95)],
           "大型代码库只知道目录和目标模块时，怎样构建 JIT 上下文？",
           ["保留路径引用，按当前问题逐步读取相关文件", "启动时把整个代码库塞进窗口", "禁止根据第一次探索调整下一步"], [0],
           "JIT 先保留轻量引用，再按需调用工具。渐进式披露用每次发现缩小下一次读取范围，避免预加载全部文件。"),
        kp("长时程上下文三类策略", "Compaction 接力上下文，结构化笔记持久状态，子代理分离关注点。",
           "压缩整合保留关键决策并开启新窗口；笔记把任务状态、结论和阻塞留在窗口外。",
           "子代理各自探索并回传凝练结果，适合可并行的复杂研究。", [(98, 121)],
           "跨多天任务需要保留阶段结论与阻塞，首选什么机制？",
           ["结构化笔记持久记录并在后续按需取回", "每轮只依赖当前模型窗口", "把全部工具输出永远留在提示里"], [0],
           "结构化笔记把阶段状态放在上下文外，后续再检索。压缩主要用于窗口接力，子代理主要用于关注点分离。"),
    ]),
    ("在 Hello-Agents 中的实践：ContextBuilder", [
        kp("ContextPacket、ContextConfig 与预算契约", "ContextPacket 统一候选信息，ContextConfig 约束筛选和预算。",
           "候选包携带内容、时间、token 数、相关性和元数据，便于多来源信息进入同一流程。",
           "配置规定可用 token 等边界；超预算时应选择或压缩，而非无限堆叠。", [(147, 216)],
           "要把笔记与检索片段放进同一选择流程，应先统一什么？",
           ["把内容和相关元数据表示为 ContextPacket", "只保留纯文本而丢弃来源类型", "取消 token 预算"], [0],
           "候选信息包让不同来源具有可比较的内容、时间和 token 属性。预算由配置约束，不能靠忽略成本解决。"),
        kp("GSSC 流水线", "Gather、Select、Structure、Compress 依次汇集、选择、组织、兜底压缩。",
           "Gather 从多来源收集候选；Select 在预算下挑选相关内容。",
           "Structure 把选中内容放入稳定区域；Compress 只处理剩余超限情况。", [(129, 145), (217, 223), (312, 314), (450, 499)],
           "候选信息已经汇集，但窗口预算不足，下一步最关键的阶段是什么？",
           ["Select 按价值与预算挑选信息", "跳过选择直接无限追加", "先删除系统指令"], [0],
           "Gather 只负责汇集。Select 才根据相关性、新近性和 token 预算决定进入本轮上下文的内容。"),
        kp("相关性、新近性与 Token Budget", "系统指令优先保留，其他候选按相关性和新近性争取有限预算。",
           "低相关资料会占用窗口且干扰回答；稳定分区可让来源和用途更清楚。",
           "当结构化结果仍超限时再压缩，不能把压缩当作无限扩容。", [(306, 314), (333, 343), (450, 499)],
           "构建上下文时系统指令和大量低相关历史竞争预算，应如何处理？",
           ["保留系统指令并筛选高价值历史", "平均分配 token 给全部历史", "把系统指令删掉保留旧日志"], [0],
           "教材在选择阶段先留系统指令，再对其他包评分并受预算约束。低相关历史不应挤占本轮关键区域。"),
    ]),
    ("NoteTool：结构化笔记", [
        kp("结构化笔记作为持久上下文", "Markdown 正文配合 YAML 元数据，保存可读、可检索的任务状态。",
           "task_state、conclusion、blocker 和 action 等类型记录阶段状态、结论、问题与行动。",
           "纯文本方便人编辑和版本控制，可在跨会话任务中保持连续性。", [(788, 818), (881, 887)],
           "重构任务跨周推进，想保留阻塞和下一步行动，何种记录最合适？",
           ["用 NoteTool 保存结构化 Markdown 笔记", "只依赖当前会话的临时上下文", "把阶段状态放进文档检索索引后不再更新"], [0],
           "NoteTool 专门面向长期项目状态。笔记类型可区分 blocker 与 action，文本格式便于后续修改和回注。"),
        kp("NoteTool 与 ContextBuilder 集成", "先检索相关笔记，转换为 ContextPacket，再交给 ContextBuilder 选择。",
           "NoteTool 负责跨会话保留记录，检索结果可变成候选信息包。",
           "ContextBuilder 根据本轮问题与预算决定哪些笔记进入模型可见上下文。", [(1316, 1328), (1359, 1374)],
           "笔记已保存多年，但本轮只需少数相关记录，哪一层负责筛选？",
           ["ContextBuilder 从笔记候选中选择本轮内容", "NoteTool 把全部笔记强制塞入窗口", "TerminalTool 删除旧笔记"], [0],
           "案例先由 NoteTool 找相关笔记并转换为信息包，再由 ContextBuilder 构建本轮上下文。保存与选择是两个步骤。"),
    ]),
    ("TerminalTool：即时文件系统访问", [
        kp("JIT 文件探索与预索引的差异", "TerminalTool 按需查看代码、日志和文件，提供即时上下文。",
           "预先索引全部文件可能昂贵且过时；运行时探索只读取当前问题需要的片段。",
           "读到的结果还能作为候选信息包进入 ContextBuilder。", [(1585, 1608), (1993, 2027)],
           "日志持续变化，助手需要追踪当前错误，哪种方式贴近教材的 JIT 设计？",
           ["按当前问题即时查看相关日志片段", "只相信很久前的全量索引", "把全部日志一次性塞入提示"], [0],
           "TerminalTool 在任务发生时探索文件系统，可取得当前日志片段。预索引可能过时，全量预加载也会浪费窗口。"),
        kp("命令执行的安全边界", "命令白名单、工作区沙箱、超时和输出限制共同约束工具能力。",
           "白名单限定可调用命令，沙箱限定可访问路径；超时与输出大小限制控制资源消耗。",
           "这些边界让即时探索保持受控，不应为完成任务而关闭。", [(1648, 1670), (1678, 1696), (1698, 1729)],
           "TerminalTool 需读取工作区内文件，同时防止越界，哪种约束必需？",
           ["命令白名单与工作区沙箱", "允许任意命令访问系统全部路径", "关闭超时并保留无限输出"], [0],
           "教材把允许执行什么和能访问哪里分别交给白名单与沙箱。超时及输出限制再避免单次探索耗尽资源。"),
    ]),
    ("长程智能体实战：代码库维护助手", [
        kp("长程任务中的三层上下文组合", "TerminalTool 即时探索，NoteTool 持久记录，ContextBuilder 选择本轮上下文。",
           "代码库过大时只查当前文件；跨天的进度和阻塞写入结构化笔记。",
           "每轮再由 ContextBuilder 筛选相关探索结果与笔记，维持高信号密度。", [(2030, 2047)],
           "维护助手跨天接手新模块，三种工具该怎样协作？",
           ["TerminalTool 探索当前文件，NoteTool 留存进度，ContextBuilder 筛选本轮信息", "每次加载全库并丢弃旧状态", "只做摘要而不再查看当前代码"], [0],
           "教材案例分别用即时探索解决文件体量、笔记解决跨会话状态、上下文构建解决本轮相关性。三层缺一会暴露不同问题。"),
    ]),
]


# (KP indexes, type, stem, options, correct indexes, explanation, scenario)
EXTRA = {
    8: [
        (2, "为什么记忆系统需要整合与遗忘两个动作？",
         ["重要短期信息可沉淀，过时信息可清理", "所有短期信息必须永久保留", "遗忘等同检索"], [0],
         "整合把有价值的短期内容转成长期记忆，遗忘删除低价值或过时信息。两者共同控制长期记忆质量。"),
        (5, "RAG 的应用阶段为什么先检索再生成？",
         ["让相关外部资料成为回答上下文", "让模型自动永久记住文档", "避免建立检索索引"], [0],
         "RAG 用检索结果增强生成。先找资料才能把相关内容交给模型；颠倒顺序会失去外部依据。"),
    ],
    9: [
        (3, "复杂研究可并行探索，哪种长时程策略适用？",
         ["子代理分别探索并回传凝练结果", "把所有搜索输出永久放在主窗口", "仅靠扩大历史消息数量"], [0],
         "子代理用独立上下文分担探索，再把要点送回主代理；这样主窗口集中于综合，而非容纳全部搜索过程。"),
        (5, "GSSC 中 Structure 的主要作用是什么？",
         ["把已选信息放入稳定分区", "收集所有外部数据而不筛选", "替代所有 token 预算"], [0],
         "Structure 把选中的证据和历史组织为清楚的区域，便于理解和调试。收集与预算选择分别属于前面的阶段。"),
    ],
}

TESTS8 = [
    ([0, 1, 8], "scenario", "新会话忘记用户偏好，同时要回答新上传的手册，怎样组合能力？",
     ["保存偏好到 Memory，并由 RAG 检索手册", "只延长系统提示而不保存偏好", "把手册内容当作已有交互记忆"], [0],
     "模型调用不会自动跨会话保留偏好，因此需要外部记忆。手册是外部知识，RAG 应先检索相关片段再提供回答依据。", "用户第二天继续咨询同一产品。"),
    ([0, 2, 3], "scenario", "当前任务临时信息过多且部分已过时，如何处理？",
     ["按类型放入工作或长期记忆，并整合、遗忘", "把所有内容永久放在工作记忆", "只检索而不管理生命周期"], [0],
     "工作记忆服务当前会话，长期事件和规则应进入合适类型。整合保留重要内容，遗忘清理过时内容，才能避免积累噪声。", "助手已连续处理多轮对话。"),
    ([4, 8], "scenario", "文档助手想统一调用添加、检索与遗忘，并对重要短期信息做沉淀，应该怎样设计？",
     ["通过 MemoryTool 入口发起操作，由 MemoryManager 管理模块", "让每个 Agent 直接修改所有记忆后端", "只保留 add 操作并取消整合"], [0],
     "MemoryTool 统一暴露操作，MemoryManager 处理底层模块管理。整合是生命周期的一环，不能靠单纯追加完成。", "团队新增了一种记忆后端。"),
    ([5, 6, 9], "scenario", "扫描资料后答案经常缺少前后文，哪个改动更合适？",
     ["改进文档分块以保持语义，再检索相关片段生成", "先让模型生成，再决定是否处理资料", "把分块质量视为无关因素"], [0],
     "资料准备先于问答，标题和段落结构有助于保留完整语义。若分块破坏解释，检索得到的上下文也会残缺。", "文档问答系统把同一主题拆成不相邻碎片。"),
    ([7, 9], "scenario", "问题与文档用词不同，且回答必须有来源，应怎样处理？",
     ["用 MQE 或 HyDE 改善检索，再用真实文档片段支持生成", "直接把 HyDE 假设文本作为最终来源", "跳过检索并声称答案来自文档"], [0],
     "MQE 扩展问法，HyDE 借假设答案寻找真实文档；两者改善的是检索。真正支撑回答的仍是检索到的资料。", "用户用口语描述专业概念。"),
    ([1, 8], "multiple_choice", "关于文档问答助手中的 Memory 与 RAG，哪些说法正确？",
     ["Memory 可保存用户交互与偏好", "RAG 可从外部知识库取证", "两者职责完全相同", "检索结果可与记忆协作"], [0, 1, 3],
     "交互状态由 Memory 保存，外部文档证据由 RAG 检索，检索结果还可进入记忆。认为两者职责完全相同，会混淆历史状态与知识依据。", None),
    ([3, 4, 8], "multiple_choice", "关于四种记忆和文档助手中的记忆管理，哪些搭配成立？",
     ["Working 保存当前会话临时信息", "Semantic 适合抽象规则", "Perceptual 负责多模态信息", "MemoryManager 只负责界面显示"], [0, 1, 2],
     "前三种搭配对应教材按性质划分的记忆模块。MemoryManager 承担模块协调和核心管理，不能缩减为界面职责。", None),
    ([5, 7, 9], "multiple_choice", "对 RAG 流程和扩展检索，哪些描述正确？",
     ["准备阶段建立可检索知识", "MQE 扩展不同表达的查询", "HyDE 的假设答案必须直接发布", "应用阶段检索先于生成"], [0, 1, 3],
     "数据准备让资料可检索，MQE 改善不同措辞下的召回，应用时先找证据再生成。HyDE 的假设文本只是检索引导，并非可直接发布的证据。", None),
    ([6, 9], "single_choice", "为什么文档处理层的分块会影响有依据的回答？",
     ["检索质量取决于片段是否保留完整语义", "分块能让模型自动保存所有偏好", "分块后无需再检索"], [0],
     "分块决定检索系统能否取到上下文完整的资料。只有相关片段进入生成，回答才能依据文档；分块本身不替代检索。", None),
    ([0, 8], "single_choice", "用户期望助手记住学习历程又能引用课程文档，关键区分是什么？",
     ["历程是交互状态，文档是外部知识依据", "两者都只能放在当前窗口", "文档可自动替代长期记忆"], [0],
     "模型无状态使学习历程需要保存，教材案例又通过 RAG 查询文档。把两种信息混为一谈会失去连续性或来源依据。", None),
]

TESTS9 = [
    ([0, 1], "scenario", "工具输出和历史越来越长，模型遗漏关键约束，优先调整什么？",
     ["审视整个可见信息集合并筛掉低信号内容", "只改一句提示词而不处理其他内容", "继续加入全部旧日志"], [0],
     "上下文工程管理的不仅是提示语，还包括工具和历史。教材指出长窗口可能出现 context rot，因此应提高相关信息密度。", "一个长期运行的助手持续追加日志。"),
    ([2, 9], "scenario", "代码库经常变化，助手只需当前模块信息，怎样获取上下文？",
     ["保留路径引用并用 TerminalTool 按需探索", "每轮加载全部旧索引和文件", "禁止根据发现改变搜索方向"], [0],
     "JIT 保留轻量引用，运行时再取具体内容。TerminalTool 可查看当前文件，渐进探索也减少陈旧索引占据窗口。", "仓库文件每天更新。"),
    ([3, 7], "scenario", "多天重构任务需要持续记录结论和阻塞，哪种组合最贴切？",
     ["结构化笔记在窗口外保存状态，后续按需回取", "只保留一次性聊天历史", "把全部历史永久塞入当前窗口"], [0],
     "结构化笔记把阶段状态持久化，NoteTool 的笔记类型可标记结论和阻塞。仅靠当前窗口无法跨多次重置稳定保留它们。", "团队分阶段修复代码。"),
    ([4, 8], "scenario", "保存了很多笔记但本轮预算有限，如何让它们进入模型？",
     ["转成 ContextPacket，再由 ContextBuilder 选择", "强制把全部笔记拼接进提示", "取消 token 预算"], [0],
     "NoteTool 检索记录后转成候选信息包；ContextBuilder 按本轮问题和预算选择。保存笔记不意味着每条都要进入窗口。", "项目助手有大量历史笔记。"),
    ([6, 10, 11], "scenario", "维护助手要读取当前文件、保留跨天阻塞并控制本轮信息量，怎样分工？",
     ["TerminalTool 即时探索、NoteTool 记录、ContextBuilder 筛选", "关闭安全限制后全量读取系统文件", "仅用一次压缩替代文件探索与笔记"], [0],
     "教材案例把即时文件探索、长期状态记录和本轮上下文选择分开。安全限制仍需保留，压缩也无法替代新证据获取。", "重构任务进入下一阶段。"),
    ([1, 5], "multiple_choice", "关于注意力预算和 GSSC，哪些做法正确？",
     ["Gather 汇集候选信息", "Select 按预算选高价值内容", "Structure 组织稳定区域", "Compress 能无限增加窗口容量"], [0, 1, 2],
     "Gather、Select 和 Structure 分别解决汇集、筛选与组织问题。Compress 只对超限内容兜底处理，不能消除窗口约束。", None),
    ([2, 3, 11], "multiple_choice", "长时程任务中，哪些策略有教材依据？",
     ["JIT 可按引用加载所需文件", "结构化笔记能保存阶段状态", "子代理可分离探索关注点", "预加载全部信息必然最优"], [0, 1, 2],
     "JIT 控制本轮读取范围，笔记保留阶段状态，子代理分担探索。教材也指出运行时探索有成本，因此不存在全量预加载必然最优的结论。", None),
    ([7, 10], "multiple_choice", "关于 NoteTool 与 TerminalTool，哪些陈述成立？",
     ["笔记可记录 blocker 和 action", "文件探索必须受工作区沙箱限制", "命令执行应有超时与输出限制", "为探索效率可关闭白名单"], [0, 1, 2],
     "NoteTool 保存结构化任务状态；TerminalTool 通过沙箱、超时和输出限制控制访问与资源。关闭白名单会越过教材要求的能力边界。", None),
    ([0, 4], "single_choice", "把不同来源的数据统一纳入上下文选择，应使用什么表示？",
     ["ContextPacket 作为候选信息单元", "只改 Prompt 的标点", "把各来源直接写入模型权重"], [0],
     "上下文工程要管理整体信息，ContextPacket 用统一字段承载候选资料，使多来源内容可以进入同一选择流程。", None),
    ([5, 11], "single_choice", "代码库维护助手已经收集候选信息，本轮只能容纳一部分，关键步骤是什么？",
     ["Select 按任务相关性和预算决定保留内容", "把所有内容无条件加入窗口", "直接跳过结构化和来源区分"], [0],
     "案例依赖 ContextBuilder 控制本轮信息质量；GSSC 的 Select 负责在预算下筛选，单纯汇集不会解决窗口限制。", None),
]


def make_question(chapter, identifier, kids, kind, stem, options, correct, explanation, refs, scenario=None):
    result = {"id": identifier, "knowledgePointIds": kids, "type": kind,
              "difficulty": "medium", "stem": stem,
              "options": [{"id": chr(97 + i), "text": value} for i, value in enumerate(options)],
              "correctOptionIds": [chr(97 + i) for i in correct],
              "explanation": explanation, "sourceRefs": refs,
              "reviewStatus": "reviewed", "reviewedBy": "AgentGym-P4-03-QA",
              "version": 1, "shuffleOptions": True,
              "estimatedSeconds": 75 if identifier.startswith("ha.qt") else 60}
    if scenario:
        result["scenarioContext"] = scenario
    return result


def produce(chapter, sections, tests):
    chapter_id = f"ha.ch{chapter:02d}"
    fragment = {"chapter": {"id": chapter_id,
                            "title": "第八章 记忆与检索" if chapter == 8 else "第九章 上下文工程",
                            "order": chapter,
                            "summary": ("理解智能体记忆、RAG 检索及有依据的文档问答。" if chapter == 8 else
                                        "理解有限上下文的构建、持久笔记、安全文件探索及长程协作。"),
                            "sections": [], "chapterTestQuestionIds": []}, "questions": []}
    kp_ids, kp_refs, kp_section, checkpoint_number = [], [], [], 0
    for sidx, (section_title, records) in enumerate(sections, 1):
        sid = f"{chapter_id}.s{sidx:02d}"
        section = {"id": sid, "title": section_title, "order": sidx, "knowledgePoints": []}
        fragment["chapter"]["sections"].append(section)
        for kidx, entry in enumerate(records, 1):
            kid = f"{sid}.kp{kidx:02d}"
            rid = [ref(chapter, a, b) for a, b in entry["refs"]]
            checkpoint_number += 1
            qid = f"ha.q.ch{chapter:02d}.{checkpoint_number:03d}"
            card = {"id": f"{kid}.card01", "title": entry["title"],
                    "blocks": [{"type": "paragraph", "text": entry["summary"]},
                               {"type": "paragraph", "text": entry["detail"]},
                               {"type": "paragraph", "text": entry["consequence"]}],
                    "checkpointQuestionIds": [qid]}
            section["knowledgePoints"].append({"id": kid, "title": entry["title"],
                "summary": entry["summary"], "estimatedMinutes": 6,
                "difficulty": "intermediate", "prerequisiteIds": kp_ids[-1:] if kp_ids else [],
                "tags": ["hello-agents", f"chapter-{chapter:02d}"],
                "cards": [card], "sourceRefs": rid})
            fragment["questions"].append(make_question(chapter, qid, [kid], "single_choice",
                entry["question"], entry["options"], entry["answer"], entry["explanation"], rid))
            kp_ids.append(kid)
            kp_refs.append(rid)
            kp_section.append(sid)
    for owner, stem, options, correct, explanation in EXTRA[chapter]:
        checkpoint_number += 1
        qid = f"ha.q.ch{chapter:02d}.{checkpoint_number:03d}"
        fragment["questions"].append(make_question(chapter, qid, [kp_ids[owner]],
            "single_choice", stem, options, correct, explanation, kp_refs[owner]))
        for section in fragment["chapter"]["sections"]:
            for point in section["knowledgePoints"]:
                if point["id"] == kp_ids[owner]:
                    point["cards"][0]["checkpointQuestionIds"].append(qid)
    for index, (owners, kind, stem, options, correct, explanation, scenario) in enumerate(tests, 1):
        if len({kp_section[owner] for owner in owners}) < 2:
            raise ValueError(f"Chapter test does not cross sections: Ch{chapter} #{index}")
        qid = f"ha.qt.ch{chapter:02d}.{index:03d}"
        refs = [item for owner in owners for item in kp_refs[owner]]
        fragment["questions"].append(make_question(chapter, qid, [kp_ids[owner] for owner in owners],
            kind, stem, options, correct, explanation, refs, scenario))
        fragment["chapter"]["chapterTestQuestionIds"].append(qid)
    text = json.dumps(fragment, ensure_ascii=False, indent=2) + "\n"
    (AUTHOR / f"chapters/ch{chapter:02d}.json").write_text(text, encoding="utf-8")


if __name__ == "__main__":
    produce(8, CH8, TESTS8)
    produce(9, CH9, TESTS9)
