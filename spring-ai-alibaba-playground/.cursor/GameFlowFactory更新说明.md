# GameFlowFactory 更新说明

## 需要修改的部分

### 1. DB Story Node

**原代码**（第90-129行）：
```java
NodeAction dbStoryNode = (OverAllState state) -> {
    ...
    gameStateService.updatePlayerProgress(
            sessionId,
            currentSceneId,
            choiceText,
            "db",
            String.valueOf(nextSceneId),
            scene.getContent(),  // ❌ 旧：传递content字符串
            scene.getOptions()
    );
    
    return Map.of(
            "story_content", scene.getContent(),  // ❌ 旧：返回content
            "options", scene.getOptions()
    );
};
```

**新代码**：
```java
NodeAction dbStoryNode = (OverAllState state) -> {
    ...
    gameStateService.updatePlayerProgress(
            sessionId,
            currentSceneId,
            choiceText,
            "db",
            String.valueOf(nextSceneId),
            scene.getEvents(),  // ✅ 新：传递events列表
            scene.getOptions()
    );
    
    return Map.of(
            "events", scene.getEvents(),  // ✅ 新：返回events
            "options", scene.getOptions()
    );
};
```

---

### 2. AI Story Node - Prompt

**新Prompt模板**：
```java
String prompt = String.format("""
你是一位专业的剧本创作大师，正在为一款橙光游戏编写剧情。

前置剧情：
%s

玩家选择：%s

请根据前置剧情和玩家的选择，创作一段精彩的后续剧情，包含对话和旁白。

**重要：严格按照以下JSON格式返回**

{
  "dialogues": [
    {
      "id": "d1",
      "speaker": "DM",
      "content": "旁白内容...",
      "emotion": "平静",
      "next": "d2"
    },
    {
      "id": "d2",
      "speaker": "角色名",
      "content": "对话内容...",
      "emotion": "紧张",
      "next": "d3"
    },
    {
      "id": "d3",
      "speaker": "另一个角色",
      "content": "回应内容...",
      "emotion": "悲伤",
      "next": null
    }
  ],
  "options": [
    {
      "text": "选项1文本",
      "type": "ai",
      "nextSceneId": 5
    },
    {
      "text": "选项2文本",
      "type": "ai",
      "nextSceneId": null
    }
  ]
}

**格式要求**：
1. dialogues数组：包含3-8条对话和旁白
2. 每条对话包含：
   - id: 唯一标识（d1, d2, d3...）
   - speaker: "DM"表示旁白，其他为角色名
   - content: 对话/旁白内容（20-100字）
   - emotion: 情感（平静/紧张/悲伤/愤怒）
   - next: 下一句的id（最后一句为null）
3. 对话要有代入感，情感要符合剧情
4. 旁白用于场景描述，角色对话用于推进剧情
5. 不要包含markdown代码块标记

""", previousStory, choiceText);
```

---

### 3. AI Story Node - 解析逻辑

