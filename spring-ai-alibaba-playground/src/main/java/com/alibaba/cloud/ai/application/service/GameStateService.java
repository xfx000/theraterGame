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

package com.alibaba.cloud.ai.application.service;

import com.alibaba.cloud.ai.application.entity.game.AIGeneratedScene;
import com.alibaba.cloud.ai.application.entity.game.DialogueEvent;
import com.alibaba.cloud.ai.application.entity.game.PlayerChoice;
import com.alibaba.cloud.ai.application.entity.game.PlayerState;
import com.alibaba.cloud.ai.application.entity.game.Scene;
import com.alibaba.cloud.ai.application.entity.game.SceneEvent;
import com.alibaba.cloud.ai.application.entity.game.SceneOption;
import com.alibaba.cloud.ai.application.repository.AIGeneratedSceneRepository;
import com.alibaba.cloud.ai.application.repository.PlayerChoiceRepository;
import com.alibaba.cloud.ai.application.repository.PlayerStateRepository;
import com.alibaba.cloud.ai.application.repository.SceneRepository;
import com.aliyun.credentials.utils.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 游戏状态管理服务
 * 负责管理玩家的游戏状态、获取场景数据、追踪剧情链路
 * 
 * @author AI Assistant
 */
@Service
public class GameStateService {

	private static final Logger log = LoggerFactory.getLogger(GameStateService.class);

	private final PlayerStateRepository playerStateRepository;
	private final SceneRepository sceneRepository;
	private final PlayerChoiceRepository playerChoiceRepository;
	private final AIGeneratedSceneRepository aiSceneRepository;
	private final ChatClient chatClient;

	public GameStateService(PlayerStateRepository playerStateRepository, 
	                        SceneRepository sceneRepository,
	                        PlayerChoiceRepository playerChoiceRepository,
	                        AIGeneratedSceneRepository aiSceneRepository,
	                        ChatClient chatClient) {
		this.playerStateRepository = playerStateRepository;
		this.sceneRepository = sceneRepository;
		this.playerChoiceRepository = playerChoiceRepository;
		this.aiSceneRepository = aiSceneRepository;
		this.chatClient = chatClient;
	}

	/**
	 * 获取或创建玩家状态
	 */
	public PlayerState getOrCreatePlayerState(String sessionId) {
		return playerStateRepository.findBySessionId(sessionId)
				.orElseGet(() -> {
					PlayerState newState = new PlayerState();
					newState.setSessionId(sessionId);
					newState.setCurrentSceneId("1");  // 初始场景ID
					newState.setCreatedAt(LocalDateTime.now());
					newState.setUpdatedAt(LocalDateTime.now());
					return playerStateRepository.save(newState);
				});
	}

	/**
	 * 保存玩家状态
	 */
	public PlayerState savePlayerState(PlayerState playerState) {
		return playerStateRepository.save(playerState);
	}

	/**
	 * 根据场景ID获取场景
	 */
	public Optional<Scene> getSceneBySceneId(Integer sceneId) {
		return sceneRepository.findBySceneId(sceneId);
	}

	/**
	 * 根据场景ID获取AI生成场景
	 */
	public Optional<AIGeneratedScene> getAISceneBySceneId(String sceneId) {
		return aiSceneRepository.findBySceneId(sceneId);
	}

	/**
	 * 获取玩家的前置剧情（新逻辑）
	 * 基于PlayerChoice表追踪剧情链路
	 * 历史场景使用summary，上一场景使用完整content
	 */
	public String getPreviousStory(String sessionId) {
		// 1. 获取所有选择记录
		List<PlayerChoice> choices = playerChoiceRepository
				.findBySessionIdOrderByChoiceOrderAsc(sessionId);
		
		if (choices.isEmpty()) {
			return "这是游戏的开始。";
		}
		
		StringBuilder storyBuilder = new StringBuilder();
		
		// 2. 遍历所有选择，构建前置剧情
		for (int i = 0; i < choices.size(); i++) {
			PlayerChoice choice = choices.get(i);
			String sceneId = choice.getCurrentSceneId();
			String choiceType = choice.getChoiceType();
			
			// 判断是否为最后一个场景
			boolean isLastScene = (i == choices.size() - 1);
			
			// 3. 根据类型查询场景数据
			String sceneText = getSceneText(sceneId, choiceType, isLastScene);
			
			// 4. 拼接剧情
			if (!sceneText.isEmpty()) {
				storyBuilder.append(sceneText);
				if (i < choices.size() - 1) {
					storyBuilder.append("\n\n");
				}
			}
		}
		
		String result = storyBuilder.toString();
		log.info("获取前置剧情，会话: {}, 选择次数: {}, 剧情长度: {}", 
				sessionId, choices.size(), result.length());
		
		return result.isEmpty() ? "这是游戏的开始。" : result;
	}

	/**
	 * 根据场景ID和类型获取场景文本
	 * @param sceneId 场景ID
	 * @param choiceType 选择类型（db或ai）
	 * @param useFullContent 是否使用完整内容（true=完整对话, false=summary）
	 * @return 场景文本
	 */
	private String getSceneText(String sceneId, String choiceType, boolean useFullContent) {
		try {
			if ("db".equals(choiceType)) {
				// 从数据库场景表查询
				Optional<Scene> sceneOpt = sceneRepository.findBySceneId(Integer.parseInt(sceneId));
				if (sceneOpt.isPresent()) {
					Scene scene = sceneOpt.get();
					if (useFullContent) {
						// 使用完整对话文本
						return scene.getFullDialogueText();
					} else {
						// 使用摘要，如果为空则降级到完整对话
						return scene.getSummary() != null ? scene.getSummary() : scene.getFullDialogueText();
					}
				}
			} else {
				// 从AI生成场景表查询
				Optional<AIGeneratedScene> aiSceneOpt = aiSceneRepository.findBySceneId(sceneId);
				if (aiSceneOpt.isPresent()) {
					AIGeneratedScene aiScene = aiSceneOpt.get();
					if (useFullContent) {
						// 使用完整对话文本
						return aiScene.getFullDialogueText();
					} else {
						// 使用摘要，如果为空则降级到完整对话
						return aiScene.getSummary() != null ? aiScene.getSummary() : aiScene.getFullDialogueText();
					}
				}
			}
		} catch (Exception e) {
			log.error("获取场景文本失败，sceneId: {}, type: {}", sceneId, choiceType, e);
		}
		
		return "[场景丢失]";
	}

