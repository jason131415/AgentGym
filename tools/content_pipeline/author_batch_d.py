"""Author P4-03D from the pinned Ch10/Ch11 Hello-Agents checkout.

Only Ch10/Ch11 authoring fragments are written. The APK asset is untouched.
"""

import json
import sys
from pathlib import Path
from urllib.parse import quote

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/content_pipeline"))
from provenance import _heading_scopes  # noqa: E402

AUTHOR = ROOT / "content-src/hello-agents/chapters"
SOURCE = ROOT / "build/source/hello-agents"
COMMIT = "5caceca4e4c9a3d25cd14627881436953f4d6912"
FILES = {
    10: ("docs/chapter10/第十章 智能体通信协议.md", "9a398efbd92acdb18f94ad5b940a7636600a5722"),
    11: ("docs/chapter11/第十一章 Agentic-RL.md", "abf9e74acf802fb87316051775422db9ff21568a"),
}


def source_ref(chapter, start, end):
    path, blob = FILES[chapter]
    lines = (SOURCE / path).read_text(encoding="utf-8-sig").splitlines()
    headings = [heading for first, last, heading in _heading_scopes(lines)
                if first <= start and end <= last]
    if not headings:
        raise ValueError(f"No heading covers Ch{chapter}:{start}-{end}")
    return {"repository": "jason131415/hello-agents", "path": path,
            "sourceSha": blob, "headingPath": max(headings, key=len),
            "lineStart": start, "lineEnd": end,
            "url": f"https://github.com/jason131415/hello-agents/blob/{COMMIT}/{quote(path)}",
            "attribution": "Based on Hello-Agents by Datawhale contributors",
            "license": "CC BY-NC-SA 4.0"}


def point(title, summary, detail, application, lines, stem, choices, explanation):
    return title, summary, detail, application, lines, stem, choices, explanation


