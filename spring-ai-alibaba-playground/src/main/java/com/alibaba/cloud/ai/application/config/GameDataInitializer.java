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

import com.alibaba.cloud.ai.application.entity.game.Scene;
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

		if (sceneRepository.count() > 0) {
			log.info("数据库中已存在场景数据，跳过初始化");
			return;
		}

		log.info("开始初始化游戏场景数据...");
		initializeScenes();
		log.info("游戏场景数据初始化完成！");
	}

	private void initializeScenes() {
		// 第1幕：开场
		Scene scene1 = new Scene();
		scene1.setSceneId(1);
		scene1.setTitle("神秘的邀请函");
		scene1.setContent("""
				你是一名刚刚大学毕业的年轻人，正在寻找人生的方向。
				某天，你收到了一封神秘的邀请函，邀请你前往一座古老的庄园参加一场特殊的聚会。
				邀请函上写着："来吧，这里有你一直在寻找的答案。"
				
				你站在家门口，手里拿着这封邀请函，陷入了沉思...
				""");
		
		List<SceneOption> options1 = new ArrayList<>();
		options1.add(new SceneOption("接受邀请，前往庄园", "db", 2));
		options1.add(new SceneOption("让AI帮我想一个其他选择", "ai", null));
		scene1.setOptions(options1);
		scene1.setPreviousSceneIds(new ArrayList<>());
		sceneRepository.save(scene1);

		// 第2幕：抵达庄园
		Scene scene2 = new Scene();
		scene2.setSceneId(2);
		scene2.setTitle("抵达庄园");
		scene2.setContent("""
				你决定接受邀请，驱车来到了郊外的古老庄园。
				庄园笼罩在薄雾中，显得神秘而诱人。一位管家在门口迎接了你。
				
				管家："欢迎您的到来，您是今晚的第五位客人。主人正在大厅等候各位。"
				
				你跟随管家走进庄园，发现大厅中已经有四个人在等待。
				他们看起来都很陌生，但每个人的眼神中都透露出对这场聚会的好奇。
				
				突然，灯光熄灭了...
				""");
		
		List<SceneOption> options2 = new ArrayList<>();
		options2.add(new SceneOption("保持冷静，等待灯光恢复", "db", 3));
		options2.add(new SceneOption("让AI创造一个惊险的剧情", "ai", null));
		scene2.setOptions(options2);
		scene2.setPreviousSceneIds(List.of(1));
		sceneRepository.save(scene2);

		// 第3幕：黑暗中的声音
		Scene scene3 = new Scene();
		scene3.setSceneId(3);
		scene3.setTitle("黑暗中的声音");
		scene3.setContent("""
				你选择保持冷静，站在原地等待。
				
				在黑暗中，一个低沉的声音响起：
				"欢迎来到真相庄园。今晚，你们每个人都将面对自己内心深处的秘密。
				只有通过考验的人，才能获得你们一直在寻找的答案。"
				
				灯光重新亮起，你发现主人并不在大厅中，只有你们五个客人。
				桌子上放着五个信封，每个信封上都写着一个人的名字。
				
				你拿起属于自己的信封...
				""");
		
		List<SceneOption> options3 = new ArrayList<>();
		options3.add(new SceneOption("打开信封查看内容", "db", 4));
		options3.add(new SceneOption("让AI继续编织这个故事", "ai", null));
		scene3.setOptions(options3);
		scene3.setPreviousSceneIds(List.of(2));
		sceneRepository.save(scene3);

		// 第4幕：信封中的秘密
		Scene scene4 = new Scene();
		scene4.setSceneId(4);
		scene4.setTitle("信封中的秘密");
		scene4.setContent("""
				你小心翼翼地打开信封，里面是一封手写的信。
				
				信上写着：
				"你一直想知道父亲失踪的真相，对吗？
				十年前，他也来过这座庄园。
				如果你想找到答案，就继续玩这个游戏。
				第一个线索：去二楼最东边的房间。"
				
				你的心跳加速，这确实是你一直在寻找的答案。
				看向其他四个人，他们的表情也都很震惊，显然每个人的信封里都有关于他们的秘密。
				
				一位女士说："我们应该合作，还是各自行动？"
				""");
		
		List<SceneOption> options4 = new ArrayList<>();
		options4.add(new SceneOption("提议大家合作，一起寻找真相", "db", 5));
		options4.add(new SceneOption("让AI决定接下来的走向", "ai", null));
		scene4.setOptions(options4);
		scene4.setPreviousSceneIds(List.of(3));
		sceneRepository.save(scene4);

		// 第5幕：合作的决定
		Scene scene5 = new Scene();
		scene5.setSceneId(5);
		scene5.setTitle("团队的力量");
		scene5.setContent("""
				你提议："我觉得我们应该合作。这座庄园显然有很多秘密，
				一个人行动太危险了。而且，也许我们每个人的秘密之间有某种联系。"
				
				经过简短的讨论，大家都同意了你的提议。
				你们五个人决定一起行动，先去探索二楼。
				
				当你们来到二楼走廊时，发现有许多房间，每扇门上都有不同的符号。
				最东边的房间门上刻着一个古老的文字："真相"。
				
				你推开门...
				""");
		
		List<SceneOption> options5 = new ArrayList<>();
		options5.add(new SceneOption("继续探索房间", "ai", null));
		options5.add(new SceneOption("让AI创造一个意想不到的转折", "ai", null));
		scene5.setOptions(options5);
		scene5.setPreviousSceneIds(List.of(4));
		sceneRepository.save(scene5);

		log.info("已创建5个示例场景");
	}
}

