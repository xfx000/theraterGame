# AI橙光游戏 - 数据库设计文档

## 📋 数据库概览

**数据库：** SQLite  
**文件位置：** `db/saa.db`  
**ORM框架：** Hibernate (JPA)

### 配置

```yaml
spring:
  datasource:
    url: jdbc:sqlite:db/saa.db
    driver-class-name: org.sqlite.JDBC
  jpa:
    database-platform: org.hibernate.community.dialect.SQLiteDialect
    hibernate:
      ddl-auto: update
```

### 表概览

| 表名 | 说明 | 关系 |
|------|------|------|
| player_states | 玩家状态主表 | 1:N → history |
| player_story_history | 玩家剧情历史 | N:1 → player_states |
| player_choice_history | 玩家选择历史 | N:1 → player_states |
| scenes | 场景主表 | 1:N → options |
| scene_options | 场景选项 | N:1 → scenes |
| scene_previous_ids | 场景前置关系 | N:1 → scenes |

---

## 1. 玩家状态表 (player_states)

**存储玩家的游戏状态**

### 表结构

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO | 主键 |
| session_id | VARCHAR(255) | UNIQUE, NOT NULL | 玩家会话ID |
| current_scene_id | INTEGER | | 当前场景ID |

### SQL

```sql
CREATE TABLE player_states (
    id BIGINT PRIMARY KEY AUTOINCREMENT,
    session_id VARCHAR(255) NOT NULL UNIQUE,
    current_scene_id INTEGER
);
```

### Java实体

```java
@Entity
@Table(name = "player_states")
public class PlayerState {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(unique = true, nullable = false)
    private String sessionId;
    
    private Integer currentSceneId;
}
```

---

## 2. 剧情历史表 (player_story_history)

**存储玩家经历的剧情内容**

### 表结构

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| player_state_id | BIGINT | FK | 关联player_states.id |
| story_order | INTEGER | | 剧情顺序 |
| story | VARCHAR(10000) | | 剧情内容 |

**复合主键：** `(player_state_id, story_order)`

### SQL

```sql
CREATE TABLE player_story_history (
    player_state_id BIGINT NOT NULL,
    story_order INTEGER NOT NULL,
    story VARCHAR(10000),
    PRIMARY KEY (player_state_id, story_order),
    FOREIGN KEY (player_state_id) REFERENCES player_states(id)
);
```

### Java实体

```java
@ElementCollection(fetch = FetchType.EAGER)
@CollectionTable(name = "player_story_history", 
    joinColumns = @JoinColumn(name = "player_state_id"))
@Column(name = "story", length = 10000)
@OrderColumn(name = "story_order")
private List<String> storyHistory = new ArrayList<>();
```

---

## 3. 选择历史表 (player_choice_history)

**存储玩家的选择记录**

### 表结构

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| player_state_id | BIGINT | FK | 关联player_states.id |
| choice_order | INTEGER | | 选择顺序 |
| scene_id | INTEGER | | 做出选择时的场景ID |
| choice_text | VARCHAR(1000) | | 选择文本 |
| choice_type | VARCHAR(50) | | `db` 或 `ai` |

**复合主键：** `(player_state_id, choice_order)`

### SQL

```sql
CREATE TABLE player_choice_history (
    player_state_id BIGINT NOT NULL,
    choice_order INTEGER NOT NULL,
    scene_id INTEGER,
    choice_text VARCHAR(1000),
    choice_type VARCHAR(50),
    PRIMARY KEY (player_state_id, choice_order),
    FOREIGN KEY (player_state_id) REFERENCES player_states(id)
);
```

### Java实体

```java
@Embeddable
public static class ChoiceRecord {
    @Column(name = "scene_id")
    private Integer sceneId;
    
    @Column(name = "choice_text", length = 1000)
    private String choiceText;
    
    @Column(name = "choice_type")
    private String choiceType;
}

@ElementCollection(fetch = FetchType.EAGER)
@CollectionTable(name = "player_choice_history",
    joinColumns = @JoinColumn(name = "player_state_id"))
@OrderColumn(name = "choice_order")
private List<ChoiceRecord> choiceHistory = new ArrayList<>();
```

