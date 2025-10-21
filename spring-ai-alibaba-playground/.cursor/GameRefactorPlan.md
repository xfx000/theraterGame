# AI橙光游戏系统 - 改造方案

## 改造目标

1. **独立的玩家选择记录表**：记录每次选择，作为剧情链路追踪的基础
2. **AI生成剧情独立存储**：创建专门的表存储AI生成的场景
3. **剧情摘要机制**：为每个场景（DB/AI）生成并存储摘要
4. **优化前置剧情拼接**：历史场景使用摘要 + 上一场景使用完整content

---

## 一、数据模型改造

### 1.1 新增：PlayerChoice（玩家选择记录表）

**目的**：独立记录每次选择，作为剧情链路的核心追踪数据

```java
@Entity
@Table(name = "player_choices")
public class PlayerChoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    // 会话ID
    @Column(nullable = false)
    private String sessionId;
    
    // 选择顺序（第几次选择）
    @Column(nullable = false)
    private Integer choiceOrder;
    
    // 当前场景ID（选择前所在的场景）
    @Column(nullable = false)
    private String currentSceneId;  // 改为String，支持AI生成的ID
    
    // 选择的选项文本
    @Column(length = 1000)
    private String choiceText;
    
    // 选择类型：db 或 ai
    @Column(nullable = false)
    private String choiceType;
    
    // 下一个场景ID（选择后跳转的场景）
    private String nextSceneId;  // 改为String
    
    // 创建时间
    private LocalDateTime createdAt;
    
    // 索引：快速查询某个会话的所有选择
    @Index(columnList = "sessionId, choiceOrder")
}
```

**关键字段说明**：
- `sessionId + choiceOrder`：唯一确定某次选择
- `currentSceneId`：选择前所在场景（用于回溯）
- `nextSceneId`：选择后进入的场景
- `choiceType`：决定去查 scenes 还是 ai_generated_scenes

---

### 1.2 新增：AIGeneratedScene（AI生成场景表）

**目的**：存储AI动态生成的剧情，结构与Scene保持一致

```java
@Entity
@Table(name = "ai_generated_scenes")
public class AIGeneratedScene {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    // 场景唯一标识（使用UUID）
    @Column(unique = true, nullable = false)
    private String sceneId;  // 例如：ai_scene_uuid123456
    
    // 所属会话（AI生成的场景是会话专属的）
    @Column(nullable = false)
    private String sessionId;
    
    // 剧情内容（完整版）
    @Column(length = 10000)
    private String content;
    
    // 剧情摘要（精简版，用于前置剧情拼接）
    @Column(length = 500)
    private String summary;
    
    // 选项列表
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ai_scene_options", 
                     joinColumns = @JoinColumn(name = "scene_id"))
    private List<SceneOption> options;
    
    // 创建时间
    private LocalDateTime createdAt;
    
    // 前置场景ID（来源场景）
    private String previousSceneId;
}
```

**关键特性**：
- 使用 `UUID` 作为 sceneId，避免与DB场景冲突
- 绑定 `sessionId`，不同玩家的AI剧情隔离
- 包含 `summary` 字段

---

### 1.3 修改：Scene（场景表）

**新增字段**：

```java
@Entity
@Table(name = "scenes")
public class Scene {
    // ... 原有字段保持不变 ...
    
    // 新增：剧情摘要
    @Column(length = 500)
    private String summary;
    
    // getter/setter
}
```

**迁移策略**：
1. 为现有20个预设场景手动编写摘要（或使用AI批量生成）
2. 更新数据库：`ALTER TABLE scenes ADD COLUMN summary VARCHAR(500);`

---

### 1.4 修改：PlayerState（玩家状态表）

**简化设计**：移除冗余字段，只保留核心状态

```java
@Entity
@Table(name = "player_states")
public class PlayerState {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(unique = true, nullable = false)
    private String sessionId;
    
    // 当前场景ID（改为String，支持AI场景）
    private String currentSceneId;
    
    // 创建时间
    private LocalDateTime createdAt;
    
    // 最后更新时间
    private LocalDateTime updatedAt;
    
    // 删除字段：storyHistory（改由PlayerChoice追踪）
    // 删除字段：choiceHistory（迁移到独立表）
}
```