	/**
	 * 更新玩家进度（新逻辑 - 支持事件列表）
	 * 1. 记录选择到PlayerChoice表
	 * 2. 生成剧情摘要
	 * 3. 如果是AI剧情，保存到AIGeneratedScene表
	 * 4. 更新PlayerState的当前场景
	 */
	public void updatePlayerProgress(
			String sessionId,
			String currentSceneId,
			String choiceText,
			String choiceType,
			String nextSceneId,
			List<SceneEvent> events,  // ✅ 改为事件列表
			List<SceneOption> options) {
		
		try {
			// 1. 计算选择顺序
			long choiceOrder = playerChoiceRepository.countBySessionId(sessionId) + 1;
			
			// 2. 创建选择记录
			PlayerChoice choice = new PlayerChoice();
			choice.setSessionId(sessionId);
			choice.setChoiceOrder((int) choiceOrder);
			choice.setCurrentSceneId(currentSceneId);
			choice.setChoiceText(choiceText);
			choice.setChoiceType(choiceType);
			choice.setNextSceneId(nextSceneId);
			choice.setCreatedAt(LocalDateTime.now());
			playerChoiceRepository.save(choice);
			
			log.info("记录玩家选择：会话={}, 顺序={}, 当前场景={}, 下一场景={}, 类型={}", 
					sessionId, choiceOrder, currentSceneId, nextSceneId, choiceType);
			
			// 3. 生成剧情摘要（从事件列表提取文本）
			String fullText = eventsToText(events);
			String summary = generateSummary(fullText);
			
			// 4. 如果是AI生成剧情，保存到AI场景表
			if ("ai".equals(choiceType)) {
				AIGeneratedScene aiScene = new AIGeneratedScene();
				aiScene.setSceneId(nextSceneId);
				aiScene.setSessionId(sessionId);
				aiScene.setEvents(events);  // ✅ 保存事件列表
				aiScene.setSummary(summary);
				aiScene.setOptions(options);
				aiScene.setPreviousSceneId(currentSceneId);
				aiScene.setCreatedAt(LocalDateTime.now());
				aiSceneRepository.save(aiScene);
				
				log.info("保存AI生成场景：sceneId={}, 事件数={}, 摘要长度={}", 
						nextSceneId, events.size(), summary.length());
			}
			
			// 5. 更新玩家当前场景
			PlayerState playerState = getOrCreatePlayerState(sessionId);
			playerState.setCurrentSceneId(nextSceneId);
			playerState.setUpdatedAt(LocalDateTime.now());
		playerStateRepository.save(playerState);
			
		} catch (Exception e) {
			log.error("更新玩家进度失败", e);
			throw new RuntimeException("更新玩家进度失败", e);
		}
	}

	/**
	 * 将事件列表转换为文本（用于生成摘要）
	 */
	private String eventsToText(List<SceneEvent> events) {
		StringBuilder sb = new StringBuilder();
		for (SceneEvent event : events) {
			if (event instanceof DialogueEvent) {
				DialogueEvent dialogue = (DialogueEvent) event;
				sb.append(dialogue.getSpeaker())
				  .append(": ")
				  .append(dialogue.getContent())
				  .append("\n");
			}
		}
		return sb.toString();
	}

	/**
	 * 生成剧情摘要
	 * 使用AI将完整剧情压缩为简短摘要
	 */
	private String generateSummary(String fullContent) {
		try {
			String prompt = String.format("""
					请将以下剧情内容总结为一句话（50字以内）：
					
					%s
					
					要求：
					1. 只输出摘要文本，不要包含其他内容
					2. 突出核心剧情和关键信息
					3. 不要使用"本段描述了"之类的开头
					""", fullContent);
			
			String summary = chatClient.prompt()
					.user(prompt)
					.call()
					.content();
			
			log.info("生成摘要成功：原文长度={}, 摘要长度={}", fullContent.length(), summary.length());
			return summary.trim();
			
		} catch (Exception e) {
			log.error("生成摘要失败，使用降级方案", e);
			// 降级方案：截取前50个字符
			String fallback = fullContent.length() > 50 
					? fullContent.substring(0, 50) + "..." 
					: fullContent;
			return fallback;
		}
	}

	/**
	 * 重置玩家游戏（清空所有数据）
	 */
	public void resetPlayerGame(String sessionId) {
		// 删除选择记录
		playerChoiceRepository.deleteBySessionId(sessionId);
		// 删除AI生成场景
		aiSceneRepository.deleteBySessionId(sessionId);
		// 重置玩家状态
		playerStateRepository.findBySessionId(sessionId).ifPresent(state -> {
			state.setCurrentSceneId("1");
			state.setUpdatedAt(LocalDateTime.now());
			playerStateRepository.save(state);
		});
		
		log.info("重置玩家游戏：sessionId={}", sessionId);
	}

}

