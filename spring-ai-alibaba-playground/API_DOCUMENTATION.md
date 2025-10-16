# AI橙光游戏 - API接口文档

## 📋 接口概览

| 接口名称 | 请求方法 | 路径 | 说明 |
|---------|---------|------|------|
| 开始游戏 | GET | `/api/game/start` | 获取玩家状态并返回第一幕场景 |
| 做出选择 | POST | `/api/game/choose` | 推进剧情（支持DB/AI两种模式） |

**基础URL：** `http://localhost:8080`

---

## 1. 开始游戏

### 请求

```
GET /api/game/start?sessionId={sessionId}
```

**参数：**

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| sessionId | String | 是 | 玩家唯一标识 |

### 响应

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

**字段说明：**

| 字段 | 类型 | 说明 |
|------|------|------|
| sceneId | Integer | 场景ID |
| title | String | 场景标题 |
| content | String | 剧情内容 |
| options | Array | 选项列表 |
| options[].text | String | 选项文本 |
| options[].type | String | `db`(预设) 或 `ai`(AI生成) |
| options[].nextSceneId | Integer | 下一场景ID（type=db时有值） |
| currentSceneId | Integer | 当前场景ID |

### 示例

```bash
curl "http://localhost:8080/api/game/start?sessionId=player001"
```

```javascript
// JavaScript
const response = await fetch(
  'http://localhost:8080/api/game/start?sessionId=player001'
);
const data = await response.json();
```

---

## 2. 做出选择

### 请求

```
POST /api/game/choose
Content-Type: application/json
```

**请求体：**

```json
{
  "sessionId": "player001",
  "choiceType": "db",
  "choiceText": "接受邀请，前往庄园",
  "nextSceneId": 2
}
```

**参数说明：**

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| sessionId | String | 是 | 玩家会话ID |
| choiceType | String | 是 | `db` 或 `ai` |
| choiceText | String | 是 | 玩家选择的文本 |
| nextSceneId | Integer | 条件 | type=db时必填，ai时为null |

### 响应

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

**字段说明：**

| 字段 | 类型 | 说明 |
|------|------|------|
| content | String | 本次剧情内容 |
| options | Array | 下一步选项 |
| currentSceneId | Integer | 当前场景ID |
| storyHistoryCount | Integer | 剧情总数 |

### 两种模式对比

#### DB模式（预设剧情）

```json
{
  "sessionId": "player001",
  "choiceType": "db",
  "choiceText": "接受邀请，前往庄园",
  "nextSceneId": 2
}
```

- ✅ 响应快速（<100ms）
- ✅ 剧情固定，质量稳定
- ❌ 选项有限

#### AI模式（AI生成）

```json
{
  "sessionId": "player001",
  "choiceType": "ai",
  "choiceText": "让AI帮我想一个其他选择",
  "nextSceneId": null
}
```

- ✅ 剧情无限，高度自由
- ✅ 根据上下文动态生成
- ❌ 响应较慢（5-15秒）
- ❌ 需要AI API密钥

### 示例

```bash
# DB模式
curl -X POST http://localhost:8080/api/game/choose \
  -H "Content-Type: application/json" \
  -d '{
    "sessionId": "player001",
    "choiceType": "db",
    "choiceText": "接受邀请，前往庄园",
    "nextSceneId": 2
  }'

# AI模式
curl -X POST http://localhost:8080/api/game/choose \
  -H "Content-Type: application/json" \
  -d '{
    "sessionId": "player001",
    "choiceType": "ai",
    "choiceText": "让AI帮我想一个其他选择",
    "nextSceneId": null
  }'
```

---

## 3. 游戏流程

```
开始游戏
   ↓
GET /api/game/start
   ↓
返回第一幕场景
   ↓
玩家选择选项
   ↓
POST /api/game/choose ← ┐
   ↓                    │
返回新剧情和选项        │
   ↓                    │
继续选择 ──────────────┘
```

### AI生成流程

```
1. 玩家选择 "type": "ai"
2. 系统获取前置剧情历史
3. 调用通义千问API（约5-15秒）
4. AI创作剧情（200-300字）
5. AI生成2个新选项
6. 返回JSON格式结果
```

---

## 4. 完整示例

### JavaScript示例

```javascript
class GameClient {
  constructor() {
    this.baseUrl = 'http://localhost:8080';
    this.sessionId = `player_${Date.now()}`;
  }

  async start() {
    const res = await fetch(
      `${this.baseUrl}/api/game/start?sessionId=${this.sessionId}`
    );
    return res.json();
  }

  async choose(option) {
    const res = await fetch(`${this.baseUrl}/api/game/choose`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        sessionId: this.sessionId,
        choiceType: option.type,
        choiceText: option.text,
        nextSceneId: option.nextSceneId
      })
    });
    return res.json();
  }
}

// 使用示例
const game = new GameClient();
const scene = await game.start();
console.log(scene.content);

const result = await game.choose(scene.options[0]);
console.log(result.content);
```

### React组件示例

```jsx
function GameComponent() {
  const [scene, setScene] = useState(null);
  const [loading, setLoading] = useState(false);
  const sessionId = `player_${Date.now()}`;

  useEffect(() => {
    fetch(`/api/game/start?sessionId=${sessionId}`)
      .then(res => res.json())
      .then(setScene);
  }, []);

  const handleChoice = async (option) => {
    setLoading(true);
    const res = await fetch('/api/game/choose', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        sessionId,
        choiceType: option.type,
        choiceText: option.text,
        nextSceneId: option.nextSceneId
      })
    });
    const result = await res.json();
    setScene({ ...result, title: `第 ${result.currentSceneId} 幕` });
    setLoading(false);
  };

  if (!scene) return <div>加载中...</div>;

  return (
    <div>
      <h2>{scene.title}</h2>
      <p>{scene.content}</p>
      {scene.options.map((opt, i) => (
        <button key={i} onClick={() => handleChoice(opt)} disabled={loading}>
          {opt.text} {opt.type === 'ai' && '🤖'}
        </button>
      ))}
      {loading && <p>AI创作中...</p>}
    </div>
  );
}
```

### HTTP测试文件

```http
### 1. 开始游戏
GET http://localhost:8080/api/game/start?sessionId=player001

### 2. DB选择
POST http://localhost:8080/api/game/choose
Content-Type: application/json

{
  "sessionId": "player001",
  "choiceType": "db",
  "choiceText": "接受邀请，前往庄园",
  "nextSceneId": 2
}

### 3. AI选择
POST http://localhost:8080/api/game/choose
Content-Type: application/json

{
  "sessionId": "player001",
  "choiceType": "ai",
  "choiceText": "让AI帮我想一个其他选择",
  "nextSceneId": null
}
```

---

## 5. 错误处理

| 状态码 | 说明 |
|--------|------|
| 200 | 成功 |
| 400 | 参数错误（缺少sessionId等） |
| 500 | 服务器错误（AI调用失败等） |

**常见错误：**

```json
// 缺少参数
{
  "status": 400,
  "error": "Required parameter 'sessionId' is not present"
}

// 游戏数据未初始化
{
  "error": "游戏数据未初始化，请先在数据库中创建场景数据"
}

// AI生成失败
{
  "content": "AI生成剧情时出错，请重试。",
  "options": []
}
```

---

## 💡 使用建议

1. **Session管理** - sessionId由前端生成，建议用UUID或时间戳
2. **AI模式加载提示** - AI生成约5-15秒，需显示loading状态
3. **错误重试** - 建议添加重试机制
4. **数据持久化** - 数据存储在SQLite，应用重启后保留

---

**文档版本：** v1.0  
**更新日期：** 2025-10-15