**改造理由**：
- `storyHistory` 和 `choiceHistory` 由 `PlayerChoice` 表接管
- PlayerState 只保留"当前状态"，不存历史记录

---

## 二、Repository层改造

### 2.1 新增Repository

```java
// PlayerChoiceRepository.java
public interface PlayerChoiceRepository extends JpaRepository<PlayerChoice, Long> {
    // 查询某会话的所有选择，按顺序排序
    List<PlayerChoice> findBySessionIdOrderByChoiceOrderAsc(String sessionId);
    
    // 查询某会话的最后一次选择
    Optional<PlayerChoice> findTopBySessionIdOrderByChoiceOrderDesc(String sessionId);
    
    // 查询某会话的选择总数
    long countBySessionId(String sessionId);
}

// AIGeneratedSceneRepository.java
public interface AIGeneratedSceneRepository extends JpaRepository<AIGeneratedScene, Long> {
    // 根据sceneId查询
    Optional<AIGeneratedScene> findBySceneId(String sceneId);
    
    // 查询某会话的所有AI生成场景
    List<AIGeneratedScene> findBySessionId(String sessionId);
}
```

---

## 三、Service层改造

### 3.1 GameStateService 核心方法改造

#### 方法1：getPreviousStory（重构）

**新逻辑**：
1. 查询 `PlayerChoice` 表，获取该会话的所有选择记录
2. 根据 `choiceType` 决定查询 `scenes` 或 `ai_generated_scenes`
3. 拼接规则：
   - **历史场景（除最后一个）**：使用 `summary`
   - **上一场景（最后一个）**：使用 `content`

```java
public String getPreviousStory(String sessionId) {
    // 1. 获取所有选择记录
    List<PlayerChoice> choices = playerChoiceRepository
            .findBySessionIdOrderByChoiceOrderAsc(sessionId);
    
    if (choices.isEmpty()) {
        return "这是游戏的开始。";
    }
    
    StringBuilder storyBuilder = new StringBuilder();
    
    // 2. 遍历所有选择，构建前置剧情
    for (int i = 0; i < choices.size(); i++) {
        PlayerChoice choice = choices.get(i);
        String sceneId = choice.getCurrentSceneId();
        String choiceType = choice.getChoiceType();
        
        // 3. 根据类型查询场景数据
        String sceneText;
        boolean isLastScene = (i == choices.size() - 1);
        
        if ("db".equals(choiceType)) {
            // 从数据库场景表查询
            Scene scene = sceneRepository.findBySceneId(Integer.parseInt(sceneId))
                    .orElse(null);
            if (scene != null) {
                sceneText = isLastScene ? scene.getContent() : scene.getSummary();
            } else {
                sceneText = "[场景丢失]";
            }
        } else {
            // 从AI生成场景表查询
            AIGeneratedScene aiScene = aiSceneRepository.findBySceneId(sceneId)
                    .orElse(null);
            if (aiScene != null) {
                sceneText = isLastScene ? aiScene.getContent() : aiScene.getSummary();
            } else {
                sceneText = "[AI场景丢失]";
            }
        }
        
        // 4. 拼接剧情
        storyBuilder.append(sceneText);
        if (i < choices.size() - 1) {
            storyBuilder.append("\n\n");
        }
    }
    
    return storyBuilder.toString();
}
```

---

#### 方法2：updatePlayerProgress（重构）

**新逻辑**：
1. 记录玩家选择到 `PlayerChoice` 表
2. 生成当前剧情的摘要（调用AI）
3. 如果是AI生成剧情，保存到 `AIGeneratedScene` 表
4. 更新 `PlayerState` 的 `currentSceneId`

