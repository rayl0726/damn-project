package meet.agent.tool;

import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 天气查询工具（Mock 数据）。
 * <p>
 * 演示 Agent 调用外部 API 获取实时信息的能力。
 * 生产环境中可把 mock 数据替换为真实天气 API（如和风天气、OpenWeatherMap）。
 */
@Configuration
public class WeatherTool {

    /**
     * 天气查询请求参数。
     * <p>LLM 会根据参数 schema 自动生成调用参数。
     */
    public record WeatherRequest(String city) {
    }

    /**
     * 天气查询返回结果。
     */
    public record WeatherResponse(String city, String condition, int temperature, String suggestion) {
    }

    /**
     * 注册天气查询工具到 Spring 容器。
     * <p>
     * Spring AI 1.0.0 会自动收集所有 {@link org.springframework.ai.tool.ToolCallback} bean，
     * 并在 ChatClient 调用时通过 {@code toolCallbacks()} 传入。
     */
    @Bean
    public FunctionToolCallback<WeatherRequest, WeatherResponse> getWeatherTool() {
        return FunctionToolCallback.<WeatherRequest, WeatherResponse>builder(
                        "getWeather",
                        (req) -> {
                            // Mock 数据：实际生产环境应调用真实天气 API
                            String[] conditions = {"晴", "多云", "阴", "小雨"};
                            String condition = conditions[req.city().length() % conditions.length];
                            int temperature = 20 + (req.city().hashCode() % 15);
                            String suggestion = temperature > 28 ? "注意防晒" : "适合出行";
                            return new WeatherResponse(req.city(), condition, temperature, suggestion);
                        })
                .description("查询指定城市的天气情况，返回天气状况、温度和建议")
                .inputType(WeatherRequest.class)
                .build();
    }
}
