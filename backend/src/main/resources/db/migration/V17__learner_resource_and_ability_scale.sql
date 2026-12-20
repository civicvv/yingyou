-- 能力得分改为百分制 ×100（0-10000），并新增学习者金币/能力资源与练习奖励快照。
UPDATE level_assessment
SET scores = (
    SELECT COALESCE(
        jsonb_agg(
            CASE WHEN jsonb_typeof(item) = 'number'
                 THEN to_jsonb((item::text)::int * 100)
                 ELSE 'null'::jsonb
            END
        ),
        '[]'::jsonb
    )
    FROM jsonb_array_elements(scores) AS item
);

CREATE TABLE learner_resource (
    learner_id UUID PRIMARY KEY REFERENCES learner (id) ON DELETE CASCADE,
    coins INT NOT NULL DEFAULT 0 CHECK (coins >= 0),
    ability_scores JSONB NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT learner_resource_ability_array
        CHECK (jsonb_typeof(ability_scores) = 'array' AND jsonb_array_length(ability_scores) = 6)
);

ALTER TABLE practice_session
    ADD COLUMN coins_earned INT NOT NULL DEFAULT 0 CHECK (coins_earned >= 0),
    ADD COLUMN coin_balance_after INT,
    ADD COLUMN ability_before JSONB,
    ADD COLUMN ability_gains JSONB,
    ADD COLUMN ability_after JSONB,
    ADD COLUMN reward_applied_at TIMESTAMPTZ;

ALTER TABLE practice_session
    ADD CONSTRAINT practice_session_ability_before_array
        CHECK (ability_before IS NULL OR (jsonb_typeof(ability_before) = 'array' AND jsonb_array_length(ability_before) = 6)),
    ADD CONSTRAINT practice_session_ability_gains_array
        CHECK (ability_gains IS NULL OR (jsonb_typeof(ability_gains) = 'array' AND jsonb_array_length(ability_gains) = 6)),
    ADD CONSTRAINT practice_session_ability_after_array
        CHECK (ability_after IS NULL OR (jsonb_typeof(ability_after) = 'array' AND jsonb_array_length(ability_after) = 6));
