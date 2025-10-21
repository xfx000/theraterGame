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

/**
 * 玩家选择记录
 * 独立记录每次选择，作为剧情链路追踪的基础
 * 
 * @author AI Assistant
 */
@Entity
@Table(name = "player_choices", 
       indexes = {@Index(columnList = "sessionId, choiceOrder")})
public class PlayerChoice {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/**
	 * 会话ID
	 */
	@Column(nullable = false)
	private String sessionId;

	/**
	 * 选择顺序（第几次选择，从1开始）
	 */
	@Column(nullable = false)
	private Integer choiceOrder;

	/**
	 * 当前场景ID（选择前所在的场景）
	 * 使用String类型，支持DB场景（数字）和AI场景（UUID）
	 */
	@Column(nullable = false)
	private String currentSceneId;

	/**
	 * 选择的选项文本
	 */
	@Column(length = 1000)
	private String choiceText;

	/**
	 * 选择类型：db 或 ai
	 */
	@Column(nullable = false)
	private String choiceType;

	/**
	 * 下一个场景ID（选择后跳转的场景）
	 */
	private String nextSceneId;

	/**
	 * 创建时间
	 */
	private LocalDateTime createdAt;

	public PlayerChoice() {
	}

	public PlayerChoice(String sessionId, Integer choiceOrder, String currentSceneId, 
	                    String choiceText, String choiceType, String nextSceneId) {
		this.sessionId = sessionId;
		this.choiceOrder = choiceOrder;
		this.currentSceneId = currentSceneId;
		this.choiceText = choiceText;
		this.choiceType = choiceType;
		this.nextSceneId = nextSceneId;
		this.createdAt = LocalDateTime.now();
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

	public Integer getChoiceOrder() {
		return choiceOrder;
	}

	public void setChoiceOrder(Integer choiceOrder) {
		this.choiceOrder = choiceOrder;
	}

	public String getCurrentSceneId() {
		return currentSceneId;
	}

	public void setCurrentSceneId(String currentSceneId) {
		this.currentSceneId = currentSceneId;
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

	public String getNextSceneId() {
		return nextSceneId;
	}

	public void setNextSceneId(String nextSceneId) {
		this.nextSceneId = nextSceneId;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

	@Override
	public String toString() {
		return "PlayerChoice{" +
				"id=" + id +
				", sessionId='" + sessionId + '\'' +
				", choiceOrder=" + choiceOrder +
				", currentSceneId='" + currentSceneId + '\'' +
				", choiceText='" + choiceText + '\'' +
				", choiceType='" + choiceType + '\'' +
				", nextSceneId='" + nextSceneId + '\'' +
				", createdAt=" + createdAt +
				'}';
	}
}

