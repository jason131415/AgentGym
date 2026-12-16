from author_batch2 import row
def rows():
    return [
    row('ha.ch15.s01.kp01','把游戏帧循环与异步AI请求解耦的伪代码。输入为玩家意图和会话身份，输出为当前会话可显示回复。AI只给行为候选，客户端不修改权威奖励或关系；本例没有运行游戏引擎、模型或网络。',
'''on_player_intent: enqueue_request(request_id, npc_id, session_id)
each_frame: render_and_handle_input_without_waiting_for_ai
backend: read_authoritative_state_and_generate_candidate(request)
backend: validate_candidate_and_commit_allowed_event_with_receipt
on_response(response):
    if response.session_id != active_session: ignore_late_response
    elif response.has_verified_receipt: display_reply_and_authoritative_version
    else: show_pending_or_error_without_inventing_reward
on_timeout: preserve_frame_loop_and_offer_query_same_request
on_close: release_only_current_interaction_resources''',
    '两秒调用不应阻塞移动动画，超时也不能让客户端自行补发奖励。收到台词只证明生成结果，状态展示需已提交版本和回执。晚到回复按会话身份拒收；平均延迟降低不能替代异步恢复设计。'),
    row('ha.ch15.s01.kp02','以送礼事件说明生成、提交与展示的一致性。输入为玩家、NPC、礼物与稳定request_id，输出为同一业务事件的保存响应。原子提交与回执查询是教学设计要求，未实际写游戏数据。',
'''if request_id already_committed: return saved_response_for(request_id)
state = read_player_inventory_npc_relation_and_version()
candidate = propose_reply_and_event(state, intent)
if gift_missing_or_event_unauthorized(candidate): return rejected_without_write
atomic_commit:
    recheck_expected_state_version_and_inventory
    consume_one_gift_and_apply_one_relation_event
    save_request_receipt_and_validated_reply
if commit_outcome_unknown: query_receipt_before_any_retry
return reply_receipt_and_new_state_version''',
    '超时重传取回保存响应，不重复扣礼物或加好感。并发版本冲突时重新读取并核意图，不能继续用旧库存提交。只有台词承诺钥匙而库存未变，属于提交未完成，展示应保留失败而非让客户端掩盖。'),
    row('ha.ch15.s02.kp02','把本轮连续性与长期偏好更新分开。输入为玩家本轮消息、确认状态和已有记忆版本，输出为可检索有效历史。以下为伪代码，不会把未来意图改成已完成事件。',
'''append_current_turn_to_session(player_id, npc_id, message)
event = extract_with_source_time_and_uncertainty(message)
if event is only_future_intent: retain_as_intent_not_completed_fact
if event is confirmed_preference_change:
    store_new_preference_version(event)
    invalidate_superseded_preference_and_derived_summaries()
long_term = retrieve_for_player_npc_topic_and_validity()
context = merge_recent_turns_with_applicable_long_term(long_term)
if current_fact_conflicts_with_old_hit: recheck_source_and_supersession
return context_with_history_locators_and_explicit_unknowns''',
    '喜欢咖啡改为喝茶时，新声明带时间并使旧条目失效，不能长期把两条同等事实丢给模型猜。“明天可能送礼物”只属意图，不更新已送次数。召回前按玩家与NPC隔离；短期对话结束也不授权删除长期确认事件。'),
    row('ha.ch15.s02.kp03','给预生成候选与实时回复设时效契约。输入为角色版本、世界快照、玩家问题和当前时限，输出为适用缓存、实时结果或降级台词。下面不运行批量任务，也没有真实延迟数字。',
'''CachedLine = {persona_version, world_conditions, expires_at, text, consumed_ids}
current = read_world_state_and_persona_version()
if request_depends_on_player_event: choose_realtime_path
elif cache_conditions_match(current) and not_expired and not_recently_used:
    return cached_line_after_fact_and_action_validation
else: choose_realtime_path
if realtime_budget_insufficient_or_service_failed:
    return neutral_fallback_without_unverified_weather_or_reward
if generated_line_passes_current_state_checks: return validated_reply
else: return needs_review_without_showing_conflicting_fact''',
    '晴天缓存遇暴雨必须失效，不为低延迟展示错事实。风格闲聊可缓存，当前奖励、关系和任务动作不能只靠旧候选。降级句应不含未知承诺，保持可恢复状态；实时预算与缓存收益需后续真实测量。'),
    row('ha.ch15.s03.kp02','用显式策略映射让关系影响行为而不扩大权限。输入为已提交关系状态、玩家身份和角色配置，输出为语气与信息范围受约束的候选。此处为教学伪代码，没有运行生成模型。',
'''relation = read_committed_relation(player_id, npc_id)
policy = map_relation_level_to_tone_initiative_and_allowed_background(relation)
memory = retrieve_only_same_player_applicable_events(player_id, npc_id)
context = {persona, world_rules, relation.version, policy, memory}
candidate = generate_reply(context, current_message)
if exposes_other_player_data(candidate): return rejected
if proposes_action_without_permission(candidate): return rejected
if violates_persona_or_policy(candidate): return needs_revision
return validated_candidate_with_used_state_version''',
    '熟悉玩家可收到主动提及借书的回复，但关系高不提供他人资料访问权。台词没变未必说明关系更新失败，应核持久状态、输入策略和所测场景。风格、主动性与权限分别检查；关系版本失效时重新取状态，不让旧上下文延续越权动作。'),
    row('ha.ch15.s05.kp01','让场景共享资源与NPC实例状态分离的生命周期契约。输入为角色配置和场景实例，输出为独立交互状态。所有名称都是教学抽象，没有依赖具体游戏引擎API。',
'''SharedAssets = {textures, animations, immutable_persona_templates}
NpcInstance = {npc_id, busy, active_session, owned_subscription_handles}
spawn(config): create_fresh_instance_state_and_reference_shared_assets
interaction_event: route_by_npc_id_and_session_id
ui_component: display_only_bound_session_events
scene_owner: assemble_instances_and_register_owned_subscriptions
despawn(instance): cancel_its_pending_requests_and_release_its_handles
never_mutate_shared_template_with_instance_busy_state
return reusable_component_with_separate_configuration_and_local_state''',
    '三个NPC可以共用纹理，不应共用busy和当前对话对象。事件含npc_id及session_id，接收方只处理自己实例；销毁时只释放自有句柄，避免误删其他订阅。新增角色主要补配置，但角色ID唯一性与资源生命周期仍需验收。'),
    row('ha.ch15.s05.kp02','给交互状态机写统一恢复与迟到事件规则。输入是当前状态、会话身份及控制句柄，输出为合法新状态。以下是伪代码，没有实际操作玩家输入。',
'''idle + enter_range_and_available -> available
available + start -> waiting; acquire_owned_input_handle(session_id)
waiting + valid_current_session_reply -> dialogue
waiting/dialogue + close_error_or_confirmed_cancel -> recovering
recovering: invalidate_active_session_and_ignore_its_late_events
recovering: release_only_owned_input_handle_and_ui_subscriptions
cleanup_complete -> idle
unknown_or_wrong_session_event -> retain_state_and_record_diagnostic
repeat_cleanup -> no_extra_release_of_other_system_handles''',
    '关对话框后恢复移动不能只隐藏UI，成功、取消和错误都经过recovering。旧session回复不能把idle拉回dialogue。剧情或菜单的输入锁仍属于其他所有者，不能解除全部锁；恢复动作可重复执行但不重复释放无关资源。'),
    row('ha.ch16.s03.kp02','把目录职责写成来源与输出manifest契约。输入为受保护样例、实现入口和本次运行目录，输出为可复现文件索引。下面是抽象配置，不执行清理，也不凭temp名称判可删。',
'''ProtectedInput = {path: samples/input, content_hash, provenance, license}
Source = {entry: src/main, revision, config_template: config/example}
Run = {run_id, owned_work_path, input_identity, output_manifest}
Deliverable = {path: outputs/run_id, artifact_hash, verification_receipts}
before_write: resolve_path_inside_declared_run_output_and_prevent_collision
before_cleanup: require_owned_by_run_and_confirmed_rebuildable_not_deliverable
if input_or_output_identity_missing: return cannot_reproduce
if target_outside_declared_workspace: return cleanup_blocked
return manifest_without_personal_absolute_path_or_secret_values''',
    'samples受保护输入与work可再生产物生命周期不同。清理目标要解析真实路径、确认所有者与重建依据，data或temp名称不能替代检查。用户交付和证据保留在outputs；同名覆盖先防冲突，外部大资源需获取方式与校验，不能形成作者机器隐蔽依赖。'),
    row('ha.ch16.s04.kp01','用新用户操作轨迹验收README使用契约。输入为文档版本、共享小样本和声明环境，输出为各步骤真实回执或具体阻点。以下是教学验收伪代码，本文没有在某个项目上实际运行这些步骤。',
'''ReadmeContract = {purpose, supported_scope, environment, prerequisites, entry}
if required_model_file_or_config_undocumented: return prerequisite_gap
prepare_declared_environment_without_author_private_paths()
configure_from_template_without_real_secrets()
run_documented_entry_with_shared_sample()
if not_run: report_not_verified_platform_and_exact_blocker
inspect_output_location_and_expected_properties()
reopen_saved_result_and_run_named_acceptance_check()
return receipts_bound_to_readme_revision_and_implementation_revision''',
    '必需模型文件与环境变量应在命令之前说明；作者当面补步骤不能算文档可独立上手。新用户检查从README起步，缺前提就记录阻点并改受影响说明。成功示例必须有真实回执，未验证平台如实标记；不能把本段教学轨迹当某项目已跑通。'),
    row('ha.ch16.s05.kp02','把每条Review反馈连到版本、反例与再验证。输入为反馈对象、触发条件和当前候选，输出为闭环状态及证据。下面仅是过程伪代码，不执行提交、推送或独立接受。',
'''Finding = {id, target_revision, trigger, impact, expected_behavior}
if target_revision_differs: inspect_current_condition_before_edit
reproduction = verify_trigger_with_named_sample()
if evidence_insufficient: request_missing_condition_and_keep_open
if finding_confirmed: implement_minimum_in_scope_fix()
if out_of_scope: retain_finding_and_propose_bounded_next_action
retest_original_counterexample_and_related_behavior()
bind_receipts_to_final_artifact_identity()
return verified_fix_or_reasoned_no_change_or_pending_acceptance''',
    '无效引用被保存时，只改Prompt仍不能阻止服务层写入；修复需在提交边界核支持关系，并用反例复验。旧版本反馈无法复现时先核条件，不为回复“已改”盲改。实施自评通过也只支持待独立验收，不能自行关闭正式门禁。')]
