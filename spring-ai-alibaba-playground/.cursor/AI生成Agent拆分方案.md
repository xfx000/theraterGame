# AI生成Agent拆分方案

## 问题分析

### 当前问题
1. 第一幕的第二个选项"让AI帮我想一个其他选择"是**写死的文本**，不够灵活
2. AI生成节点同时生成**剧情+选项**，耦合度高
3. 无法为DB路径的场景动态生成AI选项

### 改造目标
1. **拆分AI生成为两个独立Agent**：
   - **剧情生成Agent（aiStoryGenerate）**：只生成对话事件（dialogues）
   - **选项生成Agent（aiOptionsGenerate）**：只生成选项（options）

2. **流程改造**：
   - 剧情生成 → 选项生成
   - 选项生成的输入：**前置剧情 + 当前剧情**

3. **DB路径也支持AI选项生成**：
   - DB场景可以配置"是否需要AI生成额外选项"

---

## 新架构设计

### 1. 工作流节点

```
START
  ↓
routing (路由Agent)
  ↓
stateManagement (状态管理Agent)
  ↓
[条件分支]
  ├─→ dbStory (DB剧情)
  │     ↓
  │   aiOptionsGenerate (选项生成)
  │     ↓
  │   answer (返回)
  │
  └─→ aiStoryGenerate (AI剧情)
        ↓
      aiOptionsGenerate (选项生成)
        ↓
      answer (返回)
```

### 2. 节点详细说明

#### aiStoryGenerate（剧情生成Agent）

**输入**：
- `previous_story`：前置剧情
- `choice_text`：玩家选择
- `session_id`：会话ID

**输出**：
- `ai_events`：生成的对话事件列表（List<SceneEvent>）

**Prompt模板**：
```
你是一位专业的剧本创作大师，正在为一款橙光游戏编写剧情。

前置剧情：
{previous_story}

玩家选择：{choice_text}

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
      "next": null
    }
  ]
}

**格式要求**：
1. 只返回dialogues数组，不要生成options
2. 包含3-8条对话和旁白
3. speaker为"DM"表示旁白，其他为角色名
4. emotion: 平静/紧张/悲伤/愤怒
5. 最后一句的next为null
```

---

#### aiOptionsGenerate（选项生成Agent）

**输入**：
- `previous_story`：前置剧情
- `current_story`：当前剧情（AI生成或DB读取）
- `events`：当前场景的事件列表

**输出**：
- `options`：生成的选项列表（List<SceneOption>）

**Prompt模板**：
```
你是一位专业的游戏策划师，正在为橙光游戏设计选项。

前置剧情：
{previous_story}

当前剧情：
{current_story}

请根据当前剧情的发展，设计2-4个后续选项。

**重要：严格按照以下JSON格式返回**

{
  "options": [
    {
      "text": "选项1文本（具体描述玩家的行动）",
      "type": "ai",
      "nextSceneId": null
    },
    {
      "text": "选项2文本（具体描述玩家的行动）",
      "type": "ai",
      "nextSceneId": null
    }
  ]
}

**格式要求**：
1. 生成2-4个选项
2. 每个选项要具体、有代入感（不要用"让AI生成"这种元语言）
3. 选项要符合剧情逻辑，推动故事发展
4. type统一为"ai"，nextSceneId为null
5. 不要包含markdown代码块标记

示例（好的选项）：
✅ "推开那扇古老的木门"
✅ "向管家询问庄园的历史"
✅ "查看手中的邀请函背面"

示例（不好的选项）：
❌ "让AI帮我想一个选择"
❌ "继续剧情"
❌ "下一步"
```

---

### 3. State字段扩展

在`KeyStrategyFactory`中添加新字段：

```java
KeyStrategyFactory keyStrategyFactory = new KeyStrategyFactoryBuilder()
    .addPatternStrategy("session_id", new ReplaceStrategy())
    .addPatternStrategy("choice_type", new ReplaceStrategy())
    .addPatternStrategy("choice_text", new ReplaceStrategy())
    .addPatternStrategy("next_scene_id", new ReplaceStrategy())
    .addPatternStrategy("previous_story", new ReplaceStrategy())
    .addPatternStrategy("current_story", new ReplaceStrategy())  // ✅ 新增：当前剧情文本
    .addPatternStrategy("events", new ReplaceStrategy())         // ✅ 新增：事件列表
    .addPatternStrategy("options", new ReplaceStrategy())
    .addPatternStrategy("answer", new ReplaceStrategy())
    .build();
```

