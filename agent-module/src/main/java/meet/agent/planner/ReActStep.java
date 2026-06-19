package meet.agent.planner;

/**
 * ReAct 循环中的单步记录。
 * <p>
 * M8 规划与推理的核心数据结构，记录每一步的 Thought/Action/Observation，
 * 便于前端展示推理过程和调试。
 */
public class ReActStep {

    /** 当前步数（从 1 开始） */
    private int stepNumber;

    /** LLM 的思考过程 */
    private String thought;

    /** 调用的工具名称 */
    private String action;

    /** 传递给工具的 JSON 参数 */
    private String actionInput;

    /** 工具执行后的返回结果 */
    private String observation;

    /** 如果是最终答案，存放答案内容 */
    private String finalAnswer;

    /** LLM 原始返回文本（用于调试） */
    private String rawResponse;

    public ReActStep() {
    }

    public boolean isFinalAnswer() {
        return finalAnswer != null && !finalAnswer.isEmpty();
    }

    // Getters and Setters
    public int getStepNumber() {
        return stepNumber;
    }

    public void setStepNumber(int stepNumber) {
        this.stepNumber = stepNumber;
    }

    public String getThought() {
        return thought;
    }

    public void setThought(String thought) {
        this.thought = thought;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getActionInput() {
        return actionInput;
    }

    public void setActionInput(String actionInput) {
        this.actionInput = actionInput;
    }

    public String getObservation() {
        return observation;
    }

    public void setObservation(String observation) {
        this.observation = observation;
    }

    public String getFinalAnswer() {
        return finalAnswer;
    }

    public void setFinalAnswer(String finalAnswer) {
        this.finalAnswer = finalAnswer;
    }

    public String getRawResponse() {
        return rawResponse;
    }

    public void setRawResponse(String rawResponse) {
        this.rawResponse = rawResponse;
    }
}
