# AI橙光游戏系统 - 实现总结

## 项目概述

本项目基于 **Spring AI Alibaba Graph** 框架，实现了一个混合式AI橙光游戏系统。玩家可以体验预设剧情（数据库）和AI实时生成剧情的双重游戏模式。

## 技术架构

### 核心技术栈
- **Spring Boot 3.4.0** - 应用框架
- **Spring AI Alibaba 1.0.0.3** - AI集成
- **Spring AI Alibaba Graph Core** - 工作流引擎
- **MongoDB** - NoSQL数据库
- **DashScope API** - 通义千问大模型

### 工作流架构

```
┌─────────────────────────────────────────────────────────────┐
│                    玩家发起选择请求                          │
└──────────────────────┬──────────────────────────────────────┘
                       ↓
┌─────────────────────────────────────────────────────────────┐
│  Step 1: Routing Agent (路由代理)                           │
│  - 识别选项类型: "db" 或 "ai"                               │
│  - 决定后续处理路径                                         │
└──────────────────────┬──────────────────────────────────────┘
                       ↓
┌─────────────────────────────────────────────────────────────┐
│  Step 2: State Management Agent (状态管理代理)              │
│  - 获取玩家游戏状态                                         │
│  - 提取前置剧情历史                                         │
│  - 为AI生成提供上下文                                       │
└──────────────────────┬──────────────────────────────────────┘
                       ↓
              ┌────────┴────────┐
              ↓                 ↓
┌─────────────────────┐   ┌─────────────────────────┐
│ DB Story Agent      │   │ AI Story Agent          │
│ - 查询MongoDB       │   │ - 调用LLM生成剧情       │
│ - 返回预设场景      │   │ - 解析JSON结果          │
│ - 更新玩家状态      │   │ - 更新玩家状态          │
└──────────┬──────────┘   └──────────┬──────────────┘
           └────────┬────────────────┘
                    ↓
┌─────────────────────────────────────────────────────────────┐
│  Step 4: Answer Node (答复节点)                             │
│  - 构建响应数据                                             │
│  - 返回剧情内容和选项给前端                                 │
└─────────────────────────────────────────────────────────────┘
```

## 项目结构

```
spring-ai-alibaba-playground/
│
├── src/main/java/com/alibaba/cloud/ai/application/
│   │
│   ├── controller/
│   │   └── GameController.java              # 游戏API控制器
│   │       ├── /api/game/start              # 开始游戏
│   │       ├── /api/game/choose             # 做出选择
│   │       ├── /api/game/state              # 查询状态
│   │       └── /api/game/reset              # 重置游戏
│   │
│   ├── service/
│   │   └── GameStateService.java            # 状态管理服务
│   │       ├── getOrCreatePlayerState()     # 获取/创建玩家状态
│   │       ├── getSceneBySceneId()          # 获取场景数据
│   │       ├── getPreviousStory()           # 获取前置剧情
│   │       └── updatePlayerProgress()       # 更新游戏进度
│   │
│   ├── graph/
│   │   └── GameFlowFactory.java             # 工作流工厂
│   │       ├── Routing Agent                # 路由节点
│   │       ├── State Management Agent       # 状态管理节点
│   │       ├── DB Story Agent               # DB剧情节点
│   │       ├── AI Story Agent               # AI剧情节点
│   │       └── Answer Node                  # 答复节点
│   │
│   ├── entity/game/
│   │   ├── Scene.java                       # 场景实体
│   │   ├── SceneOption.java                 # 选项实体
│   │   └── PlayerState.java                 # 玩家状态实体
│   │
│   ├── repository/
│   │   ├── SceneRepository.java             # 场景数据仓库
│   │   └── PlayerStateRepository.java       # 玩家状态仓库
│   │
│   └── config/
│       └── GameDataInitializer.java         # 数据初始化器
│
├── src/main/resources/
│   └── application-dev.yml                  # 配置文件
│       ├── MongoDB配置
│       ├── DashScope API配置
│       └── 游戏数据初始化配置
│
├── AI_GAME_README.md                        # 用户使用文档
├── AI_GAME_IMPLEMENTATION_SUMMARY.md        # 实现总结文档
└── game-api-test.http                       # API测试文件
```

## 核心实现详解

### 1. 工作流设计（GameFlowFactory）

#### 节点定义

**Routing Agent**
```java
NodeAction routingNode = (OverAllState state) -> {
    String choiceType = (String) state.value("choice_type").orElse("db");
    return Map.of("choice_type", choiceType);
};
```
- **功能**: 识别玩家选择类型
- **输入**: choice_type
- **输出**: choice_type（传递给下游节点）