# Every line range is inside a real heading in the pinned Markdown. Choices put
# the reviewed answer first; the runtime shuffles them for learners.
CH10 = [
    ("智能体通信协议基础", [
        point("为什么 Agent 需要标准化通信协议", "统一接口使工具接入、能力扩展和 Agent 协作更容易。",
              "逐个服务编写适配器会重复处理连接和调用细节；标准通信接口让新能力可以被发现并复用。",
              "需求变化时先判断要连接的是工具还是另一个 Agent，再选通信边界。", (55, 80),
              "团队每增加一种外部服务就要重写适配器，优先解决什么？",
              ["为能力接入建立可发现的标准接口", "把每个服务的调用代码复制给所有 Agent", "要求所有 Agent 只使用内置能力"],
              "标准接口减少逐服务适配的重复工作，并使能力可被发现；复制调用代码会继续放大维护成本。"),
        point("MCP / A2A / ANP 的职责边界", "MCP 连接工具与资源，A2A 支持 Agent 协作，ANP 面向网络发现与连接。",
              "选择取决于通信对象：外部工具、独立 Agent，或动态变化的 Agent 网络。",
              "大规模节点频繁加入退出时，先解决发现与选择，再建立具体协作。", (86, 112),
              "多个独立研究 Agent 动态加入网络，协调者首先找不到可用节点，应处理哪一层？",
              ["ANP 所针对的服务发现与连接", "只增加 MCP 文件读取工具", "只改 Agent 的回答措辞"],
              "问题是动态节点发现，属于网络层目标；MCP 的工具调用和提示措辞均不能列出可用 Agent。"),
        point("HelloAgents 协议分层架构", "协议实现、Tool 封装、Agent 集成依次隔离具体通信细节。",
              "协议层处理连接与实现；Tool 层提供统一入口；上层 Agent 通过工具系统使用能力。",
              "新增协议时优先保持统一 Tool 边界，减少 Agent 对底层实现的耦合。", (136, 151),
              "替换底层协议实现时希望上层 Agent 少改代码，应稳定哪一层？",
              ["统一的 Tool 封装接口", "把协议细节直接写进每个 Agent", "取消协议实现层"],
              "Tool 层把不同协议转为一致调用入口；让 Agent 直接依赖协议细节会使替换成本上升。"),
    ]),
    ("MCP 协议实战", [
        point("MCP Host / Client / Server 职责", "Host 管理用户对话，Client 通信，Server 执行具体能力。",
              "Host 接收问题并驱动模型；需要外部信息时 Client 连接 Server 并收取结果。",
              "排查调用链时应先定位是对话编排、协议通信还是服务实现失效。", (233, 254),
              "用户界面正常、模型已选工具，但外部服务连接失败，应首先检查哪个角色？",
              ["负责连接与请求响应的 MCP Client", "负责显示对话的 Host", "负责生成用户问题的 Server"],
              "Client 负责与 Server 建立连接并传递请求；Host 管理对话，Server 实现被调用的能力。"),
        point("Tools / Resources / Prompts 能力边界", "Tools 执行操作，Resources 提供数据，Prompts 提供可复用模板。",
              "三类能力分别对应主动执行、被动读取和指导性上下文。",
              "要修改数据应选 Tool；只读取资料应看 Resource；复用任务指引应看 Prompt。", (256, 265),
              "系统要读取一份参考文档并提供统一的审阅提示模板，应组合什么？",
              ["Resource 提供文档，Prompt 提供模板", "只用 Tool 代替所有数据和模板", "让 Prompt 直接执行文件修改"],
              "Resource 承载可读取数据，Prompt 承载可复用指引；执行操作才属于 Tool 的主要职责。"),
        point("MCP 连接、发现与 Agent 工具集成", "Client 连接 Server 后发现描述，Agent 据此选择并调用工具。",
              "工具描述进入模型可见上下文；模型选择工具，Client 执行，再把结果送回推理。",
              "没有能力发现，Agent 不能可靠知道新 Server 暴露了什么操作。", (276, 293),
              "新 Server 已连接，但 Agent 不知道可调用什么，缺少哪一步？",
              ["发现工具描述并交给 Agent 选择", "直接让 Agent 猜工具名称", "先把返回结果当作工具定义"],
              "Client 先获取工具名称、说明和参数，模型才能结合任务选择；猜名称绕过了能力发现。"),
    ]),
    ("A2A 协议实战", [
        point("A2A 的 Agent-to-Agent 协作模型", "Agent 可以提供或消费能力，通过任务协作交换结果。",
              "A2A 面向独立 Agent 的委托、进度和结果；MCP 面向外部工具调用。",
              "需要对方持续处理任务并返回工件时，应按 Agent 协作建模。", (1110, 1137),
              "写作 Agent 要委托研究 Agent 搜集资料并跟踪任务，哪种接口边界更合适？",
              ["A2A 的 Agent 任务协作", "把研究 Agent 仅当静态 Resource", "只给写作 Agent 加一个计算 Tool"],
              "研究 Agent 是能接任务并返回成果的独立协作者；Resource 只是数据，计算 Tool 不承担任务协商。"),
        point("多 Agent 协作与协调", "专业 Agent 分工，协调者按能力委托并整合各方结果。",
              "研究、撰写和编辑等角色可各自提供技能，协调者组织任务与结果交接。",
              "若工作需要独立推理和多轮反馈，Agent 服务比普通单次 Tool 更贴合。", (1297, 1375),
              "协调者需要研究员持续检索并汇报阶段成果，为什么应调用 Agent 服务？",
              ["它能承接任务并返回持续协作结果", "普通静态数据资源会自主研究", "只要有 URL 就自动完成分工"],
              "独立 Agent 可提供技能并处理委托；静态资源不会自主执行研究，地址本身也不是协作机制。"),
    ]),
    ("ANP 协议实战", [
        point("服务注册、发现与动态连接", "动态网络先注册能力，再发现、选择并连接可用服务。",
              "节点随时加入或退出时，预先写死所有连接关系难以维护。",
              "ANP 在教材中是概念性、早期方案，应学习网络发现目标而非固定实现字段。", (1661, 1695),
              "大量 Agent 节点频繁上下线，为什么不能只维护一张人工连接表？",
              ["节点变化要求动态注册和发现", "人工表会自动反映所有状态", "工具描述可以替代节点发现"],
              "动态注册与发现让调用方找到当前可用节点；静态表会随上下线失效，工具描述也不等于网络发现。"),
        point("网络级调度与服务选择", "同类服务存在多个节点时，应结合能力匹配与当前负载选择。",
              "网络发现提供候选，选择步骤再考虑是否满足任务和可用条件。",
              "教材实例是说明性实现，不能把一种调度算法误写成永久协议标准。", ((1663, 1669), (1763, 1815)),
              "发现两个同能力 Agent，但其中一个负载很高，下一步该如何判断？",
              ["在能力匹配基础上考虑可用性与负载", "永远固定选择第一个注册者", "把示例算法当作协议唯一规定"],
              "发现只提供候选，服务选择还要考虑任务匹配和运行条件；教材示例并未规定永久唯一算法。"),
    ]),
    ("构建自定义 MCP Server", [
        point("MCP Server 的职责", "Server 定义并暴露能力，由 Client 发现和调用。",
              "服务端说明工具操作与参数，执行实际逻辑并返回结果；Agent 保留选择与推理职责。",
              "把业务操作封装在 Server，可让不同 Host 和 Agent 共用同一能力。", (1889, 1940),
              "多个 Agent 要共用新数据查询能力，Server 应负责什么？",
              ["定义并执行查询工具，暴露可发现接口", "替所有 Agent 决定最终推理结论", "只显示用户聊天界面"],
              "Server 暴露工具及参数并执行查询；工具选择和答案推理仍在 Agent 一侧，界面属于 Host。"),
        point("自定义服务的发布与接入链路", "实现服务、暴露工具、运行后由 Client 连接，再供 Agent 使用。",
              "部署让 Server 可连接；Client 发现能力后，Agent 才能依据描述调用它。",
              "只写实现代码而未运行和连接，不会让 Agent 自动获得新能力。", ((1889, 1900), (2130, 2143)),
              "团队写好了自定义 Server，但 Agent 仍看不到工具，下一步应补齐什么？",
              ["运行服务、连接 Client 并发现工具", "让 Agent 猜测服务内部函数", "只修改学习卡片标题"],
              "实现只是链路起点；服务需可运行并被 Client 发现，Agent 才能获得可调用描述。"),
    ]),
]