```java
public void updatePlayerProgress(
        String sessionId,
        String currentSceneId,
        String choiceText,
        String choiceType,
        String nextSceneId,
        String storyContent,
        List<SceneOption> options) {
    
    // 1. 计算选择顺序
    long choiceOrder = playerChoiceRepository.countBySessionId(sessionId) + 1;
    
    // 2. 创建选择记录
    PlayerChoice choice = new PlayerChoice();
    choice.setSessionId(sessionId);
    choice.setChoiceOrder((int) choiceOrder);
    choice.setCurrentSceneId(currentSceneId);
    choice.setChoiceText(choiceText);
    choice.setChoiceType(choiceType);
    choice.setNextSceneId(nextSceneId);
    choice.setCreatedAt(LocalDateTime.now());
    playerChoiceRepository.save(choice);
    
    // 3. 生成剧情摘要（调用AI）
    String summary = generateSummary(storyContent);
    
    // 4. 如果是AI生成剧情，保存到AI场景表
    if ("ai".equals(choiceType)) {
        AIGeneratedScene aiScene = new AIGeneratedScene();
        aiScene.setSceneId(nextSceneId);  // 使用UUID
        aiScene.setSessionId(sessionId);
        aiScene.setContent(storyContent);
        aiScene.setSummary(summary);
        aiScene.setOptions(options);
        aiScene.setPreviousSceneId(currentSceneId);
        aiScene.setCreatedAt(LocalDateTime.now());
        aiSceneRepository.save(aiScene);
    }
    
    // 5. 更新玩家当前场景
    PlayerState playerState = getOrCreatePlayerState(sessionId);
    playerState.setCurrentSceneId(nextSceneId);
    playerState.setUpdatedAt(LocalDateTime.now());
    playerStateRepository.save(playerState);
}
```

---

#### 方法3：generateSummary（新增）

**功能**：调用AI生成剧情摘要

```java
private String generateSummary(String fullContent) {
    try {
        String prompt = String.format("""
                请将以下剧情内容总结为一句话（50字以内）：
                
                %s
                
                要求：
                1. 只输出摘要文本，不要包含其他内容
                2. 突出核心剧情和关键信息
                3. 不要使用"本段描述了"之类的开头
                """, fullContent);
        
        String summary = chatClient.prompt()
                .user(prompt)
                .call()
                .content();
        
        return summary.trim();
        
    } catch (Exception e) {
        log.error("生成摘要失败", e);
        // 降级方案：截取前50个字符
        return fullContent.length() > 50 
                ? fullContent.substring(0, 50) + "..." 
                : fullContent;
    }
}
```

---

## 四、工作流改造（GameFlowFactory）

### 4.1 State Management Node 改造

```java
NodeAction stateManagementNode = (OverAllState state) -> {
    String sessionId = (String) state.value("session_id").orElse("default-session");
    
    // 使用新方法获取前置剧情
    String previousStory = gameStateService.getPreviousStory(sessionId);
    
    log.info("State Management Agent: 获取会话 {} 的前置剧情（基于选择记录）", sessionId);
    
    return Map.of("previous_story", previousStory);
};
```

---

### 4.2 DB Story Node 改造

```java
NodeAction dbStoryNode = (OverAllState state) -> {
    Integer nextSceneId = (Integer) state.value("next_scene_id").orElse(1);
    String sessionId = (String) state.value("session_id").orElse("default-session");
    String choiceText = (String) state.value("choice_text").orElse("");
    
    log.info("DB Story Agent: 读取场景 {} 的剧情", nextSceneId);
    
    Optional<Scene> sceneOpt = gameStateService.getSceneBySceneId(nextSceneId);
    if (sceneOpt.isPresent()) {
        Scene scene = sceneOpt.get();
        
        // 获取当前场景ID
        PlayerState playerState = gameStateService.getOrCreatePlayerState(sessionId);
        String currentSceneId = playerState.getCurrentSceneId();
        
        // 更新玩家进度（新方法签名）
        gameStateService.updatePlayerProgress(
                sessionId,
                currentSceneId,
                choiceText,
                "db",
                String.valueOf(nextSceneId),
                scene.getContent(),
                scene.getOptions()
        );
        
        return Map.of(
                "story_content", scene.getContent(),
                "options", scene.getOptions()
        );
    } else {
        // ... 错误处理 ...
    }
};
```

---

### 4.3 AI Story Node 改造

