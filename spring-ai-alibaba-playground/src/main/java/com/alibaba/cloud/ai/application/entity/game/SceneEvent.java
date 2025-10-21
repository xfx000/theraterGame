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

/**
 * 场景事件抽象类
 * speaker为"DM"表示旁白，其他值表示角色对话
 * 
 * @author AI Assistant
 */
@Entity
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "event_type", discriminatorType = DiscriminatorType.STRING)
@Table(name = "scene_events")
public abstract class SceneEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/**
	 * 说话人
	 * - "DM" = 旁白（Dungeon Master）
	 * - 其他 = 角色名
	 */
	@Column(nullable = false)
	private String speaker;

	/**
	 * 事件顺序（用于排序）
	 */
	@Column(name = "event_order")
	private Integer eventOrder;

	public SceneEvent() {
	}

	public SceneEvent(String speaker, Integer eventOrder) {
		this.speaker = speaker;
		this.eventOrder = eventOrder;
	}

	// Getters and Setters
	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getSpeaker() {
		return speaker;
	}

	public void setSpeaker(String speaker) {
		this.speaker = speaker;
	}

	public Integer getEventOrder() {
		return eventOrder;
	}

	public void setEventOrder(Integer eventOrder) {
		this.eventOrder = eventOrder;
	}

	/**
	 * 判断是否为旁白
	 */
	public boolean isNarration() {
		return "DM".equals(speaker);
	}

	@Override
	public String toString() {
		return "SceneEvent{" +
				"id=" + id +
				", speaker='" + speaker + '\'' +
				", eventOrder=" + eventOrder +
				'}';
	}
}

