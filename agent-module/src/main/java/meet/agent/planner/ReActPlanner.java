package meet.agent.planner;

import meet.agent.monitor.MonitorMetrics;
import meet.agent.service.chat.ChatProvider;
import meet.agent.service.chat.ChatProviderFactory;
import meet.agent.tool.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * ReAct 规划器。
 * <p>
 * M8 核心实现：手动实现 ReAct（Reasoning + Acting）循环。
 * <p>
 * 原理：
 * 1. 构建 ReAct 格式 system prompt，要求 LLM 按 "Thought → Action → Observation" 格式输出
 * 2. 调用 LLM，解析返回文本提取 Thought 和 Action
 * 3. 如果有 Action，找到对应工具执行，获取 Observation
 * 4. 将 Observation 加入对话历史，再次调用 LLM
 * 5. 循环直到 LLM 输出 "Final Answer" 或达到最大迭代次数
 * <p>
 * 与 Spring AI 自动工具调用的区别：
 * - Spring AI 的自动工具调用是黑盒，看不到中间步骤
 * - ReActPlanner 手动控制每一步，可记录完整推理链（Thought/Action/Observation）
 */
@Service
public class ReActPlanner {

    private static final Logger logger = LoggerFactory.getLogger(ReActPlanner.class);

    /** 最大迭代次数，防止死循环 */
    private static final int MAX_ITERATIONS = 10;

    @Autowired
    private ChatProviderFactory chatProviderFactory;

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private MonitorMetrics monitorMetrics;

    /**
     * 执行 ReAct 循环。
     *
     * @param question     用户问题，如 "查北京和上海天气并比较哪个适合跑步"
     * @param providerCode 模型提供商代码（1=智谱，2=千问）
     * @param toolNames    当前角色绑定的工具名称列表
     * @return ReActResult，包含最终答案和完整推理步骤
     */
    public ReActResult execute(String question, int providerCode, List<String> toolNames) {
        long reactStart = System.currentTimeMillis();
        boolean reactSuccess = true;
        try {
            return doExecute(question, providerCode, toolNames);
        } catch (Exception e) {
            reactSuccess = false;
            throw e;
        } finally {
            monitorMetrics.recordStage("react_planning", System.currentTimeMillis() - reactStart, reactSuccess);
        }
    }

    private ReActResult doExecute(String question, int providerCode, List<String> toolNames) {
        ChatProvider provider = chatProviderFactory.getProvider(providerCode);
        List<ToolCallback> availableTools = toolRegistry.getToolsByNames(toolNames);

        // 即使当前角色未绑定工具，也允许执行 ReAct。
        // LLM 在没有工具时会直接输出 Final Answer，退化为普通对话模式。

        // 构建 ReAct system prompt
        String systemPrompt = buildReActPrompt(availableTools);

        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(systemPrompt));
        messages.add(new UserMessage("Question: " + question + "\nThought:"));

        List<ReActStep> steps = new ArrayList<>();

        // 死循环检测：记录最近几步的错误模式
        String lastErrorAction = null;
        int consecutiveErrorCount = 0;

        for (int i = 0; i < MAX_ITERATIONS; i++) {
            logger.debug("ReAct iteration {}/{}, messages size: {}", i + 1, MAX_ITERATIONS, messages.size());

            // 调用 LLM，userMessage 传空字符串（消息已通过 messages 列表完整传入）
            String response = provider.chat("", messages);
            logger.debug("ReAct LLM response: {}", response);

            // 解析响应
            ReActStep step = parseResponse(response);
            step.setStepNumber(i + 1);
            steps.add(step);

            // 检查是否得到最终答案
            if (step.isFinalAnswer()) {
                return new ReActResult(step.getFinalAnswer(), steps);
            }

            // 执行工具
            String observation = executeTool(step.getAction(), step.getActionInput(), availableTools);
            step.setObservation(observation);
            logger.debug("ReAct tool observation: {}", observation);

            // 死循环检测：连续 3 次同一个 Action 报错，则强制提示 LLM 直接给出答案
            if (observation.startsWith("Error:")) {
                if (step.getAction() != null && step.getAction().equals(lastErrorAction)) {
                    consecutiveErrorCount++;
                    if (consecutiveErrorCount >= 2) {
                        observation = observation + "\n【警告】该工具已连续调用失败，请停止重试，直接基于已有信息输出 Final Answer。";
                    }
                } else {
                    lastErrorAction = step.getAction();
                    consecutiveErrorCount = 1;
                }
            } else {
                lastErrorAction = null;
                consecutiveErrorCount = 0;
            }

            // 将 LLM 的思考和 Observation 加入对话历史
            messages.add(new AssistantMessage(response));
            messages.add(new UserMessage("Observation: " + observation + "\nThought:"));
        }

