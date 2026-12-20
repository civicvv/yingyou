-- V14：考试目标新增考研英语（POSTGRAD），并放宽相关检查约束。
-- 先移除所有引用 exam_track 的检查约束，再按最新目标集合重建，避免遗漏自动命名约束。
DO $$
DECLARE target record;
BEGIN
    FOR target IN
        SELECT conrelid::regclass AS table_name, conname
        FROM pg_constraint
        WHERE contype = 'c'
          AND conrelid IN ('course'::regclass, 'practice_session'::regclass,
                           'learner_exam_preference'::regclass, 'learner_track_placement'::regclass,
                           'practice_selection'::regclass)
          AND pg_get_constraintdef(oid) LIKE '%exam_track%'
    LOOP
        EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', target.table_name, target.conname);
    END LOOP;
END $$;

ALTER TABLE course ADD CONSTRAINT course_exam_track_check
    CHECK (exam_track IN ('CET4', 'CET6', 'POSTGRAD', 'IELTS_ACADEMIC', 'TOEFL_IBT', 'GENERAL'));

ALTER TABLE practice_session ADD CONSTRAINT practice_session_exam_track_check CHECK (
    (scenario = 'PERSONALIZED'
        AND exam_track IN ('CET4', 'CET6', 'POSTGRAD', 'IELTS_ACADEMIC', 'TOEFL_IBT', 'GENERAL'))
    OR (scenario <> 'PERSONALIZED' AND exam_track IS NULL)
);

ALTER TABLE learner_exam_preference ADD CONSTRAINT learner_exam_preference_exam_track_check
    CHECK (exam_track IN ('CET4', 'CET6', 'POSTGRAD', 'IELTS_ACADEMIC', 'TOEFL_IBT', 'GENERAL'));

ALTER TABLE learner_track_placement ADD CONSTRAINT learner_track_placement_exam_track_check
    CHECK (exam_track IN ('CET4', 'CET6', 'POSTGRAD', 'IELTS_ACADEMIC', 'TOEFL_IBT', 'GENERAL'));

ALTER TABLE practice_selection ADD CONSTRAINT practice_selection_exam_track_check
    CHECK (exam_track IN ('CET4', 'CET6', 'POSTGRAD', 'IELTS_ACADEMIC', 'TOEFL_IBT', 'GENERAL'));
