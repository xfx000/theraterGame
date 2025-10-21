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
 * 对话事件
 * 表示游戏中的一句对话或旁白
 * 
 * @author AI Assistant
 */
@Entity
@DiscriminatorValue("DIALOGUE")
public class DialogueEvent extends SceneEvent {

	/**
	 * 对话唯一标识（用于构建对话链）
	 */
	@Column(name = "dialogue_id")
	private String dialogueId;

	/**
	 * 对话内容
	 */
	@Column(length = 2000)
	private String content;

	/**
	 * 情感状态：平静/紧张/悲伤/愤怒等
	 */
	@Column(length = 50)
	private String emotion;

	/**
	 * 下一句对话ID（构建有序链）
	 */
	@Column(name = "next_dialogue_id")
	private String nextDialogueId;

	public DialogueEvent() {
		super();
	}

	public DialogueEvent(String dialogueId, String speaker, String content, 
	                     String emotion, String nextDialogueId, Integer eventOrder) {
		super(speaker, eventOrder);
		this.dialogueId = dialogueId;
		this.content = content;
		this.emotion = emotion;
		this.nextDialogueId = nextDialogueId;
	}

	// Getters and Setters
	public String getDialogueId() {
		return dialogueId;
	}

	public void setDialogueId(String dialogueId) {
		this.dialogueId = dialogueId;
	}

	public String getContent() {
		return content;
	}

	public void setContent(String content) {
		this.content = content;
	}

	public String getEmotion() {
		return emotion;
	}

	public void setEmotion(String emotion) {
		this.emotion = emotion;
	}

	public String getNextDialogueId() {
		return nextDialogueId;
	}

	public void setNextDialogueId(String nextDialogueId) {
		this.nextDialogueId = nextDialogueId;
	}

	@Override
	public String toString() {
		return "DialogueEvent{" +
				"dialogueId='" + dialogueId + '\'' +
				", speaker='" + getSpeaker() + '\'' +
				", content='" + content + '\'' +
				", emotion='" + emotion + '\'' +
				", nextDialogueId='" + nextDialogueId + '\'' +
				", eventOrder=" + getEventOrder() +
				'}';
	}
}

