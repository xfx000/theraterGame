# AI橙光游戏系统使用指南

## 项目简介

这是一个基于 **Spring AI Alibaba Graph** 框架实现的AI橙光游戏系统。游戏采用**工作流**设计，实现了数据库剧情与AI生成剧情的混合模式，为玩家提供独特的交互式剧情体验。

## 核心特性

### 1. 混合剧情模式
- **数据库剧情**：预先编写好的20幕剧本，保证剧情质量和连贯性
- **AI生成剧情**：由AI实时创作的剧情分支，提供无限可能性

### 2. 智能工作流
基于 `StateGraph` 实现的三层Agent架构：

```
玩家选择 
   ↓
Routing Agent (路由代理 - 区分选项类型)
   ↓
State Management Agent (状态管理 - 获取前置剧情)
   ↓
Story Generation Agent (剧情生成)
   ├─ DB路径：直接从数据库读取
   └─ AI路径：调用LLM生成新剧情
   ↓
返回给前端
```

### 3. 状态持久化
- 使用 **MongoDB** 存储场景数据和玩家状态
- 支持多会话隔离，每个玩家独立游戏进度
- 完整的选择历史和剧情历史追踪

## 技术栈

- **Spring Boot 3.4.0**
- **Spring AI Alibaba 1.0.0.3**
- **Spring AI Graph**（工作流引擎）
- **MongoDB**（数据存储）
- **DashScope API**（AI大模型）

## 快速开始

### 1. 前置条件

#### 安装MongoDB
```bash
# 使用Docker快速启动MongoDB
docker run -d \
  --name mongodb \
  -p 27017:27017 \
  -e MONGO_INITDB_DATABASE=ai_game \
  mongo:latest
```

或者下载安装：https://www.mongodb.com/try/download/community

#### 配置DashScope API Key
在环境变量中设置：
```bash
export AI_DASHSCOPE_API_KEY=your-api-key
```

或者在 `application-dev.yml` 中配置：
```yaml
spring:
  ai:
    dashscope:
      api-key: your-api-key
```

### 2. 启动应用

```bash
# 克隆项目并进入目录
cd spring-ai-alibaba-playground

# 启动应用（会自动初始化示例数据）
mvn spring-boot:run
```

### 3. 初始化游戏数据

在 `application-dev.yml` 中设置：
```yaml
game:
  data:
    init: true  # 首次启动时设为true，会自动创建示例场景
```

应用会自动创建5个示例场景。之后可以将此配置改为 `false`。

## API接口说明

### 1. 开始游戏

```http
GET /api/game/start?sessionId=player001
```

**响应示例：**
```json
{
  "sceneId": 1,
  "title": "神秘的邀请函",
  "content": "你是一名刚刚大学毕业的年轻人...",
  "options": [
    {
      "text": "接受邀请，前往庄园",
      "type": "db",
      "nextSceneId": 2
    },
    {
      "text": "让AI帮我想一个其他选择",
      "type": "ai",
      "nextSceneId": null
    }
  ],
  "currentSceneId": 1
}
```

### 2. 做出选择

```http
POST /api/game/choose
Content-Type: application/json

{
  "sessionId": "player001",
  "choiceType": "db",
  "choiceText": "接受邀请，前往庄园",
  "nextSceneId": 2
}
```

**参数说明：**
- `choiceType`: "db" 或 "ai"
- `choiceText`: 玩家选择的文本
- `nextSceneId`: 当 `choiceType` 为 "db" 时必填

**响应示例（DB路径）：**
```json
{
  "content": "你决定接受邀请，驱车来到了郊外的古老庄园...",
  "options": [
    {
      "text": "保持冷静，等待灯光恢复",
      "type": "db",
      "nextSceneId": 3
    },
    {
      "text": "让AI创造一个惊险的剧情",
      "type": "ai",
      "nextSceneId": null
    }
  ],
  "currentSceneId": 2,
  "storyHistoryCount": 2
}
```

**响应示例（AI路径）：**
```json
{
  "content": "你犹豫了一下，决定先调查一下这封邀请函的来历...",
  "options": [
    {
      "text": "前往警察局报案",
      "type": "db",
      "nextSceneId": null
    },
    {
      "text": "自己调查邀请函的来源",
      "type": "ai",
      "nextSceneId": null
    }
  ],
  "currentSceneId": 1,
  "storyHistoryCount": 2
}
```

### 3. 查询玩家状态

```http
GET /api/game/state?sessionId=player001
```

**响应示例：**
```json
{
  "sessionId": "player001",
  "currentSceneId": 3,
  "storyHistory": [
    "你是一名刚刚大学毕业的年轻人...",
    "你决定接受邀请，驱车来到了郊外的古老庄园...",
    "你选择保持冷静，站在原地等待..."
  ],
  "choiceHistory": [
    {
      "sceneId": 1,
      "choiceText": "接受邀请，前往庄园",
      "choiceType": "db"
    },
    {
      "sceneId": 2,
      "choiceText": "保持冷静，等待灯光恢复",
      "choiceType": "db"
    }
  ]
}
```

### 4. 重置游戏

```http
POST /api/game/reset?sessionId=player001
```

**响应示例：**
```json
{
  "success": true,
  "message": "游戏进度已重置"
}
```

## 工作流详解

### 1. Routing Agent（路由代理）
**职责：** 区分玩家选择的类型（db 或 ai）

```java
NodeAction routingNode = (OverAllState state) -> {
    String choiceType = (String) state.value("choice_type").orElse("db");
    log.info("Routing Agent: 选项类型为 {}", choiceType);
    return Map.of("choice_type", choiceType);
};
```

