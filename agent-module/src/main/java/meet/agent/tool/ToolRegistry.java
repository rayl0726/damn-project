package meet.agent.tool;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 工具注册表。
 * <p>
 * 收集 Spring 容器中所有 {@link ToolCallback} bean，为上层对话服务提供统一的工具查询入口。
 * Spring AI 1.0.0 的自动配置会自动把 {@code ToolCallback} bean 注入到 ChatModel，
 * 本类主要用于业务层查看有哪些工具可用，以及按需传入特定工具子集。
 * <p>
 * 支持按名称过滤：角色切换时只传入该角色绑定的工具，避免 LLM "选错"工具。
 */
@Component
public class ToolRegistry {

    private final List<ToolCallback> tools;

    @Autowired
    public ToolRegistry(List<ToolCallback> tools) {
        this.tools = tools != null ? new ArrayList<>(tools) : Collections.emptyList();
    }

    /**
     * 获取所有已注册的工具。
     */
    public List<ToolCallback> getAllTools() {
        return Collections.unmodifiableList(tools);
    }

    /**
     * 按工具名称列表过滤，返回匹配的工具。
     * <p>
     * 用于角色-工具绑定：根据当前角色配置的工具名，只传入相关工具给 LLM。
     *
     * @param names 工具名称列表，如 ["getWeather", "calculate"]
     * @return 匹配的工具列表；若 names 为空则返回空列表
     */
    public List<ToolCallback> getToolsByNames(List<String> names) {
        if (names == null || names.isEmpty()) {
            return Collections.emptyList();
        }
        List<ToolCallback> result = new ArrayList<>();
        for (ToolCallback tool : tools) {
            if (names.contains(tool.getToolDefinition().name())) {
                result.add(tool);
            }
        }
        return result;
    }

    /**
     * 当前是否有可用工具。
     */
    public boolean hasTools() {
        return !tools.isEmpty();
    }

    /**
     * 获取工具数量。
     */
    public int size() {
        return tools.size();
    }
}
