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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * AI生成场景
 * 存储AI动态生成的剧情，结构与Scene保持一致
 * 
 * @author AI Assistant
 */
@Entity
@Table(name = "ai_generated_scenes")
public class AIGeneratedScene {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/**
	 * 场景唯一标识（使用UUID）
	 * 例如：ai_scene_uuid123456
	 */
	@Column(unique = true, nullable = false)
	private String sceneId;

	/**
	 * 所属会话（AI生成的场景是会话专属的）
	 */
	@Column(nullable = false)
	private String sessionId;

	/**
	 * 事件列表（对话序列）
	 * 替代原有的content字段，支持结构化对话
	 */
	@OneToMany(cascade = CascadeType.ALL, fetch = FetchType.EAGER, orphanRemoval = true)
	@JoinColumn(name = "ai_scene_table_id")
	@OrderBy("eventOrder ASC")
	private List<SceneEvent> events = new ArrayList<>();

	/**
	 * 剧情摘要（精简版，用于前置剧情拼接）
	 */
	@Column(length = 500)
	private String summary;

	/**
	 * 选项列表
	 */
	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "ai_scene_options", 
	                 joinColumns = @JoinColumn(name = "ai_scene_id"))
	@OrderColumn(name = "option_order")
	private List<SceneOption> options;

	/**
	 * 前置场景ID（来源场景）
	 */
	private String previousSceneId;

	/**
	 * 创建时间
	 */
	private LocalDateTime createdAt;

	public AIGeneratedScene() {
		this.events = new ArrayList<>();
	}

	public AIGeneratedScene(String sceneId, String sessionId, List<SceneEvent> events,
	                        String summary, List<SceneOption> options, String previousSceneId) {
		this.sceneId = sceneId;
		this.sessionId = sessionId;
		this.events = events != null ? events : new ArrayList<>();
		this.summary = summary;
		this.options = options;
		this.previousSceneId = previousSceneId;
		this.createdAt = LocalDateTime.now();
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getSceneId() {
		return sceneId;
	}

	public void setSceneId(String sceneId) {
		this.sceneId = sceneId;
	}

	public String getSessionId() {
		return sessionId;
	}

	public void setSessionId(String sessionId) {
		this.sessionId = sessionId;
	}

	public List<SceneEvent> getEvents() {
		return events;
	}

	public void setEvents(List<SceneEvent> events) {
		this.events = events;
	}

	/**
	 * 添加事件
	 */
	public void addEvent(SceneEvent event) {
		this.events.add(event);
	}

	/**
	 * 获取完整对话文本（用于生成摘要或前置剧情）
	 */
	public String getFullDialogueText() {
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

	public String getSummary() {
		return summary;
	}

	public void setSummary(String summary) {
		this.summary = summary;
	}

	public List<SceneOption> getOptions() {
		return options;
	}

	public void setOptions(List<SceneOption> options) {
		this.options = options;
	}

	public String getPreviousSceneId() {
		return previousSceneId;
	}

	public void setPreviousSceneId(String previousSceneId) {
		this.previousSceneId = previousSceneId;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

	@Override
	public String toString() {
		return "AIGeneratedScene{" +
				"id=" + id +
				", sceneId='" + sceneId + '\'' +
				", sessionId='" + sessionId + '\'' +
				", summary='" + summary + '\'' +
				", previousSceneId='" + previousSceneId + '\'' +
				", createdAt=" + createdAt +
				'}';
	}
}