---

## 4. 场景主表 (scenes)

**存储游戏剧本场景**

### 表结构

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, AUTO | 主键 |
| scene_id | INTEGER | UNIQUE, NOT NULL | 场景ID（1-20） |
| title | VARCHAR(500) | | 场景标题 |
| content | VARCHAR(10000) | | 剧情内容 |

### SQL

```sql
CREATE TABLE scenes (
    id BIGINT PRIMARY KEY AUTOINCREMENT,
    scene_id INTEGER NOT NULL UNIQUE,
    title VARCHAR(500),
    content VARCHAR(10000)
);
```

### Java实体

```java
@Entity
@Table(name = "scenes")
public class Scene {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(unique = true, nullable = false)
    private Integer sceneId;
    
    @Column(length = 500)
    private String title;
    
    @Column(length = 10000)
    private String content;
}
```

---

## 5. 场景选项表 (scene_options)

**存储场景的可选选项**

### 表结构

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| scene_id | BIGINT | FK | 关联scenes.id |
| option_order | INTEGER | | 选项顺序 |
| option_text | VARCHAR(1000) | | 选项文本 |
| option_type | VARCHAR(50) | | `db` 或 `ai` |
| next_scene_id | INTEGER | | 下一场景ID（type=db时有值） |

**复合主键：** `(scene_id, option_order)`

### SQL

```sql
CREATE TABLE scene_options (
    scene_id BIGINT NOT NULL,
    option_order INTEGER NOT NULL,
    option_text VARCHAR(1000),
    option_type VARCHAR(50),
    next_scene_id INTEGER,
    PRIMARY KEY (scene_id, option_order),
    FOREIGN KEY (scene_id) REFERENCES scenes(id)
);
```

### Java实体

```java
@Embeddable
public class SceneOption {
    @Column(name = "option_text", length = 1000)
    private String text;
    
    @Column(name = "option_type")
    private String type;
    
    @Column(name = "next_scene_id")
    private Integer nextSceneId;
}

@ElementCollection(fetch = FetchType.EAGER)
@CollectionTable(name = "scene_options",
    joinColumns = @JoinColumn(name = "scene_id"))
@OrderColumn(name = "option_order")
private List<SceneOption> options;
```

---

## 6. 场景前置关系表 (scene_previous_ids)

**存储场景的前置场景ID**

### 表结构

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| scene_id | BIGINT | FK | 关联scenes.id |
| previous_order | INTEGER | | 前置顺序 |
| previous_scene_id | INTEGER | | 前置场景ID |

**复合主键：** `(scene_id, previous_order)`

### SQL

```sql
CREATE TABLE scene_previous_ids (
    scene_id BIGINT NOT NULL,
    previous_order INTEGER NOT NULL,
    previous_scene_id INTEGER,
    PRIMARY KEY (scene_id, previous_order),
    FOREIGN KEY (scene_id) REFERENCES scenes(id)
);
```

---

## 7. 关系图

```
player_states (1)
    │
    ├─→ (N) player_story_history
    └─→ (N) player_choice_history

scenes (1)
    │
    ├─→ (N) scene_options
    └─→ (N) scene_previous_ids
```

---

## 8. 示例数据

### 场景数据

```sql
-- 第一幕
INSERT INTO scenes (scene_id, title, content) VALUES (
    1, 
    '神秘的邀请函',
    '你是一名刚刚大学毕业的年轻人...'
);

-- 场景选项
INSERT INTO scene_options 
    (scene_id, option_order, option_text, option_type, next_scene_id) 
VALUES 
    (1, 0, '接受邀请，前往庄园', 'db', 2),
    (1, 1, '让AI帮我想一个其他选择', 'ai', NULL);
```

