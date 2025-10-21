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

import com.alibaba.cloud.ai.application.entity.game.DialogueEvent;
import com.alibaba.cloud.ai.application.entity.game.Scene;
import com.alibaba.cloud.ai.application.entity.game.SceneEvent;
import com.alibaba.cloud.ai.application.entity.game.SceneOption;
import com.alibaba.cloud.ai.application.service.GameStateService;
import com.alibaba.cloud.ai.graph.*;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.alibaba.cloud.ai.graph.node.AnswerNode;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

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
			.addPatternStrategy("current_story", new ReplaceStrategy())  // ✅ 新增：当前剧情文本
			.addPatternStrategy("events", new ReplaceStrategy())         // ✅ 新增：事件列表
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

		// ========== 2. State Management Agent: 获取前置剧情（基于选择记录） ==========
		NodeAction stateManagementNode = (OverAllState state) -> {
			String sessionId = (String) state.value("session_id").orElse("default-session");
			
			// 使用新方法：基于PlayerChoice表获取前置剧情
			String previousStory = gameStateService.getPreviousStory(sessionId);
			
			log.info("State Management Agent: 获取会话 {} 的前置剧情（基于选择记录）", sessionId);
			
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
				
				// 获取当前场景ID
				var playerState = gameStateService.getOrCreatePlayerState(sessionId);
				String currentSceneId = playerState.getCurrentSceneId();
				
				// ✅ 更新玩家进度（传递events和DB的options，但options会被AI生成的覆盖）
				gameStateService.updatePlayerProgress(
						sessionId,
						currentSceneId,
						choiceText,
						"db",
						String.valueOf(nextSceneId),
						scene.getEvents(),
						scene.getOptions()  // DB原有的options，供参考
				);
				
				// ✅ 生成当前剧情文本，供选项生成Agent使用
				String currentStory = scene.getFullDialogueText();
				
				return Map.of(
						"events", scene.getEvents(),
						"current_story", currentStory  // ✅ 传递给aiOptionsGenerate
				);
			} else {
				log.warn("场景 {} 不存在", nextSceneId);
				return Map.of(
						"events", new ArrayList<SceneEvent>(),
						"current_story", ""
				);
			}
		};
		gameGraph.addNode("dbStory", node_async(dbStoryNode));

	// ========== 3b. Story Generation Agent (AI路径): 只生成剧情对话 ==========
	gameGraph.addNode("aiStoryGenerate", node_async(state -> {
		log.info("========== AI剧情生成节点开始 ==========");
		String previousStory = (String) state.value("previous_story").orElse("这是游戏的开始。");
		String choiceText = (String) state.value("choice_text").orElse("开始冒险");
		
		log.info("前置剧情长度: {}", previousStory.length());
		log.info("玩家选择: {}", choiceText);
		
		try {
			// ✅ 新Prompt：只生成dialogues，不生成options
			String prompt = String.format("""
					你是一位专业的剧本创作大师，正在为一款橙光游戏编写剧情。
					
					前置剧情：
					%s
					
					玩家选择：%s
					
					请根据前置剧情和玩家的选择，创作一段精彩的后续剧情，包含对话和旁白。
					
					**重要：严格按照以下JSON格式返回**
					
					{
					  "dialogues": [
					    {
					      "id": "d1",
					      "speaker": "DM",
					      "content": "旁白内容...",
					      "emotion": "平静",
					      "next": "d2"
					    },
					    {
					      "id": "d2",
					      "speaker": "角色名",
					      "content": "对话内容...",
					      "emotion": "紧张",
					      "next": null
					    }
					  ]
					}
					
					**格式要求**：
					1. 只返回dialogues数组，不要生成options
					2. 包含3-8条对话和旁白
					3. speaker为"DM"表示旁白，其他为角色名
					4. emotion: 平静/紧张/悲伤/愤怒
					5. 最后一句的next为null
					6. 不要包含markdown代码块标记
					
					""", previousStory, choiceText);
			
			log.info("准备调用AI生成剧情，Prompt长度: {}", prompt.length());
			
			String aiResult = chatClient.prompt()
					.user(prompt)
					.call()
					.content();
			
			log.info("AI剧情生成成功，返回内容长度: {}", aiResult != null ? aiResult.length() : 0);
			
			// 清理markdown标记
			String cleanedResult = cleanMarkdown(aiResult);
			
			// 解析JSON
			ObjectMapper mapper = new ObjectMapper();
			JsonNode root = mapper.readTree(cleanedResult);
			
			// ✅ 只解析dialogues
			List<SceneEvent> events = parseDialogues(root);
			
			log.info("AI剧情解析成功 - 对话数: {}", events.size());
			
			// ✅ 生成当前剧情文本，供选项生成使用
			String currentStory = eventsToText(events);
			
			// ⚠️ 注意：此时不更新数据库，等选项生成后再一起更新
			
			return Map.of(
					"events", events,
					"current_story", currentStory  // ✅ 传递给aiOptionsGenerate
			);
			
		} catch (Exception e) {
			log.error("AI剧情生成失败", e);
			return Map.of(
					"events", new ArrayList<SceneEvent>(),
					"current_story", ""
			);
		}
	}));


	// ========== 3c. Options Generation Agent: AI生成选项 ==========
	gameGraph.addNode("aiOptionsGenerate", node_async(state -> {
		log.info("========== AI选项生成节点开始 ==========");
		String previousStory = (String) state.value("previous_story").orElse("");
		String currentStory = (String) state.value("current_story").orElse("");
		@SuppressWarnings("unchecked")
		List<SceneEvent> events = (List<SceneEvent>) state.value("events")
				.orElse(new ArrayList<>());
		String sessionId = (String) state.value("session_id").orElse("default-session");
		String choiceType = (String) state.value("choice_type").orElse("ai");
		
		try {
			// ✅ 构建选项生成Prompt
			String prompt = buildOptionsPrompt(previousStory, currentStory);
			
			log.info("准备调用AI生成选项，Prompt长度: {}", prompt.length());
			
			String aiResult = chatClient.prompt()
					.user(prompt)
					.call()
					.content();
			
			log.info("AI选项生成成功，返回内容长度: {}", aiResult != null ? aiResult.length() : 0);
			
			// 清理和解析JSON
			String cleanedResult = cleanMarkdown(aiResult);
			ObjectMapper mapper = new ObjectMapper();
			JsonNode root = mapper.readTree(cleanedResult);
			
			// ✅ 解析options
			List<SceneOption> options = parseOptions(root);
			
			log.info("AI选项解析成功 - 选项数: {}", options.size());
			
			// ✅ 如果是AI路径，此时更新数据库（包含events和options）
			if ("ai".equals(choiceType)) {
				String aiSceneId = "ai_scene_" + UUID.randomUUID().toString();
				var playerState = gameStateService.getOrCreatePlayerState(sessionId);
				String currentSceneId = playerState.getCurrentSceneId();
				String choiceText = (String) state.value("choice_text").orElse("");
				
				gameStateService.updatePlayerProgress(
					sessionId,
					currentSceneId,
					choiceText,
					"ai",
					aiSceneId,
					events,
					options  // ✅ AI生成的选项
				);
			}
			// DB路径已经在dbStoryNode更新过了，这里只需要返回AI生成的options
			
			return Map.of(
				"events", events,
				"options", options  // ✅ 返回AI生成的选项
			);
			
		} catch (Exception e) {
			log.error("AI选项生成失败", e);
			// 如果生成失败，返回空选项列表
			return Map.of(
				"events", events,
				"options", new ArrayList<SceneOption>()
			);
		}
	}));

		// ========== 4. 答复节点：返回给前端 ==========
		AnswerNode answerNode = AnswerNode.builder()
				.answer("事件列表：{events}\n\n选项：{options}")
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

	// ✅ DB路径和AI路径都流向选项生成
	gameGraph.addEdge("dbStory", "aiOptionsGenerate");
	gameGraph.addEdge("aiStoryGenerate", "aiOptionsGenerate");
	
	// ✅ 选项生成后流向answer
	gameGraph.addEdge("aiOptionsGenerate", "answer");
	gameGraph.addEdge("answer", StateGraph.END);

		return gameGraph.compile();
	}
	
	// ========== 辅助方法 ==========
	
	/**
	 * 清理AI返回的markdown标记
	 */
	private static String cleanMarkdown(String aiResult) {
		String cleaned = aiResult != null ? aiResult : "{}";
		cleaned = cleaned.trim();
		if (cleaned.startsWith("```json")) {
			cleaned = cleaned.replaceFirst("^```json", "").trim();
		}
		if (cleaned.startsWith("```")) {
			cleaned = cleaned.replaceFirst("^```", "").trim();
		}
		if (cleaned.endsWith("```")) {
			cleaned = cleaned.replaceAll("```$", "").trim();
		}
		return cleaned;
	}
	
	/**
	 * 解析dialogues数组为DialogueEvent列表
	 */
	private static List<SceneEvent> parseDialogues(JsonNode root) {
		List<SceneEvent> events = new ArrayList<>();
		JsonNode dialoguesNode = root.get("dialogues");
		
		if (dialoguesNode != null && dialoguesNode.isArray()) {
			int order = 0;
			for (JsonNode dialogueNode : dialoguesNode) {
				String id = dialogueNode.get("id").asText();
				String speaker = dialogueNode.get("speaker").asText();
				String content = dialogueNode.get("content").asText();
				String emotion = dialogueNode.has("emotion") 
						? dialogueNode.get("emotion").asText() : "平静";
				String next = dialogueNode.has("next") && !dialogueNode.get("next").isNull() 
						? dialogueNode.get("next").asText() : null;
				
				DialogueEvent event = new DialogueEvent(
						id, speaker, content, emotion, next, order++
				);
				events.add(event);
			}
		}
		
		return events;
	}
	
	/**
	 * 将事件列表转换为文本
	 */
	private static String eventsToText(List<SceneEvent> events) {
		StringBuilder sb = new StringBuilder();
		for (SceneEvent event : events) {
			if (event instanceof DialogueEvent de) {
				sb.append(de.getSpeaker()).append(": ").append(de.getContent()).append("\n");
			}
		}
		return sb.toString();
	}
	
	/**
	 * 解析options数组为SceneOption列表
	 */
	private static List<SceneOption> parseOptions(JsonNode root) {
		List<SceneOption> options = new ArrayList<>();
		JsonNode optionsNode = root.get("options");
		
		if (optionsNode != null && optionsNode.isArray()) {
			for (JsonNode optionNode : optionsNode) {
				String text = optionNode.get("text").asText();
				String type = optionNode.has("type") ? optionNode.get("type").asText() : "ai";
				Integer nextSceneId = optionNode.has("nextSceneId") && !optionNode.get("nextSceneId").isNull()
						? optionNode.get("nextSceneId").asInt() : null;
				options.add(new SceneOption(text, type, nextSceneId));
			}
		}
		
		return options;
	}
	
	/**
	 * 构建选项生成Prompt
	 */
	private static String buildOptionsPrompt(String previousStory, String currentStory) {
		return String.format("""
				你是一位专业的游戏策划师，正在为橙光游戏设计选项。
				
				前置剧情：
				%s
				
				当前剧情：
				%s
				
				请根据当前剧情的发展，设计2个后续选项。
				
				**重要：严格按照以下JSON格式返回**
				
				{
				  "options": [
				    {
				      "text": "选项1文本（具体描述玩家的行动）",
				      "type": "ai",
				      "nextSceneId": null
				    },
				    {
				      "text": "选项2文本（具体描述玩家的行动）",
				      "type": "ai",
				      "nextSceneId": null
				    }
				  ]
				}
				
				**格式要求**：
				1. 生成2个选项
				2. 每个选项要具体、有代入感（不要用"让AI生成"这种元语言）
				3. 选项要符合剧情逻辑，推动故事发展
				4. type统一为"ai"，nextSceneId为null
				5. 不要包含markdown代码块标记
				
				示例（好的选项）：
				✅ "推开那扇古老的木门"
				✅ "向管家询问庄园的历史"
				✅ "查看手中的邀请函背面"
				
				示例（不好的选项）：
				❌ "让AI帮我想一个选择"
				❌ "继续剧情"
				❌ "下一步"
				
				""", previousStory, currentStory);
	}
}

