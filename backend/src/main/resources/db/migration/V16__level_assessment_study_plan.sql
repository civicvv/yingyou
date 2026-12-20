-- 水平测试评分结果与每日学习计划；练习会话新增 PLAN 场景。
DO $$
DECLARE target record;
BEGIN
    FOR target IN
        SELECT conrelid::regclass AS table_name, conname
        FROM pg_constraint
        WHERE contype = 'c'
          AND conrelid = 'practice_session'::regclass
          AND pg_get_constraintdef(oid) LIKE '%LESSON%'
          AND pg_get_constraintdef(oid) LIKE '%PERSONALIZED%'
          AND pg_get_constraintdef(oid) NOT LIKE '%lesson_id%'
          AND pg_get_constraintdef(oid) NOT LIKE '%exam_track%'
    LOOP
        EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', target.table_name, target.conname);
    END LOOP;
END $$;

ALTER TABLE practice_session ADD CONSTRAINT practice_session_scenario_check
    CHECK (scenario IN ('LESSON', 'PERSONALIZED', 'REVIEW', 'PLAN'));

CREATE TABLE level_assessment (
    id UUID PRIMARY KEY,
    learner_id UUID NOT NULL REFERENCES learner (id),
    goal_code VARCHAR(20) NOT NULL
        CHECK (goal_code IN ('CET4', 'CET6', 'POSTGRAD', 'IELTS_ACADEMIC', 'TOEFL_IBT', 'COMMUNICATION')),
    goal_label TEXT NOT NULL,
    scores JSONB NOT NULL,
    coverage INT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT level_assessment_scores_array
        CHECK (jsonb_typeof(scores) = 'array' AND jsonb_array_length(scores) = 6)
);
CREATE INDEX level_assessment_learner_idx
    ON level_assessment (learner_id, created_at DESC, id DESC);

CREATE TABLE study_plan_day (
    id UUID PRIMARY KEY,
    learner_id UUID NOT NULL REFERENCES learner (id),
    assessment_id UUID NOT NULL REFERENCES level_assessment (id) ON DELETE CASCADE,
    plan_date DATE NOT NULL,
    day_index INT NOT NULL CHECK (day_index > 0),
    focus_axes JSONB NOT NULL,
    difficulty VARCHAR(2) NOT NULL CHECK (difficulty IN ('D1', 'D2', 'D3', 'D4')),
    sentence_version_ids JSONB NOT NULL,
    words JSONB NOT NULL,
    practice_session_id UUID REFERENCES practice_session (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT study_plan_day_focus_axes_array
        CHECK (jsonb_typeof(focus_axes) = 'array' AND jsonb_array_length(focus_axes) > 0),
    CONSTRAINT study_plan_day_sentences_array
        CHECK (jsonb_typeof(sentence_version_ids) = 'array' AND jsonb_array_length(sentence_version_ids) > 0),
    CONSTRAINT study_plan_day_words_array
        CHECK (jsonb_typeof(words) = 'array'),
    CONSTRAINT study_plan_day_learner_date_unique UNIQUE (learner_id, plan_date)
);
CREATE INDEX study_plan_day_learner_date_idx
    ON study_plan_day (learner_id, plan_date);
