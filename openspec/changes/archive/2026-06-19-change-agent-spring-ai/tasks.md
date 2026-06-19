# Tasks

- [x] 分析 Spring AI 1.0 API，确认 `OpenAiChatModel` + `ChatClient` 创建方式
- [x] 重构 `ZhipuChatProvider`：使用 `ChatClient` 替换 RestTemplate
- [x] 重构 `QwenChatProvider`：使用 `ChatClient` 替换 RestTemplate
- [x] 更新 `application.yml`：保持现有配置结构
- [x] 清理无用 import 和依赖
- [x] 编译验证
- [x] 运行 login-module 测试确保无回归
