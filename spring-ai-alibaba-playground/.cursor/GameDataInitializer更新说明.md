# GameDataInitializer 更新说明

## 修改概述

将 `GameDataInitializer` 简化为**只初始化第一幕场景**，使用新的对话事件结构。

---

## 核心变更

### 1. 只初始化场景1

**修改前**：
- 初始化5个场景（场景1-5）
- 每个场景使用 `content` 字段存储文本

**修改后**：
- **只初始化场景1（第一幕）**
- 使用 `List<SceneEvent>` 存储对话事件
- 添加 `summary` 字段

---

### 2. 对话事件结构

**第一幕包含4个对话事件**：

| 事件ID | Speaker | 内容 | 情感 | Next |
|--------|---------|------|------|------|
| d1 | DM | 你是一名刚刚大学毕业的年轻人... | 平静 | d2 |
| d2 | DM | 某天，你收到了一封神秘的邀请函... | 好奇 | d3 |
| d3 | 邀请函 | 来吧，这里有你一直在寻找的答案。 | 神秘 | d4 |
| d4 | DM | 你站在家门口，手里拿着这封邀请函... | 犹豫 | null |

---

### 3. 选项配置

**两个选项**：
1. **剧本选项（db）**：
   - 文本：`"接受邀请，前往庄园"`
   - 类型：`"db"`
   - 下一场景：`2`

2. **AI选项**：
   - 文本：`"让AI帮我想一个其他选择"`
   - 类型：`"ai"`
   - 下一场景：`null`

---

### 4. 检查逻辑

```java
// 只检查场景1是否存在
if (sceneRepository.findBySceneId(1).isPresent()) {
    log.info("场景1已存在，跳过初始化");
    return;
}
```

**逻辑**：
- 如果数据库中已存在 `sceneId=1` 的场景，跳过初始化
- 否则创建第一幕场景

---

## 代码结构

### 导入的新类

```java
import com.alibaba.cloud.ai.application.entity.game.DialogueEvent;
import com.alibaba.cloud.ai.application.entity.game.SceneEvent;
```

### 初始化方法

```java
private void initializeFirstScene() {
    Scene scene1 = new Scene();
    scene1.setSceneId(1);
    scene1.setTitle("神秘的邀请");
    
    // 1. 创建对话事件列表
    List<SceneEvent> events = new ArrayList<>();
    
    // 添加4个DialogueEvent对象
    // d1 -> d2 -> d3 -> d4 (null)
    
    // 2. 设置事件列表
    scene1.setEvents(events);
    
    // 3. 设置摘要
    scene1.setSummary("你收到神秘邀请函，决定是否前往古老庄园");
    
    // 4. 创建选项
    List<SceneOption> options = new ArrayList<>();
    options.add(new SceneOption("接受邀请，前往庄园", "db", 2));
    options.add(new SceneOption("让AI帮我想一个其他选择", "ai", null));
    scene1.setOptions(options);
    
    // 5. 保存
    sceneRepository.save(scene1);
}
```

---

## 预期行为

### 首次启动

```
开始初始化第一幕场景数据...
✅ 第一幕场景初始化完成
   - 场景ID: 1
   - 标题: 神秘的邀请
   - 对话数: 4
   - 选项数: 2
第一幕场景初始化完成！
```

### 再次启动

```
场景1已存在，跳过初始化
```

---

## 完整修改清单

- ✅ 添加 `DialogueEvent` 和 `SceneEvent` 导入
- ✅ 修改检查逻辑：从 `count() > 0` 改为 `findBySceneId(1).isPresent()`
- ✅ 删除场景2-5的初始化代码
- ✅ 重写 `initializeFirstScene()` 方法
- ✅ 使用对话事件结构创建第一幕
- ✅ 设置摘要字段
- ✅ 配置2个选项（1个db，1个ai）

---

## 与游戏流程的配合

### 场景1 → 场景2（db路径）

当玩家选择"接受邀请，前往庄园"：
1. `routing_agent` 识别 `type=db`，路由到 `dbStoryNode`
2. `dbStoryNode` 从 `Scene` 表查询 `sceneId=2`
3. 如果存在场景2，返回其 `events` 和 `options`
4. 如果不存在，需要管理员添加场景2数据

### 场景1 → AI生成（ai路径）

当玩家选择"让AI帮我想一个其他选择"：
1. `routing_agent` 识别 `type=ai`，路由到 `aiStoryGenerate`
2. AI根据场景1的摘要生成新的对话事件
3. 返回生成的 `events` 和 `options`

---

## 注意事项

1. **场景2需要手动添加**：
   - 如果希望db路径正常工作，需要手动在数据库中添加 `sceneId=2` 的场景
   - 或者通过迁移脚本批量导入

2. **配置开关**：
   - 通过 `application.properties` 控制：
   ```properties
   game.data.init=true  # 开启初始化
   ```

3. **幂等性**：
   - 多次启动不会重复创建场景1
   - 如果需要重新初始化，先手动删除 `sceneId=1` 的记录

---

## 测试验证

### 1. 首次启动测试
```bash
# 清空数据库
# 重启应用
# 检查日志：应显示"✅ 第一幕场景初始化完成"
```

### 2. 查询场景1
```bash
GET /game/scene/1

# 应返回：
{
  "sceneId": 1,
  "title": "神秘的邀请",
  "events": [
    {"id": "d1", "speaker": "DM", "content": "...", ...},
    {"id": "d2", "speaker": "DM", "content": "...", ...},
    {"id": "d3", "speaker": "邀请函", "content": "...", ...},
    {"id": "d4", "speaker": "DM", "content": "...", ...}
  ],
  "options": [
    {"text": "接受邀请，前往庄园", "type": "db", "nextSceneId": 2},
    {"text": "让AI帮我想一个其他选择", "type": "ai", "nextSceneId": null}
  ],
  "summary": "你收到神秘邀请函，决定是否前往古老庄园"
}
```

### 3. 游戏流程测试
```bash
# 测试选择选项1（db路径）
POST /game/choice
{
  "sessionId": "test-session",
  "choiceText": "接受邀请，前往庄园"
}

# 应返回场景2的内容（如果场景2存在）
```

---

## 后续工作

1. **添加场景2-5**：
   - 手动或通过脚本添加后续场景
   - 每个场景使用 `List<SceneEvent>` 结构

2. **数据迁移**：
   - 如果有旧的 `content` 字段数据，需要转换为 `events` 结构
   - 参考 `DataMigrationService`

3. **前端对接**：
   - 确认前端能正确解析 `events` 数组
   - 支持显示 `speaker`, `content`, `emotion` 等字段

