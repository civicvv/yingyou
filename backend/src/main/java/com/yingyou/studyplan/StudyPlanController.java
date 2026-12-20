package com.yingyou.studyplan;

import com.yingyou.account.GuestSessionService;
import com.yingyou.account.Learner;
import com.yingyou.practice.PracticeSessionView;
import com.yingyou.shared.web.ApiException;
import com.yingyou.studyplan.StudyPlanViews.LevelAssessmentRequest;
import com.yingyou.studyplan.StudyPlanViews.SelfLevelRequest;
import com.yingyou.studyplan.StudyPlanViews.StudyPlanView;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class StudyPlanController {

    private final StudyPlanService studyPlanService;
    private final GuestSessionService guestSessionService;

    public StudyPlanController(StudyPlanService studyPlanService,
                               GuestSessionService guestSessionService) {
        this.studyPlanService = studyPlanService;
        this.guestSessionService = guestSessionService;
    }

    @PostMapping("/level-assessments")
    public ResponseEntity<StudyPlanView> submitAssessment(@RequestBody LevelAssessmentRequest request,
                                                          HttpSession session) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(studyPlanService.submitAssessment(learnerId(session), request));
    }

    @PostMapping("/me/study-plan/self-level")
    public ResponseEntity<StudyPlanView> submitSelfLevel(@RequestBody SelfLevelRequest request,
                                                         HttpSession session) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(studyPlanService.submitSelfLevel(learnerId(session), request));
    }

    @GetMapping("/me/study-plan")
    public ResponseEntity<StudyPlanView> plan(HttpSession session) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(studyPlanService.getPlan(learnerId(session)));
    }

    @PostMapping("/me/study-plan/days/{dayId}/start")
    public ResponseEntity<PracticeSessionView> startDay(@PathVariable UUID dayId,
                                                        HttpSession session) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(studyPlanService.startDay(learnerId(session), dayId));
    }

    private UUID learnerId(HttpSession session) {
        return guestSessionService.currentLearner(session)
                .map(Learner::getId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                        "需要有效的学习者会话"));
    }
}
