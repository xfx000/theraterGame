/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.alibaba.cloud.ai.application.controller;

import com.alibaba.cloud.ai.application.entity.game.PlayerState;
import com.alibaba.cloud.ai.application.entity.game.Scene;
import com.alibaba.cloud.ai.application.graph.GameFlowFactory;
import com.alibaba.cloud.ai.application.service.GameStateService;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.aliyun.credentials.utils.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * AI橙光游戏控制器
 * 
 * @author AI Assistant
 */
@RestController
@RequestMapping("/api/game")
public class GameController {

	private static final Logger log = LoggerFactory.getLogger(GameController.class);

	private final CompiledGraph gameGraph;
	private final GameStateService gameStateService;

	public GameController(ChatClient.Builder chatClientBuilder, GameStateService gameStateService) throws Exception {
		ChatClient chatClient = chatClientBuilder.build();
		this.gameStateService = gameStateService;
		this.gameGraph = GameFlowFactory.build(chatClient, gameStateService);
	}

	/**
	 * 开始游戏或获取初始场景
	 * ✅ 适配新的对话系统和AI选项生成
	 * 
	 * @param sessionId 玩家会话ID
	 * @return 初始场景信息（包含events和AI生成的options）
	 */
	@GetMapping("/start")
	public Map<String, Object> startGame(@RequestParam("sessionId") String sessionId) throws GraphRunnerException {
		log.info("玩家 {} 开始游戏", sessionId);
		if (StringUtils.isEmpty(sessionId)){
			log.error("玩家sessionId不能为null");
			return new HashMap<>();
		}
		// 获取或创建玩家状态
		PlayerState playerState = gameStateService.getOrCreatePlayerState(sessionId);

		// 获取第一幕场景
		Optional<Scene> sceneOpt = gameStateService.getSceneBySceneId(1);
		if (sceneOpt.isEmpty()) {
			Map<String, Object> result = new HashMap<>();
			result.put("error", "游戏数据未初始化，请先在数据库中创建场景数据");
			return result;
		}

		Scene scene = sceneOpt.get();

		// ✅ 调用工作流生成AI选项
		// 传入choice_type="db", next_scene_id=1，让工作流读取第一幕并生成AI选项
		Map<String, Object> input = new HashMap<>();
		input.put("session_id", sessionId);
		input.put("choice_type", "db");  // DB路径读取第一幕
		input.put("choice_text", "开始游戏");
		input.put("next_scene_id", 1);

		// 调用工作流（会自动生成AI选项）
		var stateOpt = gameGraph.invoke(input, RunnableConfig.builder()
				.threadId(sessionId).build());
		OverAllState state = stateOpt.orElseThrow(() -> new RuntimeException("工作流执行失败"));

		// ✅ 构建返回结果
		Map<String, Object> result = new HashMap<>();
		result.put("sceneId", scene.getSceneId());
		result.put("title", scene.getTitle());
		result.put("events", state.value("events").orElse(scene.getEvents()));  // ✅ 返回对话事件列表
		result.put("options", state.value("options").orElse(scene.getOptions()));  // ✅ 返回AI生成的选项
		result.put("currentSceneId", playerState.getCurrentSceneId());

		log.info("游戏开始成功 - 场景ID: {}, 事件数: {}, 选项数: {}", 
			scene.getSceneId(), 
			((List<?>)result.get("events")).size(),
			((List<?>)result.get("options")).size());

		return result;
	}

	/**
	 * 玩家做出选择，推进剧情
	 * ✅ 适配新的对话系统和AI选项生成
	 * 
	 * @param request 请求参数
	 * @return 下一段剧情（events + options）
	 */
	@PostMapping("/choose")
	public Map<String, Object> makeChoice(@RequestBody ChoiceRequest request) throws GraphRunnerException {
		log.info("玩家 {} 做出选择: type={}, text={}, nextSceneId={}", 
				request.sessionId, request.choiceType, request.choiceText, request.nextSceneId);

		Map<String, Object> input = new HashMap<>();
		input.put("session_id", request.sessionId);
		input.put("choice_type", request.choiceType);
		input.put("choice_text", request.choiceText);
		input.put("next_scene_id", request.nextSceneId);

		// 调用工作流（会自动生成剧情和AI选项）
		var stateOpt = gameGraph.invoke(input, RunnableConfig.builder()
				.threadId(request.sessionId).build());
		OverAllState state = stateOpt.orElseThrow(() -> new RuntimeException("工作流执行失败"));

		// ✅ 构建返回结果
		Map<String, Object> result = new HashMap<>();
		result.put("events", state.value("events").orElse(new java.util.ArrayList<>()));  // ✅ 返回对话事件列表
		result.put("options", state.value("options").orElse(new java.util.ArrayList<>()));  // ✅ 返回AI生成的选项

		// 获取更新后的玩家状态
		PlayerState playerState = gameStateService.getOrCreatePlayerState(request.sessionId);
		result.put("currentSceneId", playerState.getCurrentSceneId());
		
		log.info("选择处理成功 - 事件数: {}, 选项数: {}", 
			((List<?>)result.get("events")).size(),
			((List<?>)result.get("options")).size());

		return result;
	}

	/**
	 * 获取玩家当前状态
	 * ✅ 适配新的PlayerState结构
	 * 
	 * @param sessionId 玩家会话ID
	 * @return 玩家状态信息
	 */
	@GetMapping("/state")
	public Map<String, Object> getPlayerState(@RequestParam("sessionId") String sessionId) {
		PlayerState playerState = gameStateService.getOrCreatePlayerState(sessionId);

		Map<String, Object> result = new HashMap<>();
		result.put("sessionId", playerState.getSessionId());
		result.put("currentSceneId", playerState.getCurrentSceneId());
		
		// ✅ 新架构：storyHistory和choiceHistory已被PlayerChoice和AIGeneratedScene表替代
		// 可以通过GameStateService获取前置剧情
		result.put("previousStory", gameStateService.getPreviousStory(sessionId));

		return result;
	}

	/**
	 * 重置玩家游戏进度
	 * ✅ 适配新的重置逻辑
	 * 
	 * @param sessionId 玩家会话ID
	 * @return 操作结果
	 */
	@PostMapping("/reset")
	public Map<String, Object> resetGame(@RequestParam("sessionId") String sessionId) {
		log.info("重置玩家 {} 的游戏进度", sessionId);

		// ✅ 使用新方法：删除PlayerChoice和AIGeneratedScene记录，重置PlayerState
		gameStateService.resetPlayerGame(sessionId);

		Map<String, Object> result = new HashMap<>();
		result.put("success", true);
		result.put("message", "游戏进度已重置（已清除选择记录和AI生成场景）");

		return result;
	}

	/**
	 * 选择请求
	 */
	public static class ChoiceRequest {
		public String sessionId;
		public String choiceType;  // "db" 或 "ai"
		public String choiceText;
		public Integer nextSceneId;  // 仅当 choiceType = "db" 时需要

		public ChoiceRequest() {
		}
	}
}