CH11 = [
    ("从 LLM 训练到 Agentic RL", [
        point("Agentic RL 的基本问题模型", "Agent 在环境状态中选择行动，环境反馈奖励，形成多步交互。",
              "LLM Agent 的行动可包含思考、回答或工具调用；后续状态由任务环境反馈决定。",
              "训练目标是改善连续决策效果，而非只模仿单条答案。", (9, 31),
              "助手连续调用工具完成任务，环境反馈每步结果，这最像什么训练问题？",
              ["Agent 根据状态行动并从反馈学习", "只背诵一次标准答案", "只统计模型参数量"],
              "多步任务含状态、行动和反馈；单条示范与参数规模都不能描述交互中的决策闭环。"),
        point("SFT 与强化学习的训练职责差异", "SFT 学示范，RL 按奖励探索并优化策略。",
              "示范提供合理起点；强化学习通过环境评价区分行为优劣。",
              "仅有模仿数据，不能证明 Agent 已学会根据任务反馈自主改进。", (34, 82),
              "模型能复现示范，却在新任务中不会根据结果调整，缺少什么？",
              ["利用奖励反馈探索和优化策略", "继续只复制同一示范", "把训练 loss 当作唯一任务评价"],
              "SFT 主要学习示范分布；RL 才把任务奖励用于行为优化，单看模仿损失无法证明改进。"),
        point("Agentic RL 训练闭环", "任务驱动行动，环境评价产生奖励，策略更新后重新评估。",
              "Agent 与环境反复交互；奖励为更新提供方向，任务评估检验是否真的改善。",
              "奖励上升仍需检查真实任务效果，防止优化错目标。", (83, 148),
              "训练奖励上升但真实任务表现下降，应怎样处理？",
              ["检查奖励与任务目标是否一致并重新评估", "直接宣布模型更好", "只增加训练轮次"],
              "奖励只是优化信号；若与任务目标不一致，策略可能获得高分却完成得更差。"),
    ]),
    ("数据集与奖励函数", [
        point("SFT 数据与 RL 数据的职责区别", "SFT 数据给高质量示范，RL 数据给任务与可评价的结果。",
              "同一题目可在示范学习和奖励驱动训练中采用不同组织方式。",
              "准备数据时先确定训练阶段和评价方式，不依赖案例数据集的临时字段。", (246, 287),
              "已有题目和标准答案，SFT 阶段最需要补充什么？",
              ["可供模仿的高质量解题示范", "只保留奖励函数名而去掉示范", "把评估集直接视作已训练模型"],
              "SFT 借示范学习行为；RL 可用任务和结果计算奖励，评估集则用于检验效果。"),
        point("Reward Design", "正确性、长度和步骤等目标要权衡，奖励写错会诱导错误行为。",
              "仅鼓励简短可能牺牲正确性；多目标奖励应反映真实任务的优先次序。",
              "设计奖励后还要检验模型是否钻规则空子。", (344, 385),
              "奖励只惩罚长答案，不检查正确性，最可能出现什么？",
              ["模型变得简短但可能答错", "正确率必然提升", "训练自动停止优化长度"],
              "策略会优化被奖励的长度目标；没有正确性约束时，短而错误的回答也可能得高分。"),
    ]),
    ("SFT 训练", [
        point("SFT 的目的与 LoRA 思路", "SFT 用优质示范适配任务；LoRA 以少量可训练参数降低微调成本。",
              "预训练并不保证特定任务格式和推理方式；参数高效微调使适配更可行。",
              "LoRA 是训练组织方法，不能代替示范数据质量。", ((840, 844), (924, 944)),
              "预训练模型缺少目标任务格式，资源又有限，应如何起步？",
              ["用高质量示范做 SFT，并考虑 LoRA", "仅扩大回答长度", "先部署再决定是否训练"],
              "SFT 提供任务示范，LoRA 减少需更新的参数；回答长度和部署都不解决适配问题。"),
        point("SFT 训练与评估闭环", "准备数据、训练、任务评估和比较分析缺一不可。",
              "训练 loss 表示拟合进展，任务正确率和推理质量才检验目标能力。",
              "比较训练前后表现，并分析失败样本后再决定下一轮改动。", (1082, 1090),
              "SFT loss 持续下降，团队能否仅据此宣布任务能力改善？",
              ["不能，还需任务评估和训练前后比较", "可以，loss 下降等于正确率提升", "可以，只要训练完成便无需评估"],
              "loss 反映训练目标拟合；教材另用正确率和推理质量评估模型，不能用一个过程指标替代任务效果。"),
    ]),
    ("GRPO 训练", [
        point("从 PPO 到 GRPO 的核心思想", "GRPO 对同一问题的多个候选比较组内奖励，形成相对学习信号。",
              "与依赖价值估计的 PPO 路径相比，教材强调 GRPO 用组内相对表现指导更新。",
              "重点是为什么要比较候选，而非记公式或固定候选数量。", (1149, 1173),
              "同一问题生成多个答案，为什么比较组内奖励？",
              ["用相对优劣指导策略提高较好行为概率", "要求每个候选都得到相同更新", "只为记录候选数量"],
              "相对奖励区分组内较好与较差回答，并据此更新策略；平均对待候选会丢失学习信号。"),
        point("GRPO 训练循环与监控", "生成候选、奖励、组内比较、策略更新并重复；监控需覆盖过程和任务。",
              "Reward、loss 与策略变化用于观察训练，最终任务评价检验外部效果。",
              "某个曲线改善不能单独证明模型已完成目标任务。", (1325, 1337),
              "GRPO reward 提升但最终任务准确率下降，监控结论应是什么？",
              ["联查奖励、策略变化和任务结果，再分析偏差", "只看 reward 宣布成功", "只看 loss 忽略任务结果"],
              "训练曲线描述优化过程，任务指标描述真实效果；两者矛盾时应调查奖励和策略偏移。"),
    ]),
    ("模型评估与分析", [
        point("Agentic RL 评估不能只看单一指标", "正确性、推理质量、效率和不同类别表现要一起看。",
              "训练前后对比应在同类任务上进行，避免总体均值掩盖困难任务退步。",
              "高奖励或低损失都不能替代任务级评价。", (1493, 1531),
              "总体奖励增加，但复杂任务错误更多，应如何判断？",
              ["按任务类别查看正确性、质量与效率", "只报告总体奖励", "直接忽略复杂任务"],
              "多维评估能揭示类别退步；总体奖励可能掩盖复杂任务失败，不能独立代表实际能力。"),
        point("Error Analysis 驱动下一轮训练", "收集失败样本、分类错误、定位原因，再调整数据或奖励。",
              "计算、推理、理解和格式错误的成因不同，改进动作也不同。",
              "先诊断再决定训练改动，不应默认只调超参数。", ((1644, 1646), (1750, 1759)),
              "模型常理解错题意，下一轮改进应先做什么？",
              ["归类失败样本并检查理解相关数据和奖励", "只提高训练轮次", "把所有错误归为格式问题"],
              "理解错误需要定位题意解析的失败模式；盲目增加轮次或误判类别不会针对原因。"),
    ]),
    ("完整训练流程实战", [
        point("End-to-End Agentic RL Pipeline", "数据、SFT、评估、GRPO、再评估、错误分析和部署连成闭环。",
              "SFT 提供起点，RL 用奖励优化；每阶段评估决定是否进入下一步。",
              "部署前后仍应以真实任务检验训练收益。", ((1750, 1759), (1761, 1767)),
              "团队完成 SFT 后想直接部署，缺少哪些关键阶段？",
              ["先评估，再按目标做 RL、复评和错误分析", "只保存训练日志", "只增加模型名称"],
              "端到端流程先检验 SFT，再进行奖励优化和复评；训练结束不等于可部署的任务效果。"),
        point("超参数与分布式训练的原则", "超参数需实验验证，分布式改变计算组织但仍要保持有效训练配置。",
              "并行规模改变时需关注有效批次及可比较性；参数取值不能照搬单一案例。",
              "选择配置的依据是实验和资源条件，而不是背诵示例数字。", ((2073, 2080), (2407, 2424)),
              "训练从单机扩到分布式后，怎样比较效果才可靠？",
              ["核对有效训练配置并用相同任务评估", "直接照搬示例设备数量", "只看训练速度忽略质量"],
              "并行方式改变计算组织，应核对有效配置和任务结果；速度提升不能自动证明模型质量相同。"),
        point("从训练结果到部署", "处理基础模型与 LoRA 权重，构建推理环境并做任务验证。",
              "训练产物需要导出为可推理的模型；部署环境负责服务推理而非继续训练。",
              "发布后仍要检查实际输入上的正确性和稳定性。", (2438, 2464),
              "训练完成并导出权重后，怎样判断上线准备充分？",
              ["在推理环境运行任务级验证", "只确认权重文件存在", "只复制训练日志"],
              "权重导出解决模型加载，不能证明服务任务正确；部署后的推理行为仍需验证。"),
    ]),
]

