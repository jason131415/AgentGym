from author_batch2 import row
def rows():
    return [
    row('ha.ch13.s01.kp01','从旅行需求到可交付方案的契约伪代码。输入是日期、同行人、预算和偏好，输出为验证后的路线候选或缺信息。信息获取、规划与展示分层，下面没有查询真实天气、酒店或执行预订。',
'''requirements = {dates, travelers, budget, walking_limit, preferences}
if missing_decisive_constraint(requirements): return ask_named_fields
facts = fetch_attractions_weather_hotels_with_dates_and_sources(requirements)
if any_fact_unavailable: mark_unknown_instead_of_favorable_assumption
candidate = plan_from_requirements_and_observed_facts(facts)
checks = verify_time_transport_budget_and_accessibility(candidate)
if checks fail: revise_only_affected_candidate_parts
if critical_unknown_remains: return conditional_plan_with_limits
return editable_candidate_with_checks_without_booking''',
    '老人步行上限未知时应澄清或标保守假设，不能按年轻人的节奏承诺可完成。酒店查询结果只支持当时可见价格或库存，预订需独立动作和回执。方案“好看”不证明预算与交通时间成立，每个验证结果都应回指具体候选版本。'),
    row('ha.ch13.s02.kp02','用自底向上数据契约检查组合行程。输入为稳定位置、费用与活动对象，输出为整体约束通过的计划或冲突路径。以下是模型伪代码，不是Pydantic类或已验证SDK。',
'''Location = {location_id, coordinate_system, coordinates, address}
Cost = {amount, currency, unit, valid_at}
Activity = {activity_id, location_id, duration, time_window, cost}
DayPlan = {date, ordered_activity_ids, transport_intervals}
TripPlan = {days, hotel_id, check_in, check_out, room_count}
validate_object_fields_and_shared_id_consistency()
hotel_nights = count_nights(check_in, check_out)
verify_each_day_order_and_cross_day_transport(TripPlan)
if local_valid_but_global_overlap: return conflicting_activity_paths
return validated_nested_plan_and_explicit_shared_references''',
    '同酒店跨天引用同一ID，费用按晚数与房间数计算，不把日程三天当住宿三晚。每个活动局部时间合法仍可能互相重叠或跨天无法赶到，故最终核组合约束。错误应定位到对象路径，嵌套层数本身不增加正确性。'),
    row('ha.ch13.s03.kp03','把天气、景点与住宿结果写成结构化交接。输入为同一行程版本的各专业工件，输出为Planner可用事实与冲突。伪代码不暴露私有推理，也不把角色自述当观测。',
'''Packet = {task_id, dates, city, source_version, status, facts, unknowns}
packets = collect_verified_artifacts(attraction, weather, hotel)
if packet.task_id_or_dates_mismatch: return stale_handoff
if weather.status == unavailable: record_weather_unknown
else: bind_rain_conditions_to_affected_days(weather)
constraints = derive_outdoor_and_transport_constraints(packets)
if hotel_far_from_route: add_observed_transport_time_cost
planner_input = {requirements, facts, constraints, unresolved_fields}
if dates_change: invalidate_date_dependent_packets_before_replanning
return planner_input_with_source_links''',
    '天气查询失败与无降雨是两种状态；前者不能生成晴天结论。下午大雨要关联具体日期和室外景点，远住宿要带新增交通时间。日期改后部分静态景点说明可复用，天气、价格及库存时效需重核，不把三段摘要直接拼接为当前事实。'),
    row('ha.ch13.s04.kp02','共享连接与请求状态隔离的接口伪代码。输入为带任务范围的城市查询，输出为该范围观测。客户端实例可共享，但城市、日期、授权与缓存键均从请求显式取得，未实际运行地图服务。',
'''shared_client = create_connection_owner()
Request = {task_id, city, dates, permission_scope, data_version}
def query(request):
    key = (request.city, request.dates, request.permission_scope, request.data_version)
    if valid_cache(key): return cache_for_exact_key(key)
    observation = shared_client.read_with_explicit_arguments(request)
    if observation.city != request.city: return object_mismatch
    return store_with_expiry_and_source(key, observation)
fixed_enrichment: perform_deterministic_service_mapping_without_agent_guess
shutdown: owner_releases_connection_after_inflight_requests_finish''',
    '成都请求不能读取青岛缓存；授权范围进入隔离键以防跨用户资料混用，复杂权限还需独立访问检查。固定数据映射放Service层可减少模型推断，但不改变原始事实。关闭共享连接由生命周期所有者处理，单个Agent结束不能中断其他请求。'),
    row('ha.ch13.s05.kp02','用任务身份与单调事件序号合并异步状态。输入是后端回执与当前用户意图，输出为界面状态。下面为状态机伪代码，断线只改变连接信息，没有实际创建任务。',
'''CurrentIntent = {request_id, task_id, last_sequence, backend_status}
on_event(event):
    if event.task_id != CurrentIntent.task_id: ignore_old_intent
    elif event.sequence <= CurrentIntent.last_sequence: ignore_old_event
    else: apply_backend_status_and_advance_sequence(event)
on_disconnect: show_connection_unknown_and_query_same_task_on_reconnect
on_cancel_click: send_cancel_request_and_show_cancel_requested
on_completed_receipt: retain_committed_result_even_if_cancel_requested
success_requires: deliverable_committed_and_receipt_matches_current_task
retry_creation: reuse_request_id_instead_of_starting_duplicate_task''',
    '第一个日期的迟到结果不会覆盖第二个意图。取消请求不是已取消终态；收到已提交completed时，展示结果并说明本次取消未阻止提交。任务状态与连接状态分栏，序号用于拒旧事件，服务端仍需业务幂等保证。'),
    dict(id='ha.ch13.s06.kp01',kind='executable',language='python',
      before='将确定性费用验算留在业务验证器。输入分别为每晚房价、晚数、房间数、其他费用列表与预算，输出为总额及是否在上限内。所有金额须同币种、同最小货币单位的非负整数；这里只做离线纯函数，不取真实价格。',
      code='''def budget_check(nightly, nights, rooms, other_costs, budget):
    other_costs = list(other_costs)
    values = [nightly, nights, rooms, budget] + other_costs
    if any(type(x) is not int or x < 0 for x in values):
        raise ValueError("use nonnegative integer units")
    if rooms == 0 and nights > 0:
        raise ValueError("positive nights require rooms")
    lodging = nightly * nights * rooms
    total = lodging + sum(other_costs)
    return {"lodging": lodging, "total": total, "within_budget": total <= budget}''',
      after='假设600元每晚、两晚两房、其他1000元、预算3000元，统一以分输入，输出住宿240000分、总额340000分及False。模型提议与界面展示都消费这个确定性结果，不能各自算出不同总额。未知价格不能填零，需在调用前标缺口；临时优惠、税费和汇率也需先有有效观测。'),
    row('ha.ch14.s02.kp01','把TODO写成决策维度与证据需求契约。输入为教育团队的离线与维护约束，输出为有验收边界的子问题集。以下为原创规划伪代码，不实际搜索或分派Agent。',
'''Decision = {offline_access, maintenance_cost, data_scope, available_budget}
Todo = {question, reason, expected_evidence, acceptance, dependencies, stop_bound}
todos = map_each_constraint_to_named_question(Decision)
for todo: require_sources_versions_and_negative_cases(todo)
merge_duplicate_questions_without_losing_constraints(todos)
if constraint_uncovered(todos): return planning_gap
if unbounded_keyword_search(todo): define_time_range_and_stop_bound
return todos_with_owner_artifact_and_acceptance_contract''',
    '“背景、优点、未来”不能覆盖离线访问与维护成本。每个TODO要说所需证据与足够条件，换三组关键词不等于三个独立问题。未知关键条件先澄清；搜索上限只限定工作，不把到达上限自动算问题已回答。'),
    row('ha.ch14.s02.kp02','给规划、执行、报告定义可回退的三阶段流程。输入是子问题及证据需求，输出为有支持的综合报告或明确部分结果。这是控制伪代码，没有执行研究。',
'''plan = build_questions_dependencies_and_evidence_contracts(topic)
execution = collect_and_validate_sources(plan, search_budget)
summaries = bind_claims_counterevidence_conditions_and_versions(execution)
report = synthesize_for_user_decision(summaries)
gaps = identify_unsupported_or_conflicting_claims(report)
if gaps exist and budget_remains:
    execution += targeted_followup_for_named_gaps(gaps)
    report = resynthesize_after_evidence_validation(execution)
return report_with_answered_unknown_conflicting_and_not_run_sections''',
    '回退只针对实际缺口，不能每轮笼统要求更深入。两个子任务冲突先核条件、日期与证据，再决定是否补查。达到搜索上限后可交付已有结论与未知，不能把流程走到报告阶段当证据已经充分。'),
    row('ha.ch14.s03.kp03','用依赖图解释独立查询与顺序综合。输入是硬件及许可两个查询，输出为完整总成本或待查缺口。伪代码中的并行只用于独立工件，本文未实际委派任务。',
'''hardware_task = {question, artifact_contract, pinned_product_version}
license_task = {question, artifact_contract, same_product_version}
independent_results = collect_both_tasks_without_shared_file_writes()
hardware = verify_artifact(independent_results.hardware)
license = verify_artifact(independent_results.license)
if both_verified_and_versions_match:
    total = calculate_under_explicit_units_and_scope(hardware, license)
else:
    total = unknown_with_exact_failed_dependency
return existing_artifacts_and_bounded_total_claim''',
    '调用启动不是证据取得，报告综合必须等前置工件通过。许可缺失只阻止完整总成本，无关硬件资料仍可保留。版本不匹配也不应相加；失败依赖与已完成资料分开呈现，不用局部成功推导总体完成。'),
    row('ha.ch14.s05.kp02','把总结到最终主张的支持关系写成伪代码。输入是每个子问题的事实、反证和条件，输出为综合报告及待解冲突。下面不执行模型，也不把有URL视为有证据。',
'''Summary = {question, claims, supporting_spans, counterevidence, conditions, version}
summaries = verify_named_subtask_artifacts()
for claim in candidate_report:
    sources = locate_direct_support(claim, summaries)
    if sources empty: remove_or_mark_unverified(claim)
    elif opposite_claims: compare_feature_scope_version_and_time(sources)
    else: attach_direct_support_and_conditions(claim, sources)
unresolved_conflict: retain_both_conditions_and_required_next_evidence
return report_organized_by_user_decision_without_duplicate_background''',
    '本地可运行与需要联网可能分别指不同功能或版本，应分条件解释；不能取平均结论。引用错配时修主张范围、补直接支持或删除结论，保留首页URL不会改善可追溯性。总结压缩要保留反证，最终报告才能按任务目标作取舍。'),
    row('ha.ch14.s06.kp01','用可观察事件报告长研究进度。输入是已验收子任务工件与当前缺口，输出为阶段、计数和停止状态。伪代码不生成虚构完成百分比，不实际执行后台任务。',
'''Progress = {task_id, sequence, phase, verified_artifacts, open_gaps}
on_event: accept_only_same_task_and_newer_sequence
planning_done: phase = collecting
artifact_verified: append_artifact_identity_without_guessing_quality_percent
source_conflict_found: phase = checking; add_named_gap
report_verified_and_committed: phase = completed
budget_end_with_gaps: phase = partial; keep_open_gaps
failure: phase = failed; retain_stage_and_available_artifacts
return observed_phase_counts_next_step_and_cancel_status''',
    '三次搜索后尚有两项引用冲突，应显示正在核对2项冲突，不硬编码90%。工件数可描述工作量，不直接表示质量百分比。失败和取消不删除已验收资料；完成只在报告提交与检查通过后发生，实时事件也要绑定同一任务。'),
    row('ha.ch14.s06.kp02','给可追溯结果页定义读取契约。输入是已提交报告及证据索引，输出为主张、定位和执行状态。以下为展示协议伪代码，不声称存在新的UI或网站。',
'''ClaimView = {claim_id, text, conditions, verification_status, evidence_ids}
EvidenceView = {source_id, version, exact_span, excerpt, artifact_hash}
TaskView = {task_id, status, verified_artifacts, unresolved_items}
open_claim: show_conditions_and_direct_evidence_links
open_evidence: resolve_same_version_and_span_or_show_unavailable
if only_product_homepage_support: mark_claim_unverified
if source_changed: show_pinned_evidence_or_explicit_identity_mismatch
return report_plus_inspectable_artifacts_without_private_reasoning''',
    '用户点离线结论应到对应章节或摘录，而非产品首页。失效定位符不能无声跳到新版资料后保留旧结论PASS；应展示固定证据或身份冲突。过程入口展示任务状态、工件和回执即可，无需私有推理；缺直接支持的主张保留待验证。')]
