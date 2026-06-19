package meet.agent.tool;

import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 计算器工具。
 * <p>
 * 演示 Agent 执行精确计算的能力。
 * LLM 在数学运算上容易出错，通过工具调用可保证计算结果准确。
 */
@Configuration
public class CalculatorTool {

    /**
     * 计算请求参数。
     *
     * @param a         第一个操作数
     * @param b         第二个操作数
     * @param operation 运算符：add(加)、subtract(减)、multiply(乘)、divide(除)
     */
    public record CalculatorRequest(double a, double b, String operation) {
    }

    /**
     * 计算返回结果。
     *
     * @param result     计算结果
     * @param expression 表达式字符串，如 "3 + 5 = 8"
     */
    public record CalculatorResponse(double result, String expression) {
    }

    /**
     * 注册计算器工具到 Spring 容器。
     */
    @Bean
    public FunctionToolCallback<CalculatorRequest, CalculatorResponse> calculateTool() {
        return FunctionToolCallback.<CalculatorRequest, CalculatorResponse>builder(
                        "calculate",
                        (req) -> {
                            if (req.operation() == null) {
                                throw new IllegalArgumentException(
                                        "参数错误：缺少 operation 字段。请使用 JSON 格式：{\"operation\":\"subtract\",\"a\":31.0,\"b\":21.0}，operation 仅支持 add/subtract/multiply/divide");
                            }
                            double result;
                            String opSymbol;
                            switch (req.operation()) {
                                case "add" -> {
                                    result = req.a() + req.b();
                                    opSymbol = "+";
                                }
                                case "subtract" -> {
                                    result = req.a() - req.b();
                                    opSymbol = "-";
                                }
                                case "multiply" -> {
                                    result = req.a() * req.b();
                                    opSymbol = "*";
                                }
                                case "divide" -> {
                                    if (req.b() == 0) {
                                        throw new IllegalArgumentException("除数不能为 0");
                                    }
                                    result = req.a() / req.b();
                                    opSymbol = "/";
                                }
                                default -> throw new IllegalArgumentException(
                                        "不支持的操作: " + req.operation() + "，仅支持 add/subtract/multiply/divide");
                            }
                            String expr = req.a() + " " + opSymbol + " " + req.b() + " = " + result;
                            return new CalculatorResponse(result, expr);
                        })
                .description("执行基础数学运算，支持加(add)、减(subtract)、乘(multiply)、除(divide)。调用时必须提供 operation、a、b 三个字段，例如 {\"operation\":\"subtract\",\"a\":31.0,\"b\":21.0}")
                .inputType(CalculatorRequest.class)
                .build();
    }
}