# Two additional checkpoints per chapter: (zero-based KP index, stem, choices, explanation).
EXTRA = {
    10: [
        (1, "Agent 既要读取数据库，又要与独立专家 Agent 协作，怎样分层？",
         ["MCP 接数据库能力，A2A 承担 Agent 协作", "只用 ANP 代替全部调用", "让数据库本身承担专家推理"],
         "数据库是外部资源，MCP 处理其接入；专家是独立 Agent，A2A 处理协作。ANP 的发现目标不替代两者。"),
        (5, "MCP 工具结果返回后，为什么还要交回 Agent？",
         ["Agent 需结合结果继续推理并回答", "Server 必须替用户做全部决策", "发现阶段可以取代结果整合"],
         "Server 返回的是操作结果；Agent 还需把结果与任务上下文结合，发现工具不能替代推理。"),
    ],
    11: [
        (4, "准确率与步骤奖励同时使用，为什么要检查权衡？",
         ["模型可能为步骤得分牺牲最终正确性", "奖励项越多就必然越准确", "步骤奖励会自动取消长度影响"],
         "多目标奖励会共同塑造行为；若权重与真实目标不符，模型可能追求步骤形式而忽略正确答案。"),
        (10, "错误分析发现困难任务显著退步，下一步最合适的是？",
         ["定位失败类别并调整相应数据或奖励后复评", "只公布总体均值", "不分析原因直接部署"],
         "分类失败样本才能定位训练缺口；总体均值会遮住退步，部署不会修复已知错误。"),
    ],
}