**State Management Agent**
```java
NodeAction stateManagementNode = (OverAllState state) -> {
    String sessionId = (String) state.value("session_id").orElse("default-session");
    var playerState = gameStateService.getOrCreatePlayerState(sessionId);
    String previousStory = gameStateService.getPreviousStory(playerState);
    return Map.of("previous_story", previousStory);
};
```
- **功能**: 获取玩家状态和前置剧情
- **输入**: session_id
- **输出**: previous_story

**DB Story Agent**
```java
NodeAction dbStoryNode = (OverAllState state) -> {
    Integer nextSceneId = (Integer) state.value("next_scene_id").orElse(1);
    Scene scene = gameStateService.getSceneBySceneId(nextSceneId);
    // 更新玩家状态
    // 返回剧情内容和选项
    return Map.of("story_content", scene.getContent(), "options", scene.getOptions());
};
```
- **功能**: 从数据库读取预设剧情
- **输入**: next_scene_id
- **输出**: story_content, options

**AI Story Agent**
```java
LlmNode node = LlmNode.builder()
    .userPromptTemplate("""
        你是一位专业的剧本创作大师...
        前置剧情：{previous_story}
        玩家选择：{choice_text}
        请创作后续剧情和选项...
        """)
    .chatClient(chatClient)
    .build();
```
- **功能**: 使用AI生成新剧情
- **输入**: previous_story, choice_text
- **输出**: ai_story_result（JSON格式）

#### 边连接策略

```java
// 条件分支：根据选项类型决定路径
gameGraph.addConditionalEdges("stateManagement", edge_async(state -> {
    String choiceType = (String) state.value("choice_type").orElse("db");
    return "ai".equals(choiceType) ? "aiStoryGenerate" : "dbStory";
}), Map.of("dbStory", "dbStory", "aiStoryGenerate", "aiStoryGenerate"));
```

### 2. 数据模型设计

#### Scene（场景）
- **用途**: 存储预设剧情数据
- **集合**: `scenes`
- **关键字段**:
  - `sceneId`: 场景序号（1-20）
  - `content`: 剧情文本
  - `options`: 可选择项列表
  - `previousSceneIds`: 前置场景（追踪剧情路径）

#### PlayerState（玩家状态）
- **用途**: 追踪玩家游戏进度
- **集合**: `player_states`
- **关键字段**:
  - `sessionId`: 会话唯一标识
  - `currentSceneId`: 当前所在场景
  - `storyHistory`: 经历过的剧情列表
  - `choiceHistory`: 选择记录列表

### 3. 服务层设计（GameStateService）

```java
@Service
public class GameStateService {
    
    // 获取或创建玩家状态（首次进入自动创建）
    public PlayerState getOrCreatePlayerState(String sessionId);
    
    // 获取场景数据
    public Optional<Scene> getSceneBySceneId(Integer sceneId);
    
    // 获取前置剧情（拼接历史记录）
    public String getPreviousStory(PlayerState playerState);
    
    // 更新玩家进度
    public void updatePlayerProgress(PlayerState playerState, ...);
}
```

### 4. API设计（GameController）

#### RESTful接口

| 方法 | 路径 | 功能 | 参数 |
|------|------|------|------|
| GET | `/api/game/start` | 开始游戏 | sessionId |
| POST | `/api/game/choose` | 做出选择 | ChoiceRequest |
| GET | `/api/game/state` | 查询状态 | sessionId |
| POST | `/api/game/reset` | 重置游戏 | sessionId |

#### 请求/响应示例

**开始游戏**
```http
GET /api/game/start?sessionId=player001

Response:
{
  "sceneId": 1,
  "title": "神秘的邀请函",
  "content": "你是一名刚刚大学毕业的年轻人...",
  "options": [...]
}
```

**做出选择（DB路径）**
```http
POST /api/game/choose
{
  "sessionId": "player001",
  "choiceType": "db",
  "choiceText": "接受邀请",
  "nextSceneId": 2
}

Response:
{
  "content": "你决定接受邀请...",
  "options": [...],
  "currentSceneId": 2
}
```

**做出选择（AI路径）**
```http
POST /api/game/choose
{
  "sessionId": "player001",
  "choiceType": "ai",
  "choiceText": "让AI想其他选择",
  "nextSceneId": null
}

Response:
{
  "content": "AI生成的剧情...",
  "options": [...],
  "currentSceneId": 1
}
```

## 配置说明

### MongoDB配置
```yaml
spring:
  data:
    mongodb:
      uri: mongodb://localhost:27017/ai_game
```

### DashScope API配置
```yaml
spring:
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}
```

### 游戏数据初始化配置
```yaml
game:
  data:
    init: true  # 首次启动设为true
```

## 依赖清单

```xml
<!-- Spring AI Alibaba -->
<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-starter-dashscope</artifactId>
    <version>1.0.0.3</version>
</dependency>

<!-- Spring AI Alibaba Graph Core -->
<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-graph-core</artifactId>
    <version>1.0.0.3</version>
</dependency>

<!-- MongoDB -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-mongodb</artifactId>
</dependency>
```

