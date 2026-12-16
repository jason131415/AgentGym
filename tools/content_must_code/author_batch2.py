def row(id,before,code,after):
    return dict(id=id,kind='pseudo',language='text',before=before,code=code,after=after)
def rows():
    return [
    row('ha.ch02.s04.kp03','将预训练知识与运行时订单观测分开的伪代码。输入是延误问题、订单标识和只读授权，输出为带观测依据的解释或缺字段状态。模型只提出计划，控制层决定能否调用；下列操作均为教学抽象，没有使用真实模型或订单服务。',
'''if order_id is missing: return ask_order_id
proposal = model_proposes_read_plan(question, pretrained_weights)
if proposal writes_data: return outside_read_only_scope
if invalid_arguments(proposal) or not authorized(proposal): return blocked
observation = read_order_and_shipping(proposal.arguments)
if observation unavailable: return unknown_delivery_reason
answer = explain_from_observation(observation, question)
if unsupported_claim(answer, observation): return needs_verification
return {answer, observation_id, observed_at}''',
    'pretrained_weights在这轮查询中保持不变，运行时加入的是问题与观测。假设物流记录显示尚未出库，解释只能定位到这一状态；没有仓库原因记录时，不能推断员工失误。读权限检查先于调用，观测缺失时止步，体现参数知识提供推理能力而非最新订单事实。'),
    row('ha.ch03.s03.kp02','用主张与证据逐项匹配控制幻觉。输入包含用户通知和检索候选，输出区分原文误读、外部事实缺证与来源冲突。伪代码中的支持关系需要人工或独立规则检查，不能把同一模型的肯定判断当证明。',
'''claims = extract_candidate_claims(draft)
for claim in claims:
    if claim refers_to_user_input:
        support = locate_in_original_input(claim)
    else:
        support = retrieve_current_authorized_source(claim)
    if support is absent: mark(claim, "unknown")
    elif contradicts(claim, support): mark(claim, "revise")
    elif current_sources_conflict(support): mark(claim, "review")
    else: bind(claim, support.locator, support.version)
return supported_claims_and_explicit_unknowns''',
    '原通知写周五而草稿写周四时，应回到原文改草稿，不必搜索另一个日期。原输入没有日期时，转为外部核验；检索为空就保留未知。引用是否存在与是否支持日期是两道检查。此处只给校验契约，没有运行检索或声称所有幻觉可被检测。'),
    row('ha.ch05.s02.kp01','把每日简报的采集、筛选、编辑写成模块交接契约。输入是指定日期与授权来源列表，输出是一份每条都有时间与出处的简报。这里解释模块化设计，不声明Coze当前界面、字段或API能力。',
'''raw = collect_records(date, allowed_sources)
required_fields = {source_id, url, published_at, title, excerpt}
if any_record_missing(raw, required_fields): quarantine_incomplete_records
current = keep_records_in_date_window(raw, timezone)
events = merge_reposts_with_original_source_links(current)
draft = edit_brief(events, requested_scope)
if any_claim_lacks_support(draft, events): return needs_review
return {draft, actual_event_count, coverage_window, source_links}
empty_input: return no_verified_events_without_inventing_headlines''',
    '筛选层输出的是事件及原始记录关联，编辑层不能把转载数当事件数。五条原始记录经去旧、合并后只剩两件事，actual_event_count就写2；不为凑头条补造内容。某模块失败应交付缺失原因和已有可用记录，不能让后继润色掩盖来源字段缺失。'),
    row('ha.ch05.s03.kp02','将RAG索引、工作流和部署环境独立锁定的伪代码。输入为候选版本组合与固定查询样本，输出为可复核的发布组合或阻塞项。这是Dify案例的设计推演，没有调用产品接口或执行发布。',
'''candidate = {workflow_version, index_version, model_config, environment_id}
if any_version_unresolved(candidate): return blocked_identity
if access_policy_changes_without_decision(candidate): return needs_review
baseline = answer_with_pinned_versions(old_combination, fixed_queries)
probe_index = answer_with_pinned_versions(old_flow_new_index, fixed_queries)
probe_flow = answer_with_pinned_versions(new_flow_same_index, fixed_queries)
if stale_policy_citation(probe_index): inspect_index_publication
if same_index_changes_wrongly(probe_flow): inspect_workflow
publish_only_verified_combination(candidate)
rollback: restore_affected_version_and_recheck_storage_connection''',
    '固定查询与单变量替换让旧退货期限的原因可定位。环境迁移后还需确认连接到哪个存储，部署成功不证明索引已更新。回滚只针对有证据的失效层，保持有效的新制度和授权边界；无法隔离原因时先保留候选与回执，不把整个系统回退当修复证明。'),
    row('ha.ch05.s04.kp01','把知识问答中准备、召回和生成失败分开。输入为手册快照、查询与访问范围，输出为带条件的回答或定位到具体阶段的失败。以下是平台无关伪代码，没有实际执行FastGPT。',
'''chunks = split_with_exception_conditions(document_snapshot)
index = prepare_candidate_index(chunks, snapshot_version)
if not validated(index): return preparation_failed
hits = retrieve(query, index_version, access_scope)
if hits is empty: return retrieval_missing
if not contains_applicable_conditions(hits): return incomplete_evidence
draft = generate_from_only(hits, query)
if draft_omits_required_conditions(draft, hits): return generation_invalid
return {draft, source_spans, index_version}''',
    '退货的七日与未激活条件必须在召回证据中可取得。若片段已完整而回答只说“可以退”，应修生成与校验，不重建已正确的索引。若召回本身丢了条件，则先查分块及关联上下文。空召回与不完整证据都不能通过更自信的Prompt变成正确答案。'),
    row('ha.ch05.s04.kp02','给维修知识助手定义路由与动作边界。输入为用户意图、保修证据和当前库存，输出为说明、澄清项或待授权预约草稿。每个结果都携带缺字段信息；下面是抽象Flow契约，并非已验证产品节点名称。',
'''intent = classify_request(message)
if intent is uncertain: return clarification_questions
policy = read_warranty_rules(product_version)
stock = read_current_stock(part_id)
if policy missing or stock unknown: return needs_evidence
eligibility = evaluate_policy_with_customer_facts(policy)
if customer_facts_missing: return ask_required_fields
draft = {eligibility, stock.observed_at, proposed_booking, evidence_ids}
if not booking_authorized(draft): return explanation_and_draft
receipt = submit_booking_with_stable_request_id(draft)
return booking_result_only_from(receipt)''',
    '有库存与符合保修是独立条件，预约草稿也不等于预约成功。用户只问今天能否换电池时，可先说明和索取保修字段；没有提交授权时不写入工单。已提交但回执丢失需按稳定请求身份查询，不能把模型说“安排好了”当成功。'),
    row('ha.ch06.s01.kp01','把可恢复的框架状态写成数据与恢复契约。输入为任务检查点和工具观测，输出为继续点或需要重取的事实。伪代码中连接与控制组件可以复用，但状态的来源、单位和有效期必须由项目显式提供。',
'''Checkpoint = {task_id, schema_version, goal, completed_steps, observations}
Observation = {tool_name, record_id, quantity, unit, observed_at, expires_at}
if checkpoint.schema_version unsupported: return migration_required
if missing_observation_fields(checkpoint): return reread_inventory
if observation.expired_at_resume: return reread_inventory
if quantity_unit_changed_by_tool_replacement: return contract_mismatch
resume_step = first_step_with_valid_dependencies(checkpoint)
return {resume_step, verified_observations, unresolved_errors}''',
    '模型中断后，数量、单位、记录身份和时效都齐全的库存观测可作为继续计算的输入。只有“库存已查”不能恢复数据，只能重取。工具替换需用同一组样本核产品标识、数量单位和错误状态；这段没有运行框架或工具，说明复用外壳无法自动恢复缺失业务状态。'),
    row('ha.ch06.s02.kp01','把角色对话改成产物与检查回执驱动的控制循环。输入是清洗任务、小样本与角色权限，输出为实际产物或未验证状态。角色函数仅是伪代码，不声明AutoGen SDK能力，也不把发言当执行。',
'''proposal = designer(task, sample_schema)
if no_field_rules(proposal): return ask_rules
artifact = executor(proposal, sample, allowed_operations)
if artifact missing: return not_executed
receipt = check_rows_and_error_records(artifact, original_sample)
review = reviewer(proposal, artifact, receipt)
if review.requests_new_evidence and rounds_left > 0: gather_named_evidence
elif receipt meets_acceptance: return artifact_and_receipt
else: return unresolved_findings
same_claim_without_receipt: stop_repeated_dialogue''',
    '设计者的规则、执行器的文件和检查回执分别证明不同阶段。三轮都说“正常”而没有输出行数，应补回执，不增加同样无工具权限的角色。失败时报告已产出的部分及缺检查；轮次停止不等于任务完成。'),
    row('ha.ch06.s02.kp02','顺序协作与人工介入的交接伪代码。输入为方案版本、端口检查发现和用户待决对象，输出为绑定版本的选择或暂停状态。人的环境选择只解决歧义，不自动授权部署；此处没有调用Team框架。',
'''requirements = collect_constraints(task)
candidate = implement_config(requirements, version)
findings = inspect_ports_and_dependencies(candidate)
if choice_needed(findings):
    decision = ask_owner(options, impacts, candidate.version)
    if decision absent: return waiting_for_choice
    candidate = apply_chosen_environment(candidate, decision)
if candidate.version_changed: recheck_decision_scope(decision, candidate)
validation = validate_candidate(candidate)
if validation fails: return findings_and_candidate
return validated_config_without_deploying''',
    '后继成员只消费当前候选及检查，不能拿旧版决定覆盖新版配置。用户未选环境时暂停依赖步骤；无关资料可以继续准备。选择后从受影响检查恢复，不重问所有已确定条件。只有实际部署另有授权及真实回执时，才可报告部署完成。'),
    row('ha.ch06.s04.kp01','用外部课程依据约束角色扮演协作。输入为题目目标、课程材料和验收规则，输出为有答案依据的题目或未完成草稿。下面是原创伪代码，说明CAMEL式互补角色也需要外部核验，没有运行角色模型。',
'''task = planner(kp_targets, acceptance_rules)
draft = implementer(task, course_facts)
if draft_file missing: return text_draft_only
for question in draft:
    if answer_not_supported(question, course_facts): record_finding(question)
    if question_target_mismatch(question, kp_targets): record_finding(question)
if findings exist and revision_budget > 0: revise_named_findings
if findings remain: return draft_and_unresolved_items
return existing_file_with_coverage_and_answer_receipts''',
    '策划者满意与实施者满意都不能证明文件存在或答案正确。假设两角色都把概念理解错，课程材料核对会留下真实finding；应定向修改并复验，不靠继续互相肯定关闭任务。外部材料不足时保留未知，不能伪造课程依据。'),
    row('ha.ch07.s04.kp01','统一范式外壳需保存不同的策略状态。输入为当前策略、检查点和预算，输出为策略结果或不可恢复原因。以下是抽象状态契约，不对应HelloAgents某版本的方法签名。',
'''Envelope = {task_id, strategy, budget, permission_scope, checkpoint_version}
SimpleState = {evidence, candidate}
ReflectionState = {candidate_version, failing_checks, revisions}
PlanState = {steps, dependencies, completed_receipts}
if checkpoint.strategy != requested_strategy: return explicit_conversion_required
if checkpoint_version unsupported: return blocked_resume
state = restore_strategy_specific_state(Envelope, checkpoint)
result = run_selected_strategy_with_bound(state, budget)
return {status, deliverable, evidence, next_checkpoint}''',
    'Simple、Reflection和Plan共用外壳，恢复依据却不同。把Plan保存成“上一轮回答”会丢步骤依赖；临时改策略也要显式转换，不能直接解释旧状态。成功由产物及验收依据决定，预算耗尽返回未完成部分。没有执行任何框架，契约用于判断初始化统一是否保留业务差异。'),
    row('ha.ch08.s02.kp01','把记忆编码、检索、更新与遗忘串成版本化伪代码。输入为经确认偏好及撤回事件，输出为当前有效记忆。各操作是存储设计抽象，原事件、摘要、索引都要有依赖关联；未实际调用记忆SDK。',
'''event = encode_fact_with_owner_source_and_time(message)
if event is uncertain: store_as_unconfirmed_intent
else: store_confirmed_event(event)
if event supersedes old_preference: invalidate(old_preference)
derived = summaries_and_indexes_depending_on(old_preference)
refresh_or_invalidate(derived)
hits = retrieve_for_owner_topic_and_validity(owner, topic)
if withdrawn_event in hits: return deletion_propagation_failed
return integrate_without_promoting_uncertainty(hits)''',
    '一页改两页时，新记录带来源和时间，并使旧偏好与派生摘要失效。撤回后原表无行但摘要仍可召回，遗忘就未完成，应沿依赖更新后重新检索。历史保留策略与对外可用性需区分；不把模型自动压缩摘要当确定事实。'),
    row('ha.ch08.s03.kp01','固定索引准备与应用阶段的交接。输入为文档快照及查询，输出为明确绑定已发布版本的答案。伪代码中的原子发布表达设计要求，未声称任意RAG产品已实现该能力。',
'''snapshot = pin_document_version(documents)
candidate_index = chunk_embed_and_build(snapshot)
if integrity_or_retrieval_checks_fail(candidate_index): return preparation_failed
publish_index_pointer_atomically(candidate_index.version)
query_version = read_published_pointer_once()
hits = retrieve_at_version(query, query_version, permission_scope)
if any_hit_version_differs(hits, query_version): return mixed_index_error
if hits empty: return needs_evidence
return answer_with_locators(hits, query_version)''',
    '文档上传、索引验证和问答使用是三个状态。准备一半时维持上一份已确认指针，不混新旧片段；查询开始固定版本，生成期间更新也不改变本次证据。若新资料尚未发布，只能报告当前使用的旧版本和更新状态，不称已用最新资料。'),
    row('ha.ch08.s04.kp01','将经验上下文与事实证据分栏的问答伪代码。输入为用户学习历史、本轮问题和资料版本，输出为有来源的机制说明及可更新的学习记录。这里没有运行Memory、RAG或模型。',
'''experience = retrieve_learning_context(user_id, topic)
query = form_query(question, experience.unresolved_concepts)
evidence = retrieve_current_documents(query, document_version, access_scope)
if evidence empty: return ask_material_or_report_missing
context = {learning_preferences: experience, factual_sources: evidence}
draft = explain_with_adapted_depth(context, question)
if fact_supported_only_by_old_memory(draft): return needs_current_source
answer = validate_claims_and_locators(draft, evidence)
store_learning_event(answer, observed_feedback, source_version)
return answer''',
    '记得用户不懂掩码有助于选解释深度，但掩码机制仍需教材依据。上传新版资料后重新检索，旧摘要只能提供查询线索。记录学过不能自动写成已掌握，应保留反馈性质；来源不足时输出缺口，而非把个性化经验升格为事实。')]
