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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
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
	 * 
	 * @param sessionId 玩家会话ID
	 * @return 初始场景信息
	 */
	@GetMapping("/start")
	public Map<String, Object> startGame(@RequestParam("sessionId") String sessionId) {
		log.info("玩家 {} 开始游戏", sessionId);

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

		// 初始化玩家状态
		if (playerState.getStoryHistory().isEmpty()) {
			playerState.setCurrentSceneId(1);
			playerState.addStory(scene.getContent());
			gameStateService.savePlayerState(playerState);
		}

		Map<String, Object> result = new HashMap<>();
		result.put("sceneId", scene.getSceneId());
		result.put("title", scene.getTitle());
		result.put("content", scene.getContent());
		result.put("options", scene.getOptions());
		result.put("currentSceneId", playerState.getCurrentSceneId());

		return result;
	}

	/**
	 * 玩家做出选择，推进剧情
	 * 
	 * @param request 请求参数
	 * @return 下一段剧情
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

		// 调用工作流
		var stateOpt = gameGraph.invoke(input, RunnableConfig.builder()
				.threadId(request.sessionId).build());
		OverAllState state = stateOpt.orElseThrow(() -> new RuntimeException("工作流执行失败"));

		// 构建返回结果
		Map<String, Object> result = new HashMap<>();
		result.put("content", state.value("story_content").orElse(""));
		result.put("options", state.value("options").orElse(new java.util.ArrayList<>()));

		// 获取更新后的玩家状态
		PlayerState playerState = gameStateService.getOrCreatePlayerState(request.sessionId);
		result.put("currentSceneId", playerState.getCurrentSceneId());
		result.put("storyHistoryCount", playerState.getStoryHistory().size());

		return result;
	}

	/**
	 * 获取玩家当前状态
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
		result.put("storyHistory", playerState.getStoryHistory());
		result.put("choiceHistory", playerState.getChoiceHistory());

		return result;
	}

	/**
	 * 重置玩家游戏进度
	 * 
	 * @param sessionId 玩家会话ID
	 * @return 操作结果
	 */
	@PostMapping("/reset")
	public Map<String, Object> resetGame(@RequestParam("sessionId") String sessionId) {
		log.info("重置玩家 {} 的游戏进度", sessionId);

		PlayerState playerState = gameStateService.getOrCreatePlayerState(sessionId);
		playerState.setCurrentSceneId(1);
		playerState.getStoryHistory().clear();
		playerState.getChoiceHistory().clear();
		gameStateService.savePlayerState(playerState);

		Map<String, Object> result = new HashMap<>();
		result.put("success", true);
		result.put("message", "游戏进度已重置");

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

