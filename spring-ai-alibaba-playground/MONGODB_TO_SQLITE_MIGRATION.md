# MongoDB 到 SQLite 迁移说明

## 概述
本次迁移将游戏剧本数据存储从 MongoDB 改为 SQLite，使用 JPA 作为数据访问层。

## 修改的文件

### 1. 实体类修改

#### PlayerState.java
- 将 `@Document` 改为 `@Entity`
- 将 `@Id` 从 `org.springframework.data.annotation.Id` 改为 `jakarta.persistence.Id`
- ID 类型从 `String` 改为 `Long`，并添加自增策略
- 为 `sessionId` 添加唯一性和非空约束
- 使用 `@ElementCollection` 处理集合字段：
  - `storyHistory`: 使用 `@CollectionTable` 存储剧情历史
  - `choiceHistory`: 使用 `@CollectionTable` 存储选择历史
- 将内部类 `ChoiceRecord` 添加 `@Embeddable` 注解

#### Scene.java
- 将 `@Document` 改为 `@Entity`
- 将 `@Id` 从 `org.springframework.data.annotation.Id` 改为 `jakarta.persistence.Id`
- ID 类型从 `String` 改为 `Long`，并添加自增策略
- 为 `sceneId` 添加唯一性和非空约束
- 使用 `@ElementCollection` 处理集合字段：
  - `options`: 使用 `@CollectionTable` 存储场景选项
  - `previousSceneIds`: 使用 `@CollectionTable` 存储前置场景ID列表
- 添加字段长度限制以优化存储

#### SceneOption.java
- 添加 `@Embeddable` 注解，使其可以嵌入到 Scene 实体中
- 为字段添加 `@Column` 注解，指定列名和长度

### 2. Repository 修改

#### PlayerStateRepository.java
- 从 `MongoRepository<PlayerState, String>` 改为 `JpaRepository<PlayerState, Long>`
- 删除 MongoDB 相关导入

#### SceneRepository.java
- 从 `MongoRepository<Scene, String>` 改为 `JpaRepository<Scene, Long>`
- 删除 MongoDB 相关导入

### 3. 配置文件修改

#### application-dev.yml
- 删除整个 MongoDB 配置块（`spring.data.mongodb`）
- 将 `hibernate.ddl-auto` 从 `create-drop` 改为 `update`（开发环境）

#### application-prod.yml
- 将 `hibernate.ddl-auto` 从 `create-drop` 改为 `update`（生产环境）
- 将 `show-sql` 从 `true` 改为 `false`（生产环境不需要显示 SQL）

#### logback-spring.xml
- 删除 MongoDB 日志配置：`<logger name="org.mongodb" level="warn"/>`

### 4. 依赖管理

#### pom.xml
- 删除 MongoDB 依赖：
  ```xml
  <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-mongodb</artifactId>
  </dependency>
  ```

## 数据库表结构

迁移后，SQLite 会自动创建以下表：

### 主表
1. **player_states** - 玩家状态表
   - id (主键，自增)
   - session_id (唯一)
   - current_scene_id

2. **scenes** - 场景表
   - id (主键，自增)
   - scene_id (唯一)
   - title
   - content

### 关联表（通过 @ElementCollection 创建）
3. **player_story_history** - 玩家剧情历史
   - player_state_id (外键)
   - story
   - story_order

4. **player_choice_history** - 玩家选择历史
   - player_state_id (外键)
   - scene_id
   - choice_text
   - choice_type
   - choice_order

5. **scene_options** - 场景选项
   - scene_id (外键)
   - option_text
   - option_type
   - next_scene_id
   - option_order

6. **scene_previous_ids** - 场景前置ID
   - scene_id (外键)
   - previous_scene_id
   - previous_order

## 兼容性说明

### 不需要修改的代码
- **GameStateService.java** - 服务层代码无需修改，因为它使用的是业务ID（sceneId）而非主键ID
- **GameController.java** - 控制器代码无需修改
- **GameFlowFactory.java** - 工作流代码无需修改
- **GameDataInitializer.java** - 数据初始化代码无需修改

### 功能保持不变
- 所有查询方法（如 `findBySessionId`, `findBySceneId`）继续正常工作
- 数据保存和更新逻辑保持不变
- 集合字段（List）的操作方式保持不变

## 优势

1. **简化部署**：SQLite 是文件数据库，无需单独部署 MongoDB 服务
2. **更好的事务支持**：JPA 提供了更强大的事务管理能力
3. **统一技术栈**：整个项目使用统一的 JPA 技术栈
4. **开发友好**：JPA 的开发工具和调试工具更成熟

## 注意事项

1. **首次启动**：首次启动时，Hibernate 会自动创建表结构
2. **数据初始化**：`game.data.init=true` 配置会在数据库为空时自动创建示例场景
3. **数据迁移**：如果之前使用了 MongoDB 存储了数据，需要手动迁移数据到 SQLite

## 测试建议

1. 测试场景创建和查询
2. 测试玩家状态的保存和读取
3. 测试剧情历史和选择历史的记录
4. 测试 AI 生成的场景流程

## 完成状态

✅ 实体类迁移完成
✅ Repository 迁移完成
✅ 配置文件更新完成
✅ 依赖管理更新完成
✅ 代码编译检查通过
✅ 无 linter 错误