---

## 代码实现

### 1. 修改dbStoryNode

**修改前**：
```java
NodeAction dbStoryNode = (OverAllState state) -> {
    // ... 获取场景 ...
    gameStateService.updatePlayerProgress(..., scene.getEvents(), scene.getOptions());
    
    return Map.of(
        "events", scene.getEvents(),
        "options", scene.getOptions()  // ❌ 直接返回DB选项
    );
};
```

**修改后**：
```java
NodeAction dbStoryNode = (OverAllState state) -> {
    // ... 获取场景 ...
    
    // ✅ 先更新进度（不传options）
    gameStateService.updatePlayerProgress(
        sessionId, currentSceneId, choiceText, "db", 
        String.valueOf(nextSceneId), scene.getEvents(), 
        scene.getOptions()  // 这里暂时传入DB选项，后续会被AI选项覆盖
    );
    
    // ✅ 返回events和当前剧情文本，供选项生成使用
    String currentStory = scene.getFullDialogueText();
    
    return Map.of(
        "events", scene.getEvents(),
        "current_story", currentStory  // ✅ 传递给选项生成Agent
    );
};
```

---

### 2. 修改aiStoryGenerate节点

**修改后**：
```java
gameGraph.addNode("aiStoryGenerate", node_async(state -> {
    log.info("========== AI剧情生成节点开始 ==========");
    String previousStory = (String) state.value("previous_story").orElse("这是游戏的开始。");
    String choiceText = (String) state.value("choice_text").orElse("开始冒险");
    String sessionId = (String) state.value("session_id").orElse("default-session");
    
    try {
        // ✅ 新Prompt：只生成dialogues
        String prompt = buildStoryPrompt(previousStory, choiceText);
        
        String aiResult = chatClient.prompt()
                .user(prompt)
                .call()
                .content();
        
        // 清理和解析JSON
        String cleanedResult = cleanMarkdown(aiResult);
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(cleanedResult);
        
        // ✅ 只解析dialogues
        List<SceneEvent> events = parseDialogues(root);
        
        log.info("AI剧情生成成功 - 对话数: {}", events.size());
        
        // ✅ 生成当前剧情文本（用于选项生成）
        String currentStory = eventsToText(events);
        
        // ⚠️ 注意：此时不更新数据库，等选项生成后再更新
        
        return Map.of(
            "events", events,
            "current_story", currentStory  // ✅ 传递给选项生成Agent
        );
        
    } catch (Exception e) {
        log.error("AI剧情生成失败", e);
        return Map.of(
            "events", new ArrayList<>(),
            "current_story", ""
        );
    }
}));

// 辅助方法：构建剧情生成Prompt
private static String buildStoryPrompt(String previousStory, String choiceText) {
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
              "next": null
            }
          ]
        }
        
        **格式要求**：
        1. 只返回dialogues数组，不要生成options
        2. 包含3-8条对话和旁白
        3. speaker为"DM"表示旁白，其他为角色名
        4. emotion: 平静/紧张/悲伤/愤怒
        5. 最后一句的next为null
        6. 不要包含markdown代码块标记
        
        """, previousStory, choiceText);
}

// 辅助方法：将events转换为文本
private static String eventsToText(List<SceneEvent> events) {
    StringBuilder sb = new StringBuilder();
    for (SceneEvent event : events) {
        if (event instanceof DialogueEvent de) {
            sb.append(de.getSpeaker()).append(": ").append(de.getContent()).append("\n");
        }
    }
    return sb.toString();
}
```

---

### 3. 新增aiOptionsGenerate节点