        return new ReActResult("达到最大迭代次数（" + MAX_ITERATIONS + "次），未能完成推理", steps, false);
    }

    /**
     * 构建 ReAct system prompt。
     * <p>
     * 包含工具列表和严格的输出格式要求，驱动 LLM 按 ReAct 范式思考。
     */
    private String buildReActPrompt(List<ToolCallback> tools) {
        StringBuilder sb = new StringBuilder();
        sb.append("Answer the following questions as best you can. ");
        sb.append("You have access to the following tools:\n\n");

        for (ToolCallback tool : tools) {
            sb.append(tool.getToolDefinition().name()).append(": ")
              .append(tool.getToolDefinition().description()).append("\n");
        }

        String toolNames = tools.stream()
                .map(t -> t.getToolDefinition().name())
                .collect(Collectors.joining(", "));

        sb.append("\nUse the following format:\n\n");
        sb.append("Question: the input question you must answer\n");
        sb.append("Thought: you should always think about what to do\n");
        sb.append("Action: the action to take, should be one of [").append(toolNames).append("]\n");
        sb.append("Action Input: the input to the action (must be valid JSON)\n");
        sb.append("Observation: the result of the action\n");
        sb.append("... (this Thought/Action/Action Input/Observation can repeat N times)\n");
        sb.append("Thought: I now know the final answer\n");
        sb.append("Final Answer: the final answer to the original input question\n");
        sb.append("\nImportant:\n");
        sb.append("- Action Input 必须是合法的 JSON 字符串\n");
        sb.append("- 如果不需要工具，直接输出 Final Answer\n");
        sb.append("- 每次只输出一个 Thought 和一个 Action（或 Final Answer）\n");
        sb.append("- 如果工具调用返回 Error，请仔细阅读错误信息并修正参数，不要重复同样的错误调用\n");
        sb.append("- 如果工具连续 2 次调用失败，请停止重试，直接基于已有信息输出 Final Answer\n");
        sb.append("\nBegin!\n");

        return sb.toString();
    }

    /**
     * 解析 LLM 响应，提取 Thought/Action/Action Input/Final Answer。
     */
    private ReActStep parseResponse(String response) {
        ReActStep step = new ReActStep();
        step.setRawResponse(response);

        // 提取 Thought（遇到 Action 或 Final Answer 之前的内容）
        String thought = extractPattern(response, "Thought:\\s*(.+?)(?=Action:|Final Answer:|$)");
        step.setThought(thought != null ? thought.trim() : "");

        // 检查是否是 Final Answer
        String finalAnswer = extractPattern(response, "Final Answer:\\s*(.+)");
        if (finalAnswer != null && !finalAnswer.trim().isEmpty()) {
            step.setFinalAnswer(finalAnswer.trim());
            return step;
        }

        // 提取 Action
        String action = extractPattern(response, "Action:\\s*(\\w+)");
        step.setAction(action != null ? action.trim() : "");

        // 提取 Action Input
        String actionInput = extractPattern(response, "Action Input:\\s*(.+?)(?=Observation:|$)");
        step.setActionInput(actionInput != null ? actionInput.trim() : "");

        return step;
    }

    /**
     * 使用正则提取匹配内容。
     */
    private String extractPattern(String text, String regex) {
        if (text == null) return null;
        Pattern pattern = Pattern.compile(regex, Pattern.DOTALL);
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    /**
     * 根据 Action 名称找到对应工具并执行。
     */
    private String executeTool(String actionName, String actionInput, List<ToolCallback> tools) {
        if (actionName == null || actionName.isEmpty()) {
            return "Error: no action specified";
        }

        for (ToolCallback tool : tools) {
            if (tool.getToolDefinition().name().equals(actionName)) {
                try {
                    return tool.call(actionInput);
                } catch (Exception e) {
                    logger.error("ReAct tool execution failed: {} with input {}", actionName, actionInput, e);
                    return "Error: " + e.getMessage();
                }
            }
        }

        logger.warn("ReAct tool not found: {}", actionName);
        return "Error: tool not found: " + actionName;
    }
}