```java
gameGraph.addNode("aiStoryGenerate", node_async(state -> {
    String previousStory = (String) state.value("previous_story").orElse("这是游戏的开始。");
    String choiceText = (String) state.value("choice_text").orElse("开始冒险");
    String sessionId = (String) state.value("session_id").orElse("default-session");
    
    try {
        // 1. 调用AI生成剧情（原有逻辑）
        String aiResult = chatClient.prompt()
                .user(buildPrompt(previousStory, choiceText))
                .call()
                .content();
        
        // 2. 解析JSON（原有逻辑）
        JsonNode node = parseAIResult(aiResult);
        String content = node.get("content").asText();
        List<SceneOption> options = parseOptions(node);
        
        // 3. 生成UUID作为AI场景ID
        String aiSceneId = "ai_scene_" + UUID.randomUUID().toString();
        
        // 4. 获取当前场景ID
        PlayerState playerState = gameStateService.getOrCreatePlayerState(sessionId);
        String currentSceneId = playerState.getCurrentSceneId();
        
        // 5. 更新玩家进度（新方法会自动生成摘要并保存AI场景）
        gameStateService.updatePlayerProgress(
                sessionId,
                currentSceneId,
                choiceText,
                "ai",
                aiSceneId,
                content,
                options
        );
        
        return Map.of(
                "story_content", content,
                "options", options
        );
        
    } catch (Exception e) {
        log.error("AI生成剧情失败", e);
        return Map.of(
                "story_content", "AI生成剧情时出错，请重试。",
                "options", new ArrayList<>()
        );
    }
}));
```

---

## 五、数据迁移方案

### 5.1 场景摘要生成

**策略1：手动编写**（推荐，质量最高）
```sql
UPDATE scenes SET summary = '你在古城遗迹前选择是否进入探险' WHERE scene_id = 1;
UPDATE scenes SET summary = '你深入神秘地下通道，遇到了分岔路口' WHERE scene_id = 2;
-- ... 为20个场景逐一编写 ...
```

**策略2：批量AI生成**（快速，需验证）
```java
@Service
public class DataMigrationService {
    public void generateSummariesForAllScenes() {
        List<Scene> scenes = sceneRepository.findAll();
        for (Scene scene : scenes) {
            if (scene.getSummary() == null || scene.getSummary().isEmpty()) {
                String summary = generateSummary(scene.getContent());
                scene.setSummary(summary);
                sceneRepository.save(scene);
                log.info("为场景 {} 生成摘要: {}", scene.getSceneId(), summary);
            }
        }
    }
}
```

---

### 5.2 历史数据迁移

**如果已有玩家数据**，需要将 `PlayerState` 的历史记录迁移到 `PlayerChoice`：

```java
@Service
public class PlayerDataMigrationService {
    public void migratePlayerHistoryToChoices() {
        List<PlayerState> allStates = playerStateRepository.findAll();
        
        for (PlayerState state : allStates) {
            List<PlayerState.ChoiceRecord> oldChoices = state.getChoiceHistory();
            
            for (int i = 0; i < oldChoices.size(); i++) {
                PlayerState.ChoiceRecord oldChoice = oldChoices.get(i);
                
                PlayerChoice newChoice = new PlayerChoice();
                newChoice.setSessionId(state.getSessionId());
                newChoice.setChoiceOrder(i + 1);
                newChoice.setCurrentSceneId(String.valueOf(oldChoice.getSceneId()));
                newChoice.setChoiceText(oldChoice.getChoiceText());
                newChoice.setChoiceType(oldChoice.getChoiceType());
                newChoice.setCreatedAt(LocalDateTime.now());
                
                playerChoiceRepository.save(newChoice);
            }
            
            log.info("迁移会话 {} 的 {} 条选择记录", 
                    state.getSessionId(), oldChoices.size());
        }
    }
}
```

---

## 六、实施步骤

### 阶段1：数据层改造（第1-2天）
1. ✅ 创建 `PlayerChoice` 实体和Repository
2. ✅ 创建 `AIGeneratedScene` 实体和Repository
3. ✅ 为 `Scene` 添加 `summary` 字段
4. ✅ 修改 `PlayerState`，移除冗余字段
5. ✅ 运行数据库迁移脚本

