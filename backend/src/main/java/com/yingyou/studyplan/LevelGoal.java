package com.yingyou.studyplan;

/**
 * 水平测试的六个学习目标模板：目标分、权重与用于匹配题库的考试路径。
 */
public enum LevelGoal {
    CET4("大学英语四级", new int[]{70, 72, 64, 65, 70, 60}, new int[]{25, 25, 15, 15, 12, 8}, "CET4"),
    CET6("大学英语六级", new int[]{78, 82, 74, 76, 80, 72}, new int[]{24, 26, 15, 15, 10, 10}, "CET6"),
    POSTGRAD("考研英语", new int[]{45, 85, 78, 80, 82, 82}, new int[]{0, 32, 23, 15, 13, 17}, "POSTGRAD"),
    IELTS_ACADEMIC("雅思", new int[]{82, 80, 82, 58, 78, 80}, new int[]{27, 25, 25, 3, 8, 12}, "IELTS_ACADEMIC"),
    TOEFL_IBT("托福", new int[]{85, 82, 80, 55, 80, 78}, new int[]{30, 25, 22, 3, 10, 10}, "TOEFL_IBT"),
    COMMUNICATION("英语熟练交流", new int[]{85, 65, 62, 65, 72, 65}, new int[]{38, 12, 12, 13, 15, 10}, "GENERAL");

    private final String label;
    private final int[] targets;
    private final int[] weights;
    private final String bankTrack;

    LevelGoal(String label, int[] targets, int[] weights, String bankTrack) {
        this.label = label;
        this.targets = targets;
        this.weights = weights;
        this.bankTrack = bankTrack;
    }

    public String label() {
        return label;
    }

    public int[] targets() {
        return targets;
    }

    public int[] weights() {
        return weights;
    }

    public String bankTrack() {
        return bankTrack;
    }

    public static LevelGoal fromCode(String code) {
        return LevelGoal.valueOf(code.trim().toUpperCase(java.util.Locale.ROOT));
    }
}
