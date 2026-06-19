package meet.agent.service.prompt;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 角色配置，从 application.yml 加载各角色的 system prompt 和关联工具。
 * <p>
 * 配置示例：
 * <pre>
 * agent:
 *   roles:
 *     default:
 *       systemPrompt: "你是一个 helpful 的 AI 助手..."
 *       tools: [getWeather, calculate]
 *     coder:
 *       systemPrompt: "你是一个资深程序员..."
 *       tools: [calculate]
 *     translator:
 *       systemPrompt: "你是一个专业翻译..."
 *       tools: []
 * </pre>
 * <p>
 * 如果请求的角色不存在，回退到 default；如果 default 也未配置，返回空字符串。
 * 工具绑定支持动态扩展：后续可在前端让用户自定义角色的工具组合。
 */
@Component
@ConfigurationProperties(prefix = "agent")
public class AgentRoleConfig {

    private Map<String, RoleDefinition> roles = new HashMap<>();

    public Map<String, RoleDefinition> getRoles() {
        return roles;
    }

    public void setRoles(Map<String, RoleDefinition> roles) {
        this.roles = roles;
    }

    /**
     * 获取指定角色的 system prompt。
     *
     * @param role 角色名，如 "default", "coder"
     * @return system prompt 文本；角色不存在返回 default 的 prompt；default 也不存在返回 ""
     */
    public String getSystemPrompt(String role) {
        if (role == null || role.isEmpty()) {
            role = "default";
        }
        RoleDefinition definition = roles.get(role);
        if (definition != null && definition.getSystemPrompt() != null) {
            return definition.getSystemPrompt();
        }
        // 回退到 default
        RoleDefinition defaultDef = roles.get("default");
        if (defaultDef != null && defaultDef.getSystemPrompt() != null) {
            return defaultDef.getSystemPrompt();
        }
        return "";
    }

    /**
     * 获取指定角色绑定的工具名称列表。
     *
     * @param role 角色名
     * @return 工具名称列表；角色不存在返回 default 的工具列表；default 也不存在返回空列表
     */
    public List<String> getToolNames(String role) {
        if (role == null || role.isEmpty()) {
            role = "default";
        }
        RoleDefinition definition = roles.get(role);
        if (definition != null && definition.getTools() != null) {
            return new ArrayList<>(definition.getTools());
        }
        // 回退到 default
        RoleDefinition defaultDef = roles.get("default");
        if (defaultDef != null && defaultDef.getTools() != null) {
            return new ArrayList<>(defaultDef.getTools());
        }
        return new ArrayList<>();
    }

    public static class RoleDefinition {
        private String systemPrompt = "";
        private List<String> tools = new ArrayList<>();

        public String getSystemPrompt() {
            return systemPrompt;
        }

        public void setSystemPrompt(String systemPrompt) {
            this.systemPrompt = systemPrompt;
        }

        public List<String> getTools() {
            return tools;
        }

        public void setTools(List<String> tools) {
            this.tools = tools != null ? tools : new ArrayList<>();
        }
    }
}