### 阶段2：Service层改造（第3天）
1. ✅ 重构 `getPreviousStory` 方法
2. ✅ 重构 `updatePlayerProgress` 方法
3. ✅ 新增 `generateSummary` 方法
4. ✅ 编写单元测试

### 阶段3：工作流改造（第4天）
1. ✅ 修改 `stateManagementNode`
2. ✅ 修改 `dbStoryNode`
3. ✅ 修改 `aiStoryNode`
4. ✅ 更新Controller层调用

### 阶段4：数据迁移与测试（第5天）
1. ✅ 生成20个预设场景的摘要
2. ✅ 迁移已有玩家数据（如有）
3. ✅ 端到端测试：db -> ai -> db 混合路径
4. ✅ 验证前置剧情拼接效果

---

## 七、改造收益

### 性能优化
- **减少冗余存储**：PlayerState 不再存储完整剧情历史
- **精准查询**：通过 PlayerChoice 表快速追踪剧情链路
- **摘要机制**：降低前置剧情的token消耗（AI调用成本下降）

### 可维护性提升
- **数据结构清晰**：选择记录、预设场景、AI场景三表分离
- **可追溯性**：通过 PlayerChoice 表可完整回放玩家路径
- **可扩展性**：未来可基于 PlayerChoice 表实现剧情回溯、存档点等功能

### 功能增强
- **智能摘要**：AI生成的摘要更简洁，避免重复冗长的历史剧情
- **混合路径支持**：DB场景和AI场景可以无缝切换
- **会话隔离**：不同玩家的AI剧情互不干扰

---

## 八、潜在风险与应对

### 风险1：AI摘要生成失败
**应对**：实现降级策略（截取前50字符 + "..."）

### 风险2：历史数据迁移丢失
**应对**：迁移前备份数据库，迁移后验证数据完整性

### 风险3：性能问题（查询PlayerChoice表）
**应对**：
- 添加索引：`(sessionId, choiceOrder)`
- 限制查询数量：只获取最近N次选择

### 风险4：UUID冲突
**应对**：使用 `UUID.randomUUID()`，概率极低（2^122）

---

## 九、后续优化方向

1. **剧情摘要优化**：
   - 摘要长度可配置（短摘要/长摘要）
   - 支持多语言摘要

2. **缓存机制**：
   - 将常用场景数据缓存到Redis
   - 缓存玩家的前置剧情拼接结果

3. **剧情分析**：
   - 基于 PlayerChoice 表统计热门路径
   - 生成玩家剧情决策树可视化

4. **存档系统**：
   - 支持玩家在任意时刻保存/加载进度
   - 基于 PlayerChoice 表实现时光倒流功能

---

## 十、关键代码清单

### 需要修改的文件：

1. **Entity层**（新增/修改）
   - ✅ `PlayerChoice.java`（新增）
   - ✅ `AIGeneratedScene.java`（新增）
   - ✅ `Scene.java`（修改：添加summary字段）
   - ✅ `PlayerState.java`（修改：移除冗余字段）

2. **Repository层**（新增）
   - ✅ `PlayerChoiceRepository.java`（新增）
   - ✅ `AIGeneratedSceneRepository.java`（新增）

3. **Service层**（修改）
   - ✅ `GameStateService.java`（重构核心方法）

4. **Graph层**（修改）
   - ✅ `GameFlowFactory.java`（更新节点逻辑）

5. **迁移工具**（新增）
   - ✅ `DataMigrationService.java`（场景摘要生成）
   - ✅ `PlayerDataMigrationService.java`（历史数据迁移）

---

## 总结

本改造方案通过**三表分离**（PlayerChoice、Scene、AIGeneratedScene）和**剧情摘要机制**，
实现了更清晰的数据结构和更高效的前置剧情拼接逻辑。改造后的系统具备更好的可维护性、
可扩展性和性能表现，为后续功能迭代（如存档系统、剧情分析）打下坚实基础。