# (KP indexes, type, stem, options, correct indexes, explanation, scenario)
TESTS10 = [
    ([0, 1, 3], "scenario", "财务 Agent 要查询数据库并交给分析 Agent 研判，怎样分配协议职责？", ["MCP 接入数据库，A2A 委托分析 Agent", "只把两个 Agent 都当静态资源", "只用 ANP 执行数据库查询"], [0], "数据库访问属于工具资源，独立分析 Agent 承接协作任务；网络发现本身不执行查询。", "团队扩展财务研究流程。"),
    ([1, 6, 8], "scenario", "大量专家 Agent 动态上下线，写作 Agent 要找可用专家并委托研究，先做什么？", ["用发现机制找节点，再通过 Agent 协作委托", "把所有节点硬编码在写作 Agent", "只注册一个文件读取工具"], [0], "ANP 的设计目标是动态发现与连接；找到专家后，A2A 才处理独立 Agent 的任务协作。", "专家节点随负载变化。"),
    ([2, 3, 10], "scenario", "团队新增统一查询服务，希望多个 Agent 使用而不依赖内部实现，怎样设计？", ["Server 暴露工具，Client 连接，Tool 层统一入口", "把服务内部函数复制进每个 Agent", "让 Host 执行全部数据库逻辑"], [0], "Server 提供能力、Client 通信、Tool 封装稳定上层入口；复制实现会破坏分层。", "新服务供多个业务 Agent 共用。"),
    ([4, 5, 11], "scenario", "自定义服务已运行，Agent 要读取资料并复用审阅模板，下一步是什么？", ["Client 发现 Resource 与 Prompt，再交给 Agent 使用", "让 Agent 猜测服务接口", "只改服务部署名称"], [0], "资料与模板分别对应 Resource 和 Prompt，Client 发现后 Agent 才能选择；部署名称不提供能力描述。", "审阅服务刚接入。"),
    ([7, 8, 9], "scenario", "多个研究 Agent 能力相同但负载不同，协调者该如何派工？", ["先发现候选，再按能力与负载选择可用 Agent", "始终选第一个注册节点", "把一种示例调度算法视为永久标准"], [0], "网络发现提供候选，选择还要考虑能力和运行条件；教材把 ANP 实现作为概念性实践。", "研究任务有时间限制。"),
    ([0, 1, 6], "multiple_choice", "关于工具接入与 Agent 协作，哪些判断成立？", ["MCP 主要解决外部工具访问", "A2A 支持独立 Agent 的任务协作", "ANP 面向大规模网络发现", "A2A 只用于读取被动资源"], [0, 1, 2], "前三项分别对应工具、协作和网络层；被动资源读取并不是 A2A 的核心职责。", None),
    ([2, 3, 5], "multiple_choice", "关于 MCP 分层和调用链，哪些做法合理？", ["Host 管理对话", "Client 与 Server 通信", "Agent 可依据发现的描述选择工具", "Server 必须替 Agent 决定最终答案"], [0, 1, 2], "Host、Client 和 Agent 各有职责；Server 实现能力并返回结果，不负责替 Agent 综合推理。", None),
    ([4, 10, 11], "multiple_choice", "发布自定义 MCP 能力时，哪些步骤需要完成？", ["Server 定义操作及参数", "运行服务并让 Client 连接", "Agent 获取工具描述后调用", "只编写代码就自动接入所有 Agent"], [0, 1, 2], "实现、运行、连接和发现构成接入链路；只写服务代码并不会自动出现在 Agent 工具列表中。", None),
    ([6, 9], "single_choice", "专家 Agent 需要持续处理任务，网络中又有多个可用节点，最佳组合是什么？", ["先选择可用节点，再用 A2A 协作", "只调用静态文档资源", "让 Agent 猜测节点地址"], [0], "网络级选择解决找谁，A2A 解决如何委托独立 Agent；静态资源和猜地址都无法完成协作。", None),
    ([2, 4, 8], "single_choice", "为何统一 Tool 接口仍不能代替服务发现？", ["统一调用形式与发现可用能力是不同步骤", "Tool 接口能自动保证网络所有节点在线", "发现只影响界面颜色"], [0], "Tool 层降低调用耦合，发现层识别当前可用服务；统一形式本身不提供节点状态。", None),
]

