package meet.agent.planner;

import java.util.List;

/**
 * ReAct 推理结果。
 * <p>
 * 包含最终答案和完整的推理步骤列表，用于返回给前端展示。
 */
public class ReActResult {

    /** 最终答案 */
    private String finalAnswer;

    /** 推理步骤列表 */
    private List<ReActStep> steps;

    /** 是否成功完成推理 */
    private boolean success;

    /** 失败原因（如达到最大迭代次数） */
    private String errorMessage;

    public ReActResult() {
    }

    public ReActResult(String finalAnswer, List<ReActStep> steps) {
        this.finalAnswer = finalAnswer;
        this.steps = steps;
        this.success = true;
    }

    public ReActResult(String errorMessage, List<ReActStep> steps, boolean success) {
        this.errorMessage = errorMessage;
        this.steps = steps;
        this.success = success;
    }

    // Getters and Setters
    public String getFinalAnswer() {
        return finalAnswer;
    }

    public void setFinalAnswer(String finalAnswer) {
        this.finalAnswer = finalAnswer;
    }

    public List<ReActStep> getSteps() {
        return steps;
    }

    public void setSteps(List<ReActStep> steps) {
        this.steps = steps;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}
