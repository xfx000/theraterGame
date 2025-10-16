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

package com.alibaba.cloud.ai.application.entity.game;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 玩家游戏状态
 * 用于追踪玩家的游戏进度和选择历史
 * 
 * @author AI Assistant
 */
@Entity
@Table(name = "player_states")
public class PlayerState {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/**
	 * 玩家会话ID
	 */
	@Column(unique = true, nullable = false)
	private String sessionId;

	/**
	 * 当前场景ID
	 */
	private Integer currentSceneId;

	/**
	 * 剧情历史（玩家经历过的场景内容）
	 */
	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "player_story_history", joinColumns = @JoinColumn(name = "player_state_id"))
	@Column(name = "story", length = 10000)
	@OrderColumn(name = "story_order")
	private List<String> storyHistory = new ArrayList<>();

	/**
	 * 选择历史（玩家的选择记录）
	 */
	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "player_choice_history", joinColumns = @JoinColumn(name = "player_state_id"))
	@OrderColumn(name = "choice_order")
	private List<ChoiceRecord> choiceHistory = new ArrayList<>();

	public PlayerState() {
	}

	public PlayerState(String sessionId, Integer currentSceneId) {
		this.sessionId = sessionId;
		this.currentSceneId = currentSceneId;
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getSessionId() {
		return sessionId;
	}

	public void setSessionId(String sessionId) {
		this.sessionId = sessionId;
	}

	public Integer getCurrentSceneId() {
		return currentSceneId;
	}

	public void setCurrentSceneId(Integer currentSceneId) {
		this.currentSceneId = currentSceneId;
	}

	public List<String> getStoryHistory() {
		return storyHistory;
	}

	public void setStoryHistory(List<String> storyHistory) {
		this.storyHistory = storyHistory;
	}

	public List<ChoiceRecord> getChoiceHistory() {
		return choiceHistory;
	}

	public void setChoiceHistory(List<ChoiceRecord> choiceHistory) {
		this.choiceHistory = choiceHistory;
	}

	/**
	 * 添加剧情到历史
	 */
	public void addStory(String story) {
		this.storyHistory.add(story);
	}

	/**
	 * 添加选择到历史
	 */
	public void addChoice(ChoiceRecord choice) {
		this.choiceHistory.add(choice);
	}

	/**
	 * 选择记录
	 */
	@Embeddable
	public static class ChoiceRecord {
		@Column(name = "scene_id")
		private Integer sceneId;
		
		@Column(name = "choice_text", length = 1000)
		private String choiceText;
		
		@Column(name = "choice_type")
		private String choiceType;

		public ChoiceRecord() {
		}

		public ChoiceRecord(Integer sceneId, String choiceText, String choiceType) {
			this.sceneId = sceneId;
			this.choiceText = choiceText;
			this.choiceType = choiceType;
		}

		public Integer getSceneId() {
			return sceneId;
		}

		public void setSceneId(Integer sceneId) {
			this.sceneId = sceneId;
		}

		public String getChoiceText() {
			return choiceText;
		}

		public void setChoiceText(String choiceText) {
			this.choiceText = choiceText;
		}

		public String getChoiceType() {
			return choiceType;
		}

		public void setChoiceType(String choiceType) {
			this.choiceType = choiceType;
		}
	}
}