TESTS11 = [
    ([0, 2, 11], "scenario", "Agent 在多步任务中获得环境反馈，团队如何组织训练阶段？", ["用任务交互评价行为，更新策略并复评", "只保存一次示范就宣布完成", "只统计行动次数"], [0], "多步状态和行动需要环境反馈形成奖励，策略更新后还要在任务上验证；示范只是起点。", "客服 Agent 要连续查询和回答。"),
    ([1, 3, 5], "scenario", "团队有示范数据和可评分任务，资源有限，应先如何训练？", ["用示范做 SFT 并可用 LoRA，再用可评价任务优化", "先把评估集当训练结果", "只调大模型输出长度"], [0], "SFT 学示范，LoRA 降低适配成本；可评价任务支持后续 RL，输出长度不承担这些职责。", "模型需适配专门任务。"),
    ([4, 7, 8], "scenario", "奖励偏好短答案，GRPO 组内较短回答得分高但经常答错，怎么办？", ["修正奖励的正确性目标并检查任务效果", "只要组内相对分高就保留", "继续缩短答案而不评估"], [0], "GRPO 会强化相对高奖励行为；奖励若漏掉正确性，组内优势也可能推动错误目标。", "训练曲线看似改善。"),
    ([6, 9, 10], "scenario", "SFT loss 下降，但复杂任务质量变差，下一步是什么？", ["分任务评估并分类失败样本", "只报告 loss", "不检查错误直接部署"], [0], "训练拟合和任务效果不同；多维评估与错误分析才能定位困难任务的退步原因。", "团队准备进入 RL 阶段。"),
    ([8, 9, 12], "scenario", "分布式 GRPO reward 上升而真实正确率下降，如何判断实验？", ["核对有效训练配置、策略变化与任务指标", "只用 reward 宣布成功", "把设备规模当成正确性证据"], [0], "分布式改变训练组织，reward 仍是代理信号；需对照策略变化和真实任务评价。", "训练从单机迁移到集群。"),
    ([0, 1, 3], "multiple_choice", "关于 SFT 与 Agentic RL，哪些说法成立？", ["SFT 学习高质量示范", "RL 根据奖励优化行为", "环境反馈可用于多步决策改进", "模仿损失下降等于任务成功"], [0, 1, 2], "前三项分别说明示范、奖励和环境交互；模仿损失不能替代独立任务评估。", None),
    ([3, 4, 7], "multiple_choice", "关于数据、奖励和 GRPO，哪些设计合理？", ["SFT 数据提供示范", "奖励应反映目标正确性", "GRPO 比较同题候选的相对表现", "奖励只看长度也必然正确"], [0, 1, 2], "示范与奖励承担不同职责，组内比较提供相对信号；仅奖长度可能鼓励短而错误的回答。", None),
    ([8, 10, 11], "multiple_choice", "评估后的下一轮训练，哪些做法有依据？", ["查看 reward 和策略变化", "把错误按原因分类", "针对问题调整数据或奖励并复评", "只要 loss 下降就忽略失败样本"], [0, 1, 2], "监控帮助识别训练变化，错误分类指向改进动作；loss 无法代替失败样本分析。", None),
    ([5, 6, 9], "single_choice", "SFT 结束后准备继续训练，最关键的判断是什么？", ["先用任务评估确认起点和失败模式", "只看训练结束标记", "仅查看 LoRA 文件大小"], [0], "SFT 提供起点，但后续 GRPO 目标应由任务评估和错误分析确定；文件大小不是能力指标。", None),
    ([9, 12, 13], "single_choice", "模型训练完成并导出权重，何时适合发布推理服务？", ["核对训练配置与任务评估，并在推理环境验证", "只确认导出文件存在", "只复用训练环境日志"], [0], "端到端流程在训练后仍要评估和部署验证；权重存在与日志完整都不能证明服务任务正确。", None),
]


