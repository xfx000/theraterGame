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

package com.alibaba.cloud.ai.application.graph;

import com.alibaba.cloud.ai.application.entity.game.Scene;
import com.alibaba.cloud.ai.application.service.GameStateService;
import com.alibaba.cloud.ai.graph.*;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.alibaba.cloud.ai.graph.node.AnswerNode;
import com.alibaba.cloud.ai.graph.node.LlmNode;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;

import java.util.Map;
import java.util.Optional;

import static com.alibaba.cloud.ai.graph.action.AsyncEdgeAction.edge_async;
import static com.alibaba.cloud.ai.graph.action.AsyncNodeAction.node_async;

/**
 * AI橙光游戏工作流工厂
 * 实现工作流：Routing Agent -> State Management -> Story Generation Agent -> 返回前端
 * 
 * @author AI Assistant
 */
public class GameFlowFactory {

	private static final Logger log = LoggerFactory.getLogger(GameFlowFactory.class);

	/**
	 * 构建游戏工作流
	 * 
	 * @param chatClient ChatClient
	 * @param gameStateService 游戏状态管理服务
	 * @return CompiledGraph
	 */
	public static CompiledGraph build(ChatClient chatClient, GameStateService gameStateService) throws Exception {

		KeyStrategyFactory keyStrategyFactory = new KeyStrategyFactoryBuilder()
				.addPatternStrategy("session_id", new ReplaceStrategy())
				.addPatternStrategy("choice_type", new ReplaceStrategy())
				.addPatternStrategy("choice_text", new ReplaceStrategy())
				.addPatternStrategy("next_scene_id", new ReplaceStrategy())
				.addPatternStrategy("previous_story", new ReplaceStrategy())
				.addPatternStrategy("story_content", new ReplaceStrategy())
				.addPatternStrategy("options", new ReplaceStrategy())
				.addPatternStrategy("answer", new ReplaceStrategy())
				.build();

		StateGraph gameGraph = new StateGraph("ai-game-flow", keyStrategyFactory);

		// ========== 1. Routing Agent: 区分选项类型 ==========
		NodeAction routingNode = (OverAllState state) -> {
			String choiceType = (String) state.value("choice_type").orElse("db");
			log.info("Routing Agent: 选项类型为 {}", choiceType);
			return Map.of("choice_type", choiceType);
		};
		gameGraph.addNode("routing", node_async(routingNode));

		// ========== 2. State Management Agent: 获取前置剧情 ==========
		NodeAction stateManagementNode = (OverAllState state) -> {
			String sessionId = (String) state.value("session_id").orElse("default-session");
			var playerState = gameStateService.getOrCreatePlayerState(sessionId);
			String previousStory = gameStateService.getPreviousStory(playerState);
			
			log.info("State Management Agent: 获取会话 {} 的前置剧情", sessionId);
			
			return Map.of("previous_story", previousStory);
		};
		gameGraph.addNode("stateManagement", node_async(stateManagementNode));

		// ========== 3a. Story Generation Agent (DB路径): 读取数据库剧情 ==========
		NodeAction dbStoryNode = (OverAllState state) -> {
			Integer nextSceneId = (Integer) state.value("next_scene_id").orElse(1);
			String sessionId = (String) state.value("session_id").orElse("default-session");
			String choiceText = (String) state.value("choice_text").orElse("");
			
			log.info("DB Story Agent: 读取场景 {} 的剧情", nextSceneId);
			
			Optional<Scene> sceneOpt = gameStateService.getSceneBySceneId(nextSceneId);
			if (sceneOpt.isPresent()) {
				Scene scene = sceneOpt.get();
				
				// 更新玩家状态
				var playerState = gameStateService.getOrCreatePlayerState(sessionId);
				playerState.setCurrentSceneId(nextSceneId);
				gameStateService.updatePlayerProgress(playerState, scene.getContent(), 
						nextSceneId, choiceText, "db");
				
				return Map.of(
						"story_content", scene.getContent(),
						"options", scene.getOptions()
				);
			} else {
				log.warn("场景 {} 不存在", nextSceneId);
				return Map.of(
						"story_content", "剧情不存在，游戏结束。",
						"options", new java.util.ArrayList<>()
				);
			}
		};
		gameGraph.addNode("dbStory", node_async(dbStoryNode));

		// ========== 3b. Story Generation Agent (AI路径): AI生成剧情 ==========
		gameGraph.addNode("aiStoryGenerate", node_async(state -> {
			LlmNode node = LlmNode.builder()
					.userPromptTemplate("""
							你是一位专业的剧本创作大师，正在为一款橙光游戏编写剧情。
							
							前置剧情：
							{previous_story}
							
							玩家选择：{choice_text}
							
							请根据前置剧情和玩家的选择，创作一段精彩的后续剧情（200-300字），并提供两个选项让玩家继续游戏。
							
							要求：
							1. 剧情要有代入感，符合前置剧情的逻辑
							2. 每个选项要有明确的选择方向
							3. 第一个选项类型设为 "db"（表示数据库预设剧情）
							4. 第二个选项类型设为 "ai"（表示AI生成剧情）
							
							请严格按照以下JSON格式返回（不要包含```json标记）：
							{
							  "content": "剧情内容",
							  "options": [
							    {"text": "选项1文本", "type": "db", "nextSceneId": null},
							    {"text": "选项2文本", "type": "ai", "nextSceneId": null}
							  ]
							}
							""")
					.params(Map.of("previous_story", "null", "choice_text", "null"))
					.outputKey("ai_story_result")
					.chatClient(chatClient)
					.build();
			return node.apply(state);
		}));

		// ========== AI剧情解析节点 ==========
		NodeAction aiStoryParseNode = (OverAllState state) -> {
			String aiStoryResult = (String) state.value("ai_story_result").orElse("{}");
			String sessionId = (String) state.value("session_id").orElse("default-session");
			String choiceText = (String) state.value("choice_text").orElse("");
			
			log.info("AI Story Parse: 解析AI生成的剧情");
			
			try {
				// 移除可能的markdown代码块标记
				aiStoryResult = aiStoryResult.trim();
				if (aiStoryResult.startsWith("```json")) {
					aiStoryResult = aiStoryResult.replaceFirst("^```json", "").trim();
				}
				if (aiStoryResult.startsWith("```")) {
					aiStoryResult = aiStoryResult.replaceFirst("^```", "").trim();
				}
				if (aiStoryResult.endsWith("```")) {
					aiStoryResult = aiStoryResult.replaceAll("```$", "").trim();
				}
				
				// 解析JSON
				com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
				com.fasterxml.jackson.databind.JsonNode node = mapper.readTree(aiStoryResult);
				
				String content = node.has("content") ? node.get("content").asText() : "AI生成失败";
				java.util.List<com.alibaba.cloud.ai.application.entity.game.SceneOption> options = new java.util.ArrayList<>();
				
				if (node.has("options") && node.get("options").isArray()) {
					for (com.fasterxml.jackson.databind.JsonNode optionNode : node.get("options")) {
						String text = optionNode.has("text") ? optionNode.get("text").asText() : "";
						String type = optionNode.has("type") ? optionNode.get("type").asText() : "ai";
						Integer nextSceneId = optionNode.has("nextSceneId") && !optionNode.get("nextSceneId").isNull() 
								? optionNode.get("nextSceneId").asInt() : null;
						options.add(new com.alibaba.cloud.ai.application.entity.game.SceneOption(text, type, nextSceneId));
					}
				}
				
				// 更新玩家状态
				var playerState = gameStateService.getOrCreatePlayerState(sessionId);
				gameStateService.updatePlayerProgress(playerState, content, 
						playerState.getCurrentSceneId(), choiceText, "ai");
				
				return Map.of(
						"story_content", content,
						"options", options
				);
			} catch (Exception e) {
				log.error("解析AI剧情失败", e);
				return Map.of(
						"story_content", "AI生成剧情时出错，请重试。",
						"options", new java.util.ArrayList<>()
				);
			}
		};
		gameGraph.addNode("aiStoryParse", node_async(aiStoryParseNode));

		// ========== 4. 答复节点：返回给前端 ==========
		AnswerNode answerNode = AnswerNode.builder()
				.answer("剧情：{story_content}\n\n选项：{options}")
				.build();
		gameGraph.addNode("answer", node_async(answerNode));

		// ========== 构建工作流边 ==========
		gameGraph.addEdge(StateGraph.START, "routing");
		gameGraph.addEdge("routing", "stateManagement");

		// 根据选项类型分支
		gameGraph.addConditionalEdges("stateManagement", edge_async(state -> {
			String choiceType = (String) state.value("choice_type").orElse("db");
			return "ai".equals(choiceType) ? "aiStoryGenerate" : "dbStory";
		}), Map.of("dbStory", "dbStory", "aiStoryGenerate", "aiStoryGenerate"));

		gameGraph.addEdge("dbStory", "answer");
		gameGraph.addEdge("aiStoryGenerate", "aiStoryParse");
		gameGraph.addEdge("aiStoryParse", "answer");
		gameGraph.addEdge("answer", StateGraph.END);

		return gameGraph.compile();
	}
}

