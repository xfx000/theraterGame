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

import com.alibaba.cloud.ai.application.entity.game.PlayerState;
import com.alibaba.cloud.ai.application.entity.game.Scene;
import com.alibaba.cloud.ai.application.repository.PlayerStateRepository;
import com.alibaba.cloud.ai.application.repository.SceneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 游戏状态管理服务
 * 负责管理玩家的游戏状态、获取场景数据
 * 
 * @author AI Assistant
 */
@Service
public class GameStateService {

	private static final Logger log = LoggerFactory.getLogger(GameStateService.class);

	private final PlayerStateRepository playerStateRepository;
	private final SceneRepository sceneRepository;

	public GameStateService(PlayerStateRepository playerStateRepository, SceneRepository sceneRepository) {
		this.playerStateRepository = playerStateRepository;
		this.sceneRepository = sceneRepository;
	}

	/**
	 * 获取或创建玩家状态
	 */
	public PlayerState getOrCreatePlayerState(String sessionId) {
		return playerStateRepository.findBySessionId(sessionId)
				.orElseGet(() -> {
					PlayerState newState = new PlayerState(sessionId, 1);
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
	 * 获取玩家的前置剧情（用于AI生成）
	 * 将玩家的剧情历史组合成一个字符串
	 */
	public String getPreviousStory(PlayerState playerState) {
		if (playerState.getStoryHistory() == null || playerState.getStoryHistory().isEmpty()) {
			return "这是游戏的开始。";
		}
		return String.join("\n\n", playerState.getStoryHistory());
	}

	/**
	 * 更新玩家状态：添加剧情和选择
	 */
	public void updatePlayerProgress(PlayerState playerState, String storyContent, 
									  Integer sceneId, String choiceText, String choiceType) {
		playerState.addStory(storyContent);
		playerState.addChoice(new PlayerState.ChoiceRecord(sceneId, choiceText, choiceType));
		playerStateRepository.save(playerState);
	}

}

