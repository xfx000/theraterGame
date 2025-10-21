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
 * 玩家游戏状态（简化版）
 * 只保留当前状态，历史记录由PlayerChoice表管理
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
	 * 当前场景ID（使用String类型，支持DB场景和AI场景）
	 */
	private String currentSceneId;

	/**
	 * 创建时间
	 */
	private LocalDateTime createdAt;

	/**
	 * 最后更新时间
	 */
	private LocalDateTime updatedAt;

	public PlayerState() {
	}

	public PlayerState(String sessionId, String currentSceneId) {
		this.sessionId = sessionId;
		this.currentSceneId = currentSceneId;
		this.createdAt = LocalDateTime.now();
		this.updatedAt = LocalDateTime.now();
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

	public String getCurrentSceneId() {
		return currentSceneId;
	}

	public void setCurrentSceneId(String currentSceneId) {
		this.currentSceneId = currentSceneId;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(LocalDateTime updatedAt) {
		this.updatedAt = updatedAt;
	}
}