### 2. State Management Agent（状态管理代理）
**职责：** 获取玩家的游戏状态和前置剧情

```java
NodeAction stateManagementNode = (OverAllState state) -> {
    String sessionId = (String) state.value("session_id").orElse("default-session");
    var playerState = gameStateService.getOrCreatePlayerState(sessionId);
    String previousStory = gameStateService.getPreviousStory(playerState);
    return Map.of("previous_story", previousStory);
};
```

### 3. Story Generation Agent（剧情生成代理）

#### DB路径
直接从MongoDB读取预设剧情：
```java
Optional<Scene> sceneOpt = gameStateService.getSceneBySceneId(nextSceneId);
```

#### AI路径
使用 `LlmNode` 调用大模型生成剧情：
```java
LlmNode node = LlmNode.builder()
    .userPromptTemplate("""
        你是一位专业的剧本创作大师...
        前置剧情：{previous_story}
        玩家选择：{choice_text}
        请创作一段精彩的后续剧情...
        """)
    .outputKey("ai_story_result")
    .chatClient(chatClient)
    .build();
```

## 数据模型

### Scene（场景）
```java
{
  "sceneId": 1,              // 场景ID（第几幕）
  "title": "神秘的邀请函",    // 场景标题
  "content": "剧情内容...",   // 剧情文本
  "options": [...],          // 选项列表
  "previousSceneIds": [...]  // 前置场景ID
}
```

### SceneOption（场景选项）
```java
{
  "text": "接受邀请",        // 选项文本
  "type": "db",             // 类型：db 或 ai
  "nextSceneId": 2          // 下一场景ID（type=db时有效）
}
```

### PlayerState（玩家状态）
```java
{
  "sessionId": "player001",     // 会话ID
  "currentSceneId": 3,          // 当前场景
  "storyHistory": [...],        // 剧情历史
  "choiceHistory": [...]        // 选择历史
}
```

## 自定义剧本

### 1. 创建新场景

可以直接在MongoDB中插入新场景，或使用代码：

```java
Scene newScene = new Scene();
newScene.setSceneId(6);
newScene.setTitle("新的冒险");
newScene.setContent("你推开了那扇神秘的门...");

List<SceneOption> options = new ArrayList<>();
options.add(new SceneOption("进入房间", "db", 7));
options.add(new SceneOption("让AI继续创作", "ai", null));
newScene.setOptions(options);

sceneRepository.save(newScene);
```

### 2. 修改AI生成Prompt

在 `GameFlowFactory.java` 中修改AI生成剧情的prompt模板：

```java
.userPromptTemplate("""
    你是一位专业的剧本创作大师，擅长创作{你想要的风格}的故事。
    
    前置剧情：
    {previous_story}
    
    玩家选择：{choice_text}
    
    请根据前置剧情和玩家的选择，创作一段{字数要求}的后续剧情...
    """)
```

## 项目结构

```
src/main/java/com/alibaba/cloud/ai/application/
├── controller/
│   └── GameController.java          # 游戏API控制器
├── service/
│   └── GameStateService.java        # 游戏状态管理服务
├── graph/
│   └── GameFlowFactory.java         # 工作流工厂
├── entity/game/
│   ├── Scene.java                   # 场景实体
│   ├── SceneOption.java             # 选项实体
│   └── PlayerState.java             # 玩家状态实体
├── repository/
│   ├── SceneRepository.java         # 场景数据仓库
│   └── PlayerStateRepository.java   # 玩家状态仓库
└── config/
    └── GameDataInitializer.java     # 数据初始化器
```

## 最佳实践

### 1. 会话管理
- 为每个玩家生成唯一的 `sessionId`
- 可以使用 UUID 或用户ID作为 sessionId
- 支持多设备登录（不同sessionId）

### 2. 性能优化
- MongoDB 索引：在 `sceneId` 和 `sessionId` 字段上建立索引
- 缓存热门场景数据
- AI调用使用异步模式（已实现）

### 3. 剧情设计建议
- 每个场景至少提供一个DB选项和一个AI选项
- DB剧情：精心设计的主线剧情
- AI剧情：为玩家提供探索和创造的空间
- 保持前置剧情简洁（AI上下文限制）

### 4. 错误处理
- 场景不存在时的降级处理
- AI生成失败时的重试机制
- 网络异常时的用户提示

## 扩展功能建议

### 1. 多人协作模式
- 实现多个玩家共享同一个游戏进度
- 投票决定选择方向

### 2. 存档系统
- 允许玩家保存多个游戏存档
- 支持回溯到历史选择点

### 3. 成就系统
- 根据玩家的选择路径解锁成就
- 统计玩家的游戏数据

### 4. 剧情分享
- 允许玩家分享自己的AI生成剧情
- 社区投票优质剧情

## 常见问题

### Q1: MongoDB连接失败？
**A:** 检查MongoDB是否正常运行：
```bash
docker ps | grep mongodb
# 或
mongosh
```

### Q2: AI生成剧情速度慢？
**A:** 
- 检查网络连接
- 考虑使用更快的模型（如 `qwen-turbo`）
- 减少前置剧情的长度

### Q3: 如何添加更多剧本？
**A:** 
1. 在MongoDB中直接插入Scene文档
2. 修改 `GameDataInitializer.java` 添加更多场景
3. 使用API动态创建场景

## 参考资料

- [Spring AI Alibaba 文档](https://github.com/alibaba/spring-ai-alibaba)
- [Spring AI Graph 文档](https://sca.aliyun.com/ai/)
- [DashScope API](https://dashscope.aliyun.com/)

## 许可证

Apache License 2.0

## 贡献

欢迎提交 Issue 和 Pull Request！

---

**祝您游戏愉快！** 🎮✨

