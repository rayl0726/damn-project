# Design: AI Agent 对接 Spring AI

## 架构决策

保留已有的 `ChatProvider` 接口 + `ChatProviderFactory` 路由层，仅替换各 Provider 的**内部实现**。

原因：
- 路由层已满足开闭原则，新增厂商只需加实现类
- Spring AI 的 `ChatClient` 是厂商无关的抽象，每个 Provider 只需构造对应的 `OpenAiChatModel`（不同 base-url + api-key）

## 类图

```
AgentController
    │ inject
    ▼
ChatProviderFactory
    │ Map<Integer, ChatProvider>
    ├─→ ZhipuChatProvider  (ChatClient via OpenAiChatModel)
    └─→ QwenChatProvider   (ChatClient via OpenAiChatModel)
```

## 关键设计

### 1. 多厂商 ChatClient 构造
Spring AI 自动配置默认只创建一个 `OpenAiChatModel`。为了支持多厂商，各 Provider 手动构造：

```java
OpenAiApi api = OpenAiApi.builder()
    .baseUrl(baseUrl)
    .apiKey(apiKey)
    .build();

OpenAiChatOptions options = OpenAiChatOptions.builder()
    .model(model)
    .temperature(0.7)
    .build();

OpenAiChatModel chatModel = OpenAiChatModel.builder()
    .openAiApi(api)
    .defaultOptions(options)
    .build();

this.chatClient = ChatClient.create(chatModel);
```

### 2. 调用方式
```java
String reply = chatClient.prompt()
    .user(userMessage)
    .call()
    .content();
```

### 3. 配置
沿用现有 `application.yml` 结构，key 名不变：
```yaml
zhipu:
  api-key: xxx
  base-url: https://open.bigmodel.cn/api/paas/v4
  model: glm-4-flash

qwen:
  api-key: xxx
  base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
  model: qwen-turbo
```

## 删除的代码
- `RestTemplate` 手动 HTTP 调用
- `ObjectMapper` JSON 解析
- 手动拼装 messages / body Map