def question(identifier, kids, kind, stem, choices, correct, explanation, refs, scenario=None):
    result = {"id": identifier, "knowledgePointIds": kids, "type": kind,
              "difficulty": "medium", "stem": stem,
              "options": [{"id": chr(97 + i), "text": item} for i, item in enumerate(choices)],
              "correctOptionIds": [chr(97 + i) for i in correct],
              "explanation": explanation, "sourceRefs": refs,
              "reviewStatus": "reviewed", "reviewedBy": "AgentGym-P4-03-QA",
              "version": 1, "shuffleOptions": True,
              "estimatedSeconds": 75 if identifier.startswith("ha.qt") else 60}
    if scenario:
        result["scenarioContext"] = scenario
    return result


def produce(chapter, sections, tests):
    cid = f"ha.ch{chapter:02d}"
    fragment = {"chapter": {"id": cid, "title": "第十章 智能体通信协议" if chapter == 10 else "第十一章 Agentic-RL",
                            "order": chapter,
                            "summary": "理解 MCP、A2A 和 ANP 的职责及协作链路。" if chapter == 10 else
                                       "理解 Agentic RL 的数据、奖励、训练、评估与部署闭环。",
                            "sections": [], "chapterTestQuestionIds": []}, "questions": []}
    ids, refs, section_ids = [], [], []
    for si, (title, records) in enumerate(sections, 1):
        sid = f"{cid}.s{si:02d}"
        sec = {"id": sid, "title": title, "order": si, "knowledgePoints": []}
        fragment["chapter"]["sections"].append(sec)
        for ki, (name, summary, detail, application, span, stem, choices, explanation) in enumerate(records, 1):
            kid = f"{sid}.kp{ki:02d}"
            spans = span if isinstance(span[0], tuple) else (span,)
            source = [source_ref(chapter, *part) for part in spans]
            qid = f"ha.q.ch{chapter:02d}.{len(ids) + 1:03d}"
            card = {"id": f"{kid}.card01", "title": name,
                    "blocks": [{"type": "paragraph", "text": value}
                               for value in (summary, detail, application)],
                    "checkpointQuestionIds": [qid]}
            sec["knowledgePoints"].append({"id": kid, "title": name, "summary": summary,
                "estimatedMinutes": 6, "difficulty": "intermediate",
                "prerequisiteIds": ids[-1:] if ids else [],
                "tags": ["hello-agents", f"chapter-{chapter:02d}"],
                "cards": [card], "sourceRefs": source})
            fragment["questions"].append(question(qid, [kid], "single_choice", stem,
                                                   choices, [0], explanation, source))
            ids.append(kid)
            refs.append(source)
            section_ids.append(sid)
    for offset, (owner, stem, choices, explanation) in enumerate(EXTRA[chapter], len(ids) + 1):
        qid = f"ha.q.ch{chapter:02d}.{offset:03d}"
        fragment["questions"].append(question(qid, [ids[owner]], "single_choice",
                                               stem, choices, [0], explanation, refs[owner]))
        for sec in fragment["chapter"]["sections"]:
            for kp in sec["knowledgePoints"]:
                if kp["id"] == ids[owner]:
                    kp["cards"][0]["checkpointQuestionIds"].append(qid)
    for index, (owners, kind, stem, choices, correct, explanation, scenario) in enumerate(tests, 1):
        if len({section_ids[owner] for owner in owners}) < 2:
            raise ValueError(f"chapter test must cross sections: Ch{chapter} #{index}")
        qid = f"ha.qt.ch{chapter:02d}.{index:03d}"
        source = [item for owner in owners for item in refs[owner]]
        fragment["questions"].append(question(qid, [ids[owner] for owner in owners],
                                               kind, stem, choices, correct, explanation, source, scenario))
        fragment["chapter"]["chapterTestQuestionIds"].append(qid)
    (AUTHOR / f"ch{chapter:02d}.json").write_text(
        json.dumps(fragment, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    produce(10, CH10, TESTS10)
    produce(11, CH11, TESTS11)
