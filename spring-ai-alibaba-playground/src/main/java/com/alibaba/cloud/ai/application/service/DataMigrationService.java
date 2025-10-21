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

import com.alibaba.cloud.ai.application.entity.game.Scene;
import com.alibaba.cloud.ai.application.repository.SceneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 数据迁移服务
 * 用于为现有场景生成摘要
 * 
 * @author AI Assistant
 */
@Service
public class DataMigrationService {

	private static final Logger log = LoggerFactory.getLogger(DataMigrationService.class);

	private final SceneRepository sceneRepository;
	private final ChatClient chatClient;

	public DataMigrationService(SceneRepository sceneRepository, ChatClient chatClient) {
		this.sceneRepository = sceneRepository;
		this.chatClient = chatClient;
	}

	/**
	 * 为所有场景生成摘要
	 * 仅处理summary为空的场景
	 */
	@Transactional
	public void generateSummariesForAllScenes() {
		log.info("开始为所有场景生成摘要...");
		
		List<Scene> scenes = sceneRepository.findAll();
		int totalScenes = scenes.size();
		int generatedCount = 0;
		int skippedCount = 0;
		
		for (Scene scene : scenes) {
			if (scene.getSummary() == null || scene.getSummary().trim().isEmpty()) {
				try {
					// 从events提取完整文本
					String fullText = scene.getFullDialogueText();
					if (fullText.isEmpty()) {
						fullText = scene.getTitle(); // 降级到标题
					}
					String summary = generateSummary(fullText);
					scene.setSummary(summary);
					sceneRepository.save(scene);
					generatedCount++;
					log.info("✅ 场景 {} ({}) 生成摘要成功: {}", 
							scene.getSceneId(), scene.getTitle(), summary);
					
					// 避免频繁调用AI，添加短暂延迟
					Thread.sleep(500);
					
				} catch (Exception e) {
					log.error("❌ 场景 {} 生成摘要失败", scene.getSceneId(), e);
				}
			} else {
				skippedCount++;
				log.info("⏭️ 场景 {} 已有摘要，跳过", scene.getSceneId());
			}
		}
		
		log.info("摘要生成完成！总计: {}, 生成: {}, 跳过: {}", 
				totalScenes, generatedCount, skippedCount);
	}

	/**
	 * 为单个场景生成摘要
	 */
	@Transactional
	public void generateSummaryForScene(Integer sceneId) {
		log.info("为场景 {} 生成摘要", sceneId);
		
		sceneRepository.findBySceneId(sceneId).ifPresentOrElse(
			scene -> {
				try {
					String fullText = scene.getFullDialogueText();
					if (fullText.isEmpty()) {
						fullText = scene.getTitle();
					}
					String summary = generateSummary(fullText);
					scene.setSummary(summary);
					sceneRepository.save(scene);
					log.info("✅ 场景 {} 摘要生成成功: {}", sceneId, summary);
				} catch (Exception e) {
					log.error("❌ 场景 {} 摘要生成失败", sceneId, e);
				}
			},
			() -> log.warn("⚠️ 场景 {} 不存在", sceneId)
		);
	}

	/**
	 * 生成剧情摘要
	 */
	private String generateSummary(String fullContent) {
		try {
			String prompt = String.format("""
					请将以下剧情内容总结为一句话（50字以内）：
					
					%s
					
					要求：
					1. 只输出摘要文本，不要包含其他内容
					2. 突出核心剧情和关键信息
					3. 不要使用"本段描述了"之类的开头
					4. 精简凝练，抓住关键点
					""", fullContent);
			
			String summary = chatClient.prompt()
					.user(prompt)
					.call()
					.content();
			
			return summary.trim();
			
		} catch (Exception e) {
			log.error("AI生成摘要失败，使用降级方案", e);
			// 降级方案：截取前50个字符
			return fullContent.length() > 50 
					? fullContent.substring(0, 50) + "..." 
					: fullContent;
		}
	}
}

