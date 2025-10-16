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

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * 场景选项
 * 
 * @author AI Assistant
 */
@Embeddable
public class SceneOption {

	/**
	 * 选项文本
	 */
	@Column(name = "option_text", length = 1000)
	private String text;

	/**
	 * 选项类型：db（数据库存储）或 ai（AI生成）
	 */
	@Column(name = "option_type")
	private String type;

	/**
	 * 下一个场景ID（仅当type=db时有效）
	 */
	@Column(name = "next_scene_id")
	private Integer nextSceneId;

	public SceneOption() {
	}

	public SceneOption(String text, String type, Integer nextSceneId) {
		this.text = text;
		this.type = type;
		this.nextSceneId = nextSceneId;
	}

	public String getText() {
		return text;
	}

	public void setText(String text) {
		this.text = text;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public Integer getNextSceneId() {
		return nextSceneId;
	}

	public void setNextSceneId(Integer nextSceneId) {
		this.nextSceneId = nextSceneId;
	}
}