### 玩家数据

```sql
-- 玩家状态
INSERT INTO player_states (session_id, current_scene_id) 
VALUES ('player001', 2);

-- 剧情历史
INSERT INTO player_story_history 
    (player_state_id, story_order, story) 
VALUES
    (1, 0, '你是一名刚刚大学毕业的年轻人...'),
    (1, 1, '你决定接受邀请...');

-- 选择历史
INSERT INTO player_choice_history 
    (player_state_id, choice_order, scene_id, choice_text, choice_type) 
VALUES
    (1, 0, 1, '接受邀请，前往庄园', 'db');
```

---

## 9. 常用查询

```sql
-- 查询玩家状态
SELECT * FROM player_states WHERE session_id = 'player001';

-- 查询玩家剧情历史
SELECT ps.session_id, psh.story
FROM player_states ps
JOIN player_story_history psh ON ps.id = psh.player_state_id
WHERE ps.session_id = 'player001'
ORDER BY psh.story_order;

-- 查询场景及选项
SELECT s.scene_id, s.title, so.option_text, so.option_type
FROM scenes s
LEFT JOIN scene_options so ON s.id = so.scene_id
WHERE s.scene_id = 1;

-- 统计数据
SELECT 
    (SELECT COUNT(*) FROM player_states) as 玩家数,
    (SELECT COUNT(*) FROM scenes) as 场景数;
```

---

## 10. 完整建表脚本

```sql
-- 玩家相关表
CREATE TABLE player_states (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id VARCHAR(255) NOT NULL UNIQUE,
    current_scene_id INTEGER
);

CREATE TABLE player_story_history (
    player_state_id INTEGER NOT NULL,
    story_order INTEGER NOT NULL,
    story VARCHAR(10000),
    PRIMARY KEY (player_state_id, story_order),
    FOREIGN KEY (player_state_id) REFERENCES player_states(id)
);

CREATE TABLE player_choice_history (
    player_state_id INTEGER NOT NULL,
    choice_order INTEGER NOT NULL,
    scene_id INTEGER,
    choice_text VARCHAR(1000),
    choice_type VARCHAR(50),
    PRIMARY KEY (player_state_id, choice_order),
    FOREIGN KEY (player_state_id) REFERENCES player_states(id)
);

-- 场景相关表
CREATE TABLE scenes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    scene_id INTEGER NOT NULL UNIQUE,
    title VARCHAR(500),
    content VARCHAR(10000)
);

CREATE TABLE scene_options (
    scene_id INTEGER NOT NULL,
    option_order INTEGER NOT NULL,
    option_text VARCHAR(1000),
    option_type VARCHAR(50),
    next_scene_id INTEGER,
    PRIMARY KEY (scene_id, option_order),
    FOREIGN KEY (scene_id) REFERENCES scenes(id)
);

CREATE TABLE scene_previous_ids (
    scene_id INTEGER NOT NULL,
    previous_order INTEGER NOT NULL,
    previous_scene_id INTEGER,
    PRIMARY KEY (scene_id, previous_order),
    FOREIGN KEY (scene_id) REFERENCES scenes(id)
);
```

---

## 💡 重要说明

### 字段长度限制

| 字段用途 | 最大长度 |
|---------|---------|
| sessionId | 255 |
| title | 500 |
| content | 10000 |
| choiceText | 1000 |
| optionText | 1000 |

### 类型说明

- **choiceType / optionType**
  - `db`: 数据库预设，nextSceneId有值
  - `ai`: AI生成，nextSceneId为null

### MongoDB迁移

已从MongoDB迁移到SQLite：
- `@Document` → `@Entity`
- `@Id (String)` → `@Id (Long) + @GeneratedValue`
- 集合字段使用 `@ElementCollection`

详见：[迁移文档](./MONGODB_TO_SQLITE_MIGRATION.md)

---

**文档版本：** v1.0  
**更新日期：** 2025-10-15
