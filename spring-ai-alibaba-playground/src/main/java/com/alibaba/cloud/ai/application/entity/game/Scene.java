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
 * 橙光游戏场景实体类
 * 存储剧本的每一幕剧情
 * 
 * @author AI Assistant
 */
@Entity
@Table(name = "scenes")
public class Scene {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/**
	 * 场景ID（第几幕，1-20）
	 */
	@Column(unique = true, nullable = false)
	private Integer sceneId;

	/**
	 * 场景标题
	 */
	@Column(length = 500)
	private String title;

	/**
	 * 事件列表（对话序列）
	 * 替代原有的content字段，支持结构化对话
	 */
	@OneToMany(cascade = CascadeType.ALL, fetch = FetchType.EAGER, orphanRemoval = true)
	@JoinColumn(name = "scene_table_id")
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
	@CollectionTable(name = "scene_options", joinColumns = @JoinColumn(name = "scene_id"))
	@OrderColumn(name = "option_order")
	private List<SceneOption> options;

	/**
	 * 前置场景ID列表（用于追踪剧情路径）
	 */
	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "scene_previous_ids", joinColumns = @JoinColumn(name = "scene_id"))
	@Column(name = "previous_scene_id")
	@OrderColumn(name = "previous_order")
	private List<Integer> previousSceneIds;

	public Scene() {
		this.events = new ArrayList<>();
	}

	public Scene(Integer sceneId, String title, List<SceneEvent> events, List<SceneOption> options, List<Integer> previousSceneIds) {
		this.sceneId = sceneId;
		this.title = title;
		this.events = events != null ? events : new ArrayList<>();
		this.options = options;
		this.previousSceneIds = previousSceneIds;
	}

	public Scene(Integer sceneId, String title, List<SceneEvent> events, String summary, List<SceneOption> options, List<Integer> previousSceneIds) {
		this.sceneId = sceneId;
		this.title = title;
		this.events = events != null ? events : new ArrayList<>();
		this.summary = summary;
		this.options = options;
		this.previousSceneIds = previousSceneIds;
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Integer getSceneId() {
		return sceneId;
	}

	public void setSceneId(Integer sceneId) {
		this.sceneId = sceneId;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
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
	 * 获取完整的对话文本（用于生成摘要或前置剧情）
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

	public List<Integer> getPreviousSceneIds() {
		return previousSceneIds;
	}

	public void setPreviousSceneIds(List<Integer> previousSceneIds) {
		this.previousSceneIds = previousSceneIds;
	}
}

