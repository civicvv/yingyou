package com.yingyou.assessment;

import com.yingyou.account.Learner;
import com.yingyou.account.LearnerKind;
import com.yingyou.account.LearnerRepository;
import com.yingyou.assessment.AssessmentRequests.CreateAssessmentRequest;
import com.yingyou.assessment.AssessmentRequests.SubmitAnswerRequest;
import com.yingyou.assessment.AssessmentViews.AnswerFeedback;
import com.yingyou.assessment.AssessmentViews.SessionView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
class AssessmentFeedbackTest {

    @Autowired AssessmentService assessments;
    @Autowired LearnerRepository learners;
    @Autowired JdbcClient jdbc;

    @Test
    void feedbackBelongsToTheSubmittedItemEvenOnRetryAndCompletion() {
        UUID learner = UUID.randomUUID();
        learners.saveAndFlush(new Learner(learner, LearnerKind.GUEST, Instant.now()));
        SessionView view = assessments.createSession(learner, new CreateAssessmentRequest(UUID.randomUUID()));
        assertNull(view.feedback());
        int total = view.total();
        for (int position = 1; position <= total; position++) {
            SessionView resumed = assessments.getSession(learner, view.id());
            assertEquals(view.currentItem(), resumed.currentItem());
            assertNull(resumed.feedback());
            AnswerFeedback expected = switch (position) {
                case 2 -> AnswerFeedback.INCORRECT;
                case 3 -> AnswerFeedback.UNKNOWN;
                default -> AnswerFeedback.CORRECT;
            };
            boolean unknown = expected == AnswerFeedback.UNKNOWN;
            String option = unknown ? null : jdbc.sql("""
                            select opt->>'id' from assessment_item i, jsonb_array_elements(i.options) opt
                            where i.session_id = :session and i.position = :position
                              and (opt->>'correct')::boolean = :correct limit 1
                            """)
                    .param("session", view.id())
                    .param("position", position)
                    .param("correct", expected == AnswerFeedback.CORRECT)
                    .query(String.class).single();
            SubmitAnswerRequest answer = new SubmitAnswerRequest(UUID.randomUUID(), view.revision(),
                    view.currentItem().id(), option, unknown);
            view = assessments.submitAnswer(learner, view.id(), answer);
            assertEquals(expected, view.feedback());
            assertEquals(position, view.answeredCount());
            assertEquals(view, assessments.submitAnswer(learner, view.id(), answer));
        }
        assertEquals("COMPLETED", view.status());
        assertNull(view.currentItem());
    }
}
