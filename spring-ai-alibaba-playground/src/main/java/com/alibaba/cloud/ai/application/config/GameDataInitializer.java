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

package com.alibaba.cloud.ai.application.config;

import com.alibaba.cloud.ai.application.entity.game.DialogueEvent;
import com.alibaba.cloud.ai.application.entity.game.Scene;
import com.alibaba.cloud.ai.application.entity.game.SceneEvent;
import com.alibaba.cloud.ai.application.entity.game.SceneOption;
import com.alibaba.cloud.ai.application.repository.SceneRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 游戏数据初始化器
 * 在应用启动时初始化示例场景数据
 * 
 * @author AI Assistant
 */
@Component
public class GameDataInitializer {

	private static final Logger log = LoggerFactory.getLogger(GameDataInitializer.class);

	private final SceneRepository sceneRepository;

	@Value("${game.data.init:false}")
	private boolean initData;

	public GameDataInitializer(SceneRepository sceneRepository) {
		this.sceneRepository = sceneRepository;
	}

	@PostConstruct
	public void init() {
		if (!initData) {
			log.info("游戏数据初始化已禁用，跳过数据初始化");
			return;
		}

		// 检查是否已存在场景1
		if (sceneRepository.findBySceneId(1).isPresent()) {
			log.info("场景1已存在，跳过初始化");
			return;
		}

		log.info("开始初始化第一幕场景数据...");
		initializeFirstScene();
		log.info("第一幕场景初始化完成！");
	}

	/**
	 * 初始化第一幕场景
	 * 使用对话事件结构
	 */
	private void initializeFirstScene() {
		Scene scene1 = new Scene();
		scene1.setSceneId(1);
		scene1.setTitle("神秘的邀请");
		
		// 创建对话事件列表
		List<SceneEvent> events = new ArrayList<>();
		
		// d1: 旁白 - 场景设定
		DialogueEvent d1 = new DialogueEvent(
				"d1",
				"DM",
				"你是一名刚刚大学毕业的年轻人，正在寻找人生的方向。",
				"平静",
				"d2",
				0
		);
		events.add(d1);
		
		// d2: 旁白 - 邀请函
		DialogueEvent d2 = new DialogueEvent(
				"d2",
				"DM",
				"某天，你收到了一封神秘的邀请函，邀请你前往一座古老的庄园参加一场特殊的聚会。",
				"好奇",
				"d3",
				1
		);
		events.add(d2);
		
		// d3: 邀请函内容（可以用"邀请函"作为speaker）
		DialogueEvent d3 = new DialogueEvent(
				"d3",
				"邀请函",
				"来吧，这里有你一直在寻找的答案。",
				"神秘",
				"d4",
				2
		);
		events.add(d3);
		
		// d4: 旁白 - 当前场景
		DialogueEvent d4 = new DialogueEvent(
				"d4",
				"DM",
				"你站在家门口，手里拿着这封邀请函，陷入了沉思...",
				"犹豫",
				null,  // 最后一句
				3
		);
		events.add(d4);
		
		scene1.setEvents(events);
		
		// 设置摘要
		scene1.setSummary("你收到神秘邀请函，决定是否前往古老庄园");
		
		// ✅ 创建选项：只保留一个DB选项，AI选项由aiOptionsGenerate节点动态生成
		List<SceneOption> options = new ArrayList<>();
		options.add(new SceneOption("接受邀请，前往庄园", "db", 2));
		// ❌ 删除写死的AI选项：options.add(new SceneOption("让AI帮我想一个其他选择", "ai", null));
		// ✅ AI选项会在游戏运行时由aiOptionsGenerate节点动态生成
		scene1.setOptions(options);
		
		scene1.setPreviousSceneIds(new ArrayList<>());
		
		sceneRepository.save(scene1);
		
		log.info("✅ 第一幕场景初始化完成");
		log.info("   - 场景ID: 1");
		log.info("   - 标题: {}", scene1.getTitle());
		log.info("   - 对话数: {}", events.size());
		log.info("   - DB选项数: {}", options.size());
		log.info("   - 注意：AI选项会在游戏运行时动态生成");
	}
}

