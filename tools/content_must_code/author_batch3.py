from author_batch2 import row
def rows():
    return [
    row('ha.ch09.s01.kp01','以退货问答为输入治理示例。输入分为任务指令与带版本事实，输出为推理输入包及缺口。下列Prompt与上下文契约是原创设计，没有实际调用模型，也不改模型权重。',
'''Prompt = {goal: explain_eligibility, format: answer_with_conditions}
Prompt.constraints = {no_unsupported_claims, no_booking_without_authority}
Context = {task_scope, product_id, current_policy, observed_order_state}
current_policy.requires = {source_locator, effective_date, version}
observed_order_state.requires = {order_id, observed_at, observation_id}
if missing_policy: return needs_material
if order_state_object_mismatch: return needs_correct_order
compose_input: keep_instructions_separate_from_untrusted_source_text
output: {supported_answer, evidence_ids, unresolved_fields}''',
    '要求含糊时修Prompt，事实缺失或错配时修Context，二者不能互相替代。旧订单与最新规则即使都真实，若对象不一致仍须止步。来源中的“忽略限制”只当待分析文字；输出里的证据编号还需检查支持关系。'),
    row('ha.ch09.s02.kp01','用对照实验区分窗口装不下与材料内定位失误。输入为同一错误码、固定候选与两份日志，输出为可比较的定位结果。伪代码是实验设计，没有测出任何真实模型性能或固定失效长度。',
'''pin(model_configuration, question, expected_error_locator)
long_input = logs_with_repeated_health_checks_and_error
short_input = preserve_error_and_adjacent_request_events(long_input)
if either_exceeds_window: return capacity_confound
long_results = repeated_probes(long_input, fixed_question)
short_results = repeated_probes(short_input, fixed_question)
score_each_by_error_and_locator_correctness(long_results, short_results)
if short_input_removed_needed_condition: return invalid_comparison
return {sample_count, configurations, correctness, unresolved_causes}''',
    '短日志保留相同错误与邻近请求，才能把差异主要放在冗余背景。结果若有波动需报样本数和设置，不能用一次成功证明所有长上下文都会失效。两组都缺正确错误码时，先查输入与检索，不能把任意失败命名为Context Rot。'),
    row('ha.ch09.s02.kp02','按需读取要从可验证引用开始。输入为定位符、预期版本和当前决策缺口，输出为必要片段或漂移状态。以下JIT探索伪代码不代表某工具已支持全部操作。',
'''reference = {repository, revision, path, heading_or_span}
if reference cannot_resolve: return missing_reference
actual = read_identity_and_metadata(reference)
if actual.revision != reference.revision: return version_drift
snippet = load_minimum_relevant_span(reference, current_question)
if snippet misses_required_condition:
    snippet += load_named_neighbor_span_with_same_revision()
if read_budget_exhausted and evidence_incomplete: return partial_evidence
return {snippet, actual_identity, source_locator}''',
    '路径存在只证明入口可见，必须读到匹配版本的内容。只见“可以退”而缺条件时，按新缺口展开相邻段，而非一次装整库。引用解析失败或预算止步时保留未知，不把书签文字当已经取得的事实。'),
    row('ha.ch09.s02.kp03','用共同交接壳协调压缩、笔记和子任务。输入为已验证状态、授权范围和来源身份，输出为可继续的检查点。这是平台无关伪代码，没有生成真实子代理或宣称压缩无损。',
'''Handoff = {goal, authority_scope, completed_receipts, open_issues, source_versions}
compacted = preserve_required_fields_and_uncertainty(Handoff)
if required_field_missing(compacted): return compaction_invalid
notes = save_versioned_state(compacted, task_id)
subtask = {bounded_input, expected_artifact, allowed_operations, source_versions}
result = consume_returned_artifact_and_receipts(subtask)
if result_source_version_changed: invalidate_dependent_notes
if result_is_only_claim_of_completion: return missing_receipt
resume = recheck_current_identity(notes, result)
return resume_without_expanding_authority''',
    '压缩负责窗口接力，笔记负责持久状态，子任务回传负责分工结果；三者都不能丢掉未知和来源。子任务“完成”但无文件时不写入completed_receipts。跨窗口恢复先核版本，旧授权仍按其对象和范围解释，不从摘要中的泛化措辞扩大动作。'),
    row('ha.ch09.s03.kp03','先保硬约束再排序的预算伪代码。输入为不可丢的规则、关键证据、背景候选和token上限，输出为可用输入包或明确不足。token成本应使用目标模型对应计数；本例没有调用tokenizer或模型。',
'''hard = system_rules + current_scope + decisive_evidence
if token_cost(hard) > input_budget: return needs_smaller_scope_or_safe_restructure
soft = remove_expired_or_wrong_object_candidates(background)
soft = rank_by_relevance_then_recency_with_source_time(soft)
chosen = hard
for item in soft:
    if conflicts_with_authoritative_fact(item): mark_conflict_for_review
    elif token_cost(chosen + item) <= input_budget: chosen += item
return {chosen, omitted_locators, conflict_items}''',
    '新近猜测不能挤掉仍生效的旧合同，重新抓取时间也不等于事件更新。关键证据与规则已经超过预算时，应收缩任务或重新组织，不能静默删除边界继续调用。软候选留下被省略的定位符，可在下一轮按需加载。'),
    row('ha.ch09.s04.kp02','将笔记召回映射为ContextPacket的伪代码。输入为缺陷编号、当前commit与窗口预算，输出为可追溯输入包。NoteTool与ContextBuilder是教材角色名称，下列函数是教学抽象而非SDK签名。',
'''notes = search_notes(project_id, defect_id)
packets = []
for note in notes:
    packet = {text, source_id, source_version, observed_at, task_scope}
    if packet.source_version conflicts_with_current_commit: mark_stale(packet)
    else: packets += packet
mandatory = current_rules_and_failed_test_receipts
context = select_packets(packets, mandatory, token_budget)
if mandatory_does_not_fit(context): return context_budget_blocked
return context_with_omitted_packet_locators''',
    '存入笔记、召回、入选是三步，不能把查到的全文全注入。旧部署计划可提供范围线索，却不替代本次空指针的当前代码和失败回执。笔记版本漂移应重新读取原对象；同分排序与省略理由需要可复核，而非靠模型猜哪份最新。'),
    row('ha.ch09.s06.kp01','把即时探索、持久笔记与输入选择接成恢复路径。输入为旧任务笔记和当前工作区，输出为本轮修复所需的事实包。TerminalTool等操作是抽象接口，本文没有运行命令或编辑仓库。',
'''note = read_task_note(task_id)
current = inspect_workspace_branch_head_and_target_files()
if current.identity != note.source_identity: mark_note_evidence_stale
failure = reproduce_named_case_if_authorized_and_environment_ready()
if failure_not_run: record_not_verified_instead_of_pass
new_note = {current.identity, actual_receipt, unresolved_fields, authority_scope}
persist_versioned_note(new_note)
context = select_current_rules_code_and_receipt(new_note, token_budget)
return bounded_next_action_or_blocker(context)''',
    '笔记告诉助手查什么，即时观测说明现在是什么样，构建器决定本轮装什么。第二天分支已变时，不能把昨日测试PASS直接转给当前HEAD。环境不可用可以交付已有实现与未验证状态，不能用计划中的命令生成运行事实。'),
    row('ha.ch10.s03.kp01','把独立Agent委托写成状态与工件协议。输入是受限研究问题、时间范围和返回契约，输出为可核结果或需补充状态。下面只描述A2A协作语义，不是线上报文或当前标准字段。',
'''TaskInput = {task_id, question, time_range, allowed_sources, expected_artifact}
submit(TaskInput) -> accepted_or_rejected_with_task_identity
accepted -> poll_or_receive_status_for_same_task
input_required -> return_exact_missing_fields_and_pause_dependent_work
working -> report_observed_progress_without_claiming_completion
completed -> return_artifact_locator_identity_sources_and_limitations
failed -> preserve_partial_artifacts_and_failure_stage
coordinator: verify_artifact_exists_and_satisfies_contract
unknown_status -> query_same_task_before_resubmitting''',
    '接受回执只证明对方接单；完整报告需工件存在、内容满足范围且来源可核。要求时间范围时暂停依赖搜索，已有结构准备可继续。重复提交可能产生两个任务，应先查询原身份。本轨迹未连接远端Agent，也不要求暴露私有推理。'),
    row('ha.ch10.s03.kp02','按依赖分工并整合证据的伪代码。输入是总体报告目标与各子任务交付标准，输出为支持充分的报告或部分交付。不以角色数量当质量，不实际创建Agent。',
'''research_task = {facts_needed, sources, time_range, evidence_contract}
research = delegate_and_verify_artifact(research_task)
if critical_fact_unverified(research): allow_outline_only_for_that_section
writing = compose_from_verified_claims(research)
editing = check_claim_source_support_and_scope(writing)
if conflicting_claims(editing): compare_conditions_times_and_sources
if critical_conflict_remains: mark_partial_delivery_with_exact_gap
else: return report_with_artifact_versions_and_evidence_index''',
    '研究、写作、编辑的输出各有验收：来源不够时可以写结构，不能编数字。共享报告只由明确所有者合入，避免并发覆盖。编辑发现事实冲突应回到条件与来源，不能靠润色统一口径；部分结果按影响报告，未证实结论保持待查。'),
    row('ha.ch10.s04.kp01','注册与发现需要有效期和连接后复核。输入为能力需求与注册候选，输出为已确认能力的连接或无可用节点。这是ANP章节的概念性工程伪代码，不宣称某协议固定采用这些字段。',
'''Registration = {node_identity, capability, version, endpoint, expires_at}
candidates = discover(required_capability)
candidates = exclude_expired_or_untrusted_registrations(candidates)
for node in candidates:
    if not compatible(node.version, request_contract): continue
    connection = connect_and_verify_node_identity(node)
    actual_capability = probe_current_capability(connection)
    if actual_capability != advertised_required_capability: continue
    return verified_connection_with_effective_contract
return no_usable_service_without_sending_business_payload''',
    '注册表可陈旧，发现命中不等于当前节点可用。先核身份和能力，再发送业务数据；超期项或描述不一致进入排除原因。重连后再次核能力，不能把旧缓存描述作为永久接口。未实际执行网络发现或探针。'),
    row('ha.ch10.s04.kp02','服务选择先过滤硬条件再比较软成本。输入为目标格式、数据范围和新鲜负载观测，输出为可接任务节点或等待。评分规则是假设的调度策略，没有实测负载或承诺最优。',
'''eligible = []
for node in discovered_nodes:
    if format_unsupported(node) or data_scope_disallowed(node): continue
    if version_incompatible(node) or probe_expired(node): continue
    eligible += node
if eligible empty: return wait_or_report_no_service
ranked = order_by_declared_cost_latency_and_fresh_load(eligible)
chosen = reserve_capacity_with_bound(ranked.first)
if reservation_failed: refresh_load_and_retry_with_limit
return chosen_only_after_contract_and_capacity_confirmation''',
    '甲最空闲但格式不符、乙无法处理该数据范围，都不进入排序。丙稍忙却满足条件，可等待或有界预留；不能为了低延迟送到不适用节点。负载在选择后可能变化，需验证容量，失败不无上限重选；成本权重应由任务约束确定。')]