```java
gameGraph.addNode("aiOptionsGenerate", node_async(state -> {
    log.info("========== AI选项生成节点开始 ==========");
    String previousStory = (String) state.value("previous_story").orElse("");
    String currentStory = (String) state.value("current_story").orElse("");
    List<SceneEvent> events = (List<SceneEvent>) state.value("events")
            .orElse(new ArrayList<>());
    String sessionId = (String) state.value("session_id").orElse("default-session");
    String choiceType = (String) state.value("choice_type").orElse("ai");
    
    try {
        // ✅ 构建选项生成Prompt
        String prompt = buildOptionsPrompt(previousStory, currentStory);
        
        String aiResult = chatClient.prompt()
                .user(prompt)
                .call()
                .content();
        
        // 清理和解析JSON
        String cleanedResult = cleanMarkdown(aiResult);
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(cleanedResult);
        
        // ✅ 解析options
        List<SceneOption> options = parseOptions(root);
        
        log.info("AI选项生成成功 - 选项数: {}", options.size());
        
        // ✅ 此时更新数据库（包含events和options）
        if (choiceType.equals("ai")) {
            String aiSceneId = "ai_scene_" + UUID.randomUUID().toString();
            var playerState = gameStateService.getOrCreatePlayerState(sessionId);
            String currentSceneId = playerState.getCurrentSceneId();
            String choiceText = (String) state.value("choice_text").orElse("");
            
            gameStateService.updatePlayerProgress(
                sessionId,
                currentSceneId,
                choiceText,
                "ai",
                aiSceneId,
                events,
                options  // ✅ AI生成的选项
            );
        }
        
        return Map.of(
            "events", events,
            "options", options  // ✅ 返回AI生成的选项
        );
        
    } catch (Exception e) {
        log.error("AI选项生成失败", e);
        return Map.of(
            "events", events,
            "options", new ArrayList<>()
        );
    }
}));

// 辅助方法：构建选项生成Prompt
private static String buildOptionsPrompt(String previousStory, String currentStory) {
    return String.format("""
        你是一位专业的游戏策划师，正在为橙光游戏设计选项。
        
        前置剧情：
        %s
        
        当前剧情：
        %s
        
        请根据当前剧情的发展，设计2-4个后续选项。
        
        **重要：严格按照以下JSON格式返回**
        
        {
          "options": [
            {
              "text": "选项1文本（具体描述玩家的行动）",
              "type": "ai",
              "nextSceneId": null
            },
            {
              "text": "选项2文本（具体描述玩家的行动）",
              "type": "ai",
              "nextSceneId": null
            }
          ]
        }
        
        **格式要求**：
        1. 生成2-4个选项
        2. 每个选项要具体、有代入感（不要用"让AI生成"这种元语言）
        3. 选项要符合剧情逻辑，推动故事发展
        4. type统一为"ai"，nextSceneId为null
        5. 不要包含markdown代码块标记
        
        示例（好的选项）：
        ✅ "推开那扇古老的木门"
        ✅ "向管家询问庄园的历史"
        ✅ "查看手中的邀请函背面"
        
        示例（不好的选项）：
        ❌ "让AI帮我想一个选择"
        ❌ "继续剧情"
        ❌ "下一步"
        
        """, previousStory, currentStory);
}

// 辅助方法：解析选项
private static List<SceneOption> parseOptions(JsonNode root) {
    List<SceneOption> options = new ArrayList<>();
    JsonNode optionsNode = root.get("options");
    
    if (optionsNode != null && optionsNode.isArray()) {
        for (JsonNode optionNode : optionsNode) {
            String text = optionNode.get("text").asText();
            String type = optionNode.has("type") ? optionNode.get("type").asText() : "ai";
            Integer nextSceneId = optionNode.has("nextSceneId") && !optionNode.get("nextSceneId").isNull()
                    ? optionNode.get("nextSceneId").asInt() : null;
            options.add(new SceneOption(text, type, nextSceneId));
        }
    }
    
    return options;
}
```

---

### 4. 修改边（Edges）

```java
// Routing之后都先去StateManagement
gameGraph.addEdge("routing", "stateManagement");

// StateManagement之后根据choice_type分支
gameGraph.addConditionalEdges(
    "stateManagement",
    edge_async(state -> {
        String choiceType = (String) state.value("choice_type").orElse("db");
        return "db".equals(choiceType) ? "dbStory" : "aiStoryGenerate";
    }),
    Map.of(
        "dbStory", "dbStory",
        "aiStoryGenerate", "aiStoryGenerate"
    )
);

// ✅ DB路径和AI路径都流向选项生成
gameGraph.addEdge("dbStory", "aiOptionsGenerate");
gameGraph.addEdge("aiStoryGenerate", "aiOptionsGenerate");

// ✅ 选项生成后流向answer
gameGraph.addEdge("aiOptionsGenerate", "answer");

// 设置入口和出口
gameGraph.setEntryPoint("routing");
gameGraph.setFinishPoint("answer");
```