## 工作流特性

### 1. 异步节点执行
所有节点都使用 `node_async()` 包装，支持异步处理：
```java
gameGraph.addNode("routing", node_async(routingNode));
```

### 2. 状态管理策略
使用 `ReplaceStrategy` 确保状态值正确替换：
```java
KeyStrategyFactory keyStrategyFactory = new KeyStrategyFactoryBuilder()
    .addPatternStrategy("session_id", new ReplaceStrategy())
    .addPatternStrategy("choice_type", new ReplaceStrategy())
    // ...
    .build();
```

### 3. 条件分支
根据选项类型动态路由到不同处理节点：
```java
gameGraph.addConditionalEdges("stateManagement", 
    edge_async(state -> choiceType.equals("ai") ? "aiStory" : "dbStory"),
    Map.of("dbStory", "dbStory", "aiStory", "aiStory")
);
```

### 4. Lambda动态节点
避免单例节点参数卡死问题：
```java
gameGraph.addNode("aiStory", node_async(state -> {
    LlmNode node = LlmNode.builder()
        .userPromptTemplate(...)
        .build();
    return node.apply(state);
}));
```

## 数据初始化

### GameDataInitializer
- **触发时机**: 应用启动时（@PostConstruct）
- **初始化条件**: `game.data.init=true` 且数据库为空
- **初始数据**: 5个示例场景（可扩展至20幕）

### 示例场景结构
```java
Scene scene1 = new Scene();
scene1.setSceneId(1);
scene1.setTitle("神秘的邀请函");
scene1.setContent("剧情内容...");
scene1.setOptions(Arrays.asList(
    new SceneOption("DB选项", "db", 2),
    new SceneOption("AI选项", "ai", null)
));
```

## 测试指南

### 使用HTTP测试文件
项目包含 `game-api-test.http` 文件，可在IDE中直接运行。

### 测试场景

#### 场景1：纯DB路径
1. 开始游戏 → 场景1
2. 选择DB选项 → 场景2
3. 选择DB选项 → 场景3

#### 场景2：混合路径
1. 开始游戏 → 场景1
2. 选择DB选项 → 场景2
3. 选择AI选项 → AI生成新剧情

#### 场景3：纯AI路径
1. 开始游戏 → 场景1
2. 选择AI选项 → AI生成剧情
3. 继续选择AI选项 → 无限可能

### 多玩家测试
使用不同的 `sessionId` 测试玩家隔离：
```
player001 → DB路径
player002 → AI路径
```

## 性能优化建议

### 1. MongoDB索引
```javascript
db.scenes.createIndex({ sceneId: 1 })
db.player_states.createIndex({ sessionId: 1 })
```

### 2. 缓存策略
- 缓存热门场景数据（Scene 1-5）
- 使用Spring Cache或Redis

### 3. AI调用优化
- 控制前置剧情长度（截取最近3-5个场景）
- 使用流式输出提升用户体验
- 调整temperature参数控制创造性

## 扩展方向

### 1. 多结局系统
- 根据玩家选择路径判定结局
- 存储结局解锁记录

### 2. 成就系统
- 追踪特定选择组合
- 解锁隐藏剧情

### 3. 剧情分享
- 导出玩家的AI生成剧情
- 社区投票评选优质剧情

### 4. 多人协作模式
- 多个玩家共享同一sessionId
- 投票决定选择方向

### 5. 语音生成
- 集成TTS将剧情转为语音
- 多角色配音

## 常见问题

### Q1: 如何自定义AI生成风格？
修改 `GameFlowFactory.java` 中的prompt模板，添加风格描述。

### Q2: 如何增加剧本容量？
继续在MongoDB中添加Scene文档，sceneId从6开始递增。

### Q3: 如何实现存档功能？
- 为PlayerState添加 `saveName` 字段
- 允许同一用户多个存档（不同sessionId前缀）

### Q4: 如何优化AI响应速度？
- 使用 `qwen-turbo` 代替 `qwen-max`
- 减少前置剧情长度
- 启用流式输出

## 总结

本项目成功实现了以下目标：

✅ **三层Agent架构**: Routing → State Management → Story Generation  
✅ **混合剧情模式**: DB预设 + AI实时生成  
✅ **状态持久化**: MongoDB存储玩家进度  
✅ **工作流引擎**: Spring AI Alibaba Graph  
✅ **可扩展设计**: 易于添加新功能  

该系统为交互式剧情游戏提供了一个灵活、可扩展的解决方案，充分展示了AI+工作流在游戏领域的应用潜力。

---

**开发完成日期**: 2025年10月14日  
**技术栈版本**: Spring Boot 3.4.0, Spring AI Alibaba 1.0.0.3  
**文档版本**: 1.0

