package com.yingyou.studyplan;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class StudyPlanViews {

    private StudyPlanViews() {
    }

    public record AnswerResult(Integer axis, Boolean correct) {
    }

    public record LevelAssessmentRequest(String goal, List<AnswerResult> answers) {
    }

    public record SelfLevelRequest(String goal, String level) {
    }

    public record PriorityView(int axis, String label, Integer score, int target,
                               String difficulty, double gap) {
    }

    public record AssessmentReportView(UUID id, String goalCode, String goalLabel,
                                       List<Integer> scores, List<Integer> targets,
                                       List<Integer> weights, Integer coverage,
                                       List<PriorityView> priorities, Instant createdAt) {
    }

    public record FocusView(int axis, String label, Integer score, int target, String difficulty) {
    }

    public record SentencePreview(String id, String promptZh, String difficulty, String skill) {
    }

    public record WordView(String word, String meaning, String context, int band) {
    }

    public record StudyPlanDayView(UUID id, String date, int dayIndex, boolean today,
                                   List<FocusView> focus, String difficulty, int estimatedMinutes,
                                   String status, UUID practiceSessionId, int totalItems,
                                   int completedItems, List<SentencePreview> sentences,
                                   List<WordView> words) {
    }

    public record StudyPlanView(AssessmentReportView assessment, String today,
                                List<StudyPlanDayView> days) {
    }
}