---

## 第一幕初始化改造

### GameDataInitializer修改

```java
private void initializeFirstScene() {
    Scene scene1 = new Scene();
    scene1.setSceneId(1);
    scene1.setTitle("神秘的邀请");
    
    // 创建对话事件列表（保持不变）
    List<SceneEvent> events = new ArrayList<>();
    // ... 添加d1, d2, d3, d4 ...
    
    scene1.setEvents(events);
    scene1.setSummary("你收到神秘邀请函，决定是否前往古老庄园");
    
    // ✅ 修改：只保留一个DB选项，AI选项由aiOptionsGenerate生成
    List<SceneOption> options = new ArrayList<>();
    options.add(new SceneOption("接受邀请，前往庄园", "db", 2));
    // ❌ 删除：options.add(new SceneOption("让AI帮我想一个其他选择", "ai", null));
    
    scene1.setOptions(options);
    scene1.setPreviousSceneIds(new ArrayList<>());
    
    sceneRepository.save(scene1);
    
    log.info("✅ 第一幕场景初始化完成");
}
```

**注意**：第一幕开始时，如果玩家选择了DB选项，进入场景2后，场景2也可以配置AI选项生成。

---

## 完整修改清单

### 1. GameFlowFactory.java
- ✅ 添加 `current_story` 到 `KeyStrategyFactory`
- ✅ 添加 `events` 到 `KeyStrategyFactory`
- ✅ 修改 `dbStoryNode`：返回 `current_story`
- ✅ 修改 `aiStoryGenerate`：只生成dialogues，返回 `current_story`
- ✅ 新增 `aiOptionsGenerate` 节点
- ✅ 新增辅助方法：`buildStoryPrompt()`, `buildOptionsPrompt()`, `parseOptions()`, `eventsToText()`
- ✅ 修改边（Edges）：所有路径都流向 `aiOptionsGenerate`

### 2. GameDataInitializer.java
- ✅ 删除第一幕的AI选项（交由AI生成）

### 3. GameStateService.java（可选优化）
- 考虑是否需要修改 `updatePlayerProgress` 的调用时机

---

## 预期效果

### 场景1开始游戏
1. 玩家看到第一幕剧情（4个对话事件）
2. 玩家看到AI生成的2-4个选项（具体的、有代入感的）
3. 不再出现"让AI帮我想一个选择"这种元语言

### 选择DB选项 → 场景2
1. 读取场景2的剧情（events）
2. AI根据场景2的内容生成新的选项

### 选择AI选项
1. AI生成新剧情（events）
2. AI根据生成的剧情再生成新选项

---

## 测试验证

### 1. 测试第一幕
```bash
GET /game/start?sessionId=test1

# 期望返回：
{
  "events": [...],  # 4个对话事件
  "options": [      # AI生成的2-4个具体选项
    {"text": "推开门走进庄园", "type": "ai", ...},
    {"text": "把邀请函撕碎", "type": "ai", ...}
  ]
}
```

### 2. 测试AI路径
```bash
POST /game/choice
{
  "sessionId": "test1",
  "choiceText": "推开门走进庄园"
}

# 应触发：
# 1. aiStoryGenerate → 生成新剧情
# 2. aiOptionsGenerate → 生成新选项
```

### 3. 测试DB路径
```bash
POST /game/choice
{
  "sessionId": "test2",
  "choiceText": "接受邀请，前往庄园"
}

# 应触发：
# 1. dbStory → 读取场景2
# 2. aiOptionsGenerate → 为场景2生成选项
```

---

## 注意事项

1. **AI选项生成的成本**：
   - 每次都调用AI生成选项会增加API成本
   - 可以考虑缓存机制（相同剧情返回相同选项）

2. **选项质量控制**：
   - 需要在Prompt中严格要求选项的具体性和代入感
   - 可以考虑后处理过滤掉不合格的选项

3. **流程优化**：
   - 如果DB场景已经有很好的选项，可以配置"跳过AI选项生成"
   - 添加字段 `scene.enableAIOptions` 控制是否生成AI选项

4. **并发考虑**：
   - 剧情生成和选项生成是串行的（选项依赖剧情）
   - 无法并行优化，但可以优化Prompt长度减少响应时间