**新解析代码**：
```java
gameGraph.addNode("aiStoryGenerate", node_async(state -> {
    log.info("========== AI生成节点开始 ==========");
    String previousStory = (String) state.value("previous_story").orElse("这是游戏的开始。");
    String choiceText = (String) state.value("choice_text").orElse("开始冒险");
    String sessionId = (String) state.value("session_id").orElse("default-session");
    
    log.info("前置剧情长度: {}", previousStory.length());
    log.info("玩家选择: {}", choiceText);
    
    try {
        // 1. 调用AI生成（使用新Prompt）
        String aiResult = chatClient.prompt()
                .user(buildNewDialoguePrompt(previousStory, choiceText))
                .call()
                .content();
        
        log.info("AI调用成功，返回内容长度: {}", aiResult != null ? aiResult.length() : 0);
        
        // 2. 清理markdown标记
        String cleanedResult = cleanMarkdown(aiResult);
        
        // 3. 解析JSON
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(cleanedResult);
        
        // 4. 解析对话列表
        List<SceneEvent> events = new ArrayList<>();
        JsonNode dialoguesNode = root.get("dialogues");
        
        if (dialoguesNode != null && dialoguesNode.isArray()) {
            int order = 0;
            for (JsonNode dialogueNode : dialoguesNode) {
                String id = dialogueNode.get("id").asText();
                String speaker = dialogueNode.get("speaker").asText();
                String content = dialogueNode.get("content").asText();
                String emotion = dialogueNode.has("emotion") ? 
                        dialogueNode.get("emotion").asText() : "平静";
                String next = dialogueNode.has("next") && !dialogueNode.get("next").isNull() 
                        ? dialogueNode.get("next").asText() : null;
                
                DialogueEvent event = new DialogueEvent(
                        id, speaker, content, emotion, next, order++
                );
                events.add(event);
            }
        }
        
        log.info("解析对话成功 - 对话数: {}", events.size());
        
        // 5. 解析选项
        List<SceneOption> options = new ArrayList<>();
        JsonNode optionsNode = root.get("options");
        
        if (optionsNode != null && optionsNode.isArray()) {
            for (JsonNode optionNode : optionsNode) {
                String text = optionNode.get("text").asText();
                String type = optionNode.get("type").asText();
                Integer nextSceneId = optionNode.has("nextSceneId") && 
                        !optionNode.get("nextSceneId").isNull()
                        ? optionNode.get("nextSceneId").asInt() : null;
                options.add(new SceneOption(text, type, nextSceneId));
            }
        }
        
        log.info("解析选项成功 - 选项数: {}", options.size());
        
        // 6. 生成UUID和更新进度
        String aiSceneId = "ai_scene_" + UUID.randomUUID().toString();
        var playerState = gameStateService.getOrCreatePlayerState(sessionId);
        String currentSceneId = playerState.getCurrentSceneId();
        
        gameStateService.updatePlayerProgress(
                sessionId,
                currentSceneId,
                choiceText,
                "ai",
                aiSceneId,
                events,   // ✅ 传递事件列表
                options
        );
        
        return Map.of(
                "events", events,      // ✅ 返回events
                "options", options
        );
        
    } catch (Exception e) {
        log.error("AI生成剧情失败", e);
        return Map.of(
                "events", new ArrayList<>(),
                "options", new ArrayList<>()
        );
    }
}));

// 辅助方法：清理markdown标记
private static String cleanMarkdown(String aiResult) {
    String cleaned = aiResult.trim();
    if (cleaned.startsWith("```json")) {
        cleaned = cleaned.replaceFirst("^```json", "").trim();
    }
    if (cleaned.startsWith("```")) {
        cleaned = cleaned.replaceFirst("^```", "").trim();
    }
    if (cleaned.endsWith("```")) {
        cleaned = cleaned.replaceAll("```$", "").trim();
    }
    return cleaned;
}

// 辅助方法：构建新Prompt
private static String buildNewDialoguePrompt(String previousStory, String choiceText) {
    return String.format("""
你是一位专业的剧本创作大师，正在为一款橙光游戏编写剧情。

前置剧情：
%s

玩家选择：%s

请根据前置剧情和玩家的选择，创作一段精彩的后续剧情，包含对话和旁白。

**重要：严格按照以下JSON格式返回**

{
  "dialogues": [
    {
      "id": "d1",
      "speaker": "DM",
      "content": "旁白内容...",
      "emotion": "平静",
      "next": "d2"
    },
    {
      "id": "d2",
      "speaker": "角色名",
      "content": "对话内容...",
      "emotion": "紧张",
      "next": "d3"
    }
  ],
  "options": [
    {
      "text": "选项1文本",
      "type": "db",
      "nextSceneId": 5
    },
    {
      "text": "选项2文本",
      "type": "ai",
      "nextSceneId": null
    }
  ]
}

**格式要求**：
1. dialogues数组：包含3-8条对话和旁白
2. 每条对话：id, speaker, content, emotion, next
3. speaker为"DM"表示旁白，其他为角色名
4. emotion: 平静/紧张/悲伤/愤怒
5. 不要包含markdown代码块标记

""", previousStory, choiceText);
}
```

---

## 完整修改清单

1. ✅ 修改 dbStoryNode - 传递和返回events
2. ✅ 修改 aiStoryNode - 新Prompt模板
3. ✅ 修改 aiStoryNode - 解析dialogues数组
4. ✅ 修改 aiStoryNode - 创建DialogueEvent对象
5. ✅ 修改 updatePlayerProgress调用 - 传递events
6. ✅ 修改返回值 - "events"替代"story_content"

## 需要导入的类

在GameFlowFactory.java顶部添加：
```java
import com.alibaba.cloud.ai.application.entity.game.SceneEvent;
import com.alibaba.cloud.ai.application.entity.game.DialogueEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.UUID;
```

## 测试验证

修改完成后，测试：
1. DB路径 - 确认events字段正确返回
2. AI路径 - 确认dialogues正确解析为DialogueEvent
3. 混合路径 - 确认DB和AI可以无缝切换

