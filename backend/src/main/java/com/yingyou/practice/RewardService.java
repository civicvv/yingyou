package com.yingyou.practice;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 练习完成后的能力成长与金币奖励。
 * 能力分采用测评得分 ×100 后的 0~10000 刻度，方便每次练习做小幅加减。
 */
@Service
public class RewardService {

    public static final int MAX_ABILITY_SCORE = 10000;
    public static final String[] AXIS_LABELS = {
            "听力理解", "阅读理解", "写作表达", "翻译转换", "词汇语法", "逻辑思辨"
    };

    private static final Map<Integer, Set<String>> AXIS_SKILLS = Map.of(
            0, Set.of("TIME", "NUMBER", "REQUEST", "ADVICE", "PURPOSE", "QUANTIFIER"),
            1, Set.of("COMPARISON", "CAUSE", "EVIDENCE", "METHOD", "TREND", "CONCESSION"),
            2, Set.of("REQUEST", "ADVICE", "ARGUMENT", "CONCESSION", "PURPOSE", "PARALLELISM", "CULTURE"),
            3, Set.of("CONDITION", "CONCESSION", "PASSIVE", "INVERSION", "REPORTING", "PARTICIPLE", "TENSE", "PURPOSE"),
            4, Set.of("COLLOCATION", "TENSE", "MODAL_CAN", "QUANTIFIER", "NUMBER", "CONDITION", "PASSIVE",
                    "PARTICIPLE", "INVERSION", "REPORTING"),
            5, Set.of("ARGUMENT", "EVIDENCE", "CAUSE", "COMPARISON", "CONCESSION", "METHOD", "TREND")
    );

    private final JdbcClient jdbcClient;
    private final ObjectMapper objectMapper;

    public RewardService(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.objectMapper = objectMapper;
    }

    public record RewardInput(String difficulty, String primarySkill, List<String> grammarTags) {
    }

    public record AbilityGrowthView(int axis, String label, int before, int gain, int after) {
    }

    public record PracticeRewardView(int coinsEarned, int coinBalance, boolean hasAssessment,
                                     List<AbilityGrowthView> abilities) {
    }

    @Transactional
    public void syncAbilityBaseline(UUID learnerId, List<Integer> scores) {
        int[] baseline = normalizeScores(scores);
        jdbcClient.sql("""
                        insert into learner_resource (learner_id, coins, ability_scores, updated_at)
                        values (:learnerId, 0, :scores::jsonb, :now)
                        on conflict (learner_id) do update
                        set ability_scores = excluded.ability_scores, updated_at = excluded.updated_at
                        """)
                .param("learnerId", learnerId)
                .param("scores", writeArray(baseline))
                .param("now", utc(Instant.now()))
                .update();
    }

    @Transactional
    public PracticeRewardView ensureSessionRewards(UUID sessionId, UUID learnerId, List<RewardInput> inputs) {
        Boolean applied = jdbcClient.sql("""
                        select reward_applied_at is not null
                        from practice_session
                        where id = :sessionId
                        for update
                        """)
                .param("sessionId", sessionId)
                .query((rs, rowNum) -> rs.getBoolean(1))
                .stream()
                .findFirst()
                .orElse(null);
        if (Boolean.FALSE.equals(applied) || applied == null) {
            Resource resource = loadOrCreateResource(learnerId);
            int[] gains = new int[AXIS_LABELS.length];
            int coins = 0;
            if (inputs != null) {
                for (RewardInput input : inputs) {
                    if (input == null) {
                        continue;
                    }
                    String difficulty = normalizeDifficulty(input.difficulty());
                    coins += coinsFor(difficulty);
                    gains[axisFor(input.primarySkill(), input.grammarTags())] += abilityGainFor(difficulty);
                }
            }
            int[] after = new int[AXIS_LABELS.length];
            for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
                after[axis] = Math.min(MAX_ABILITY_SCORE, resource.scores()[axis] + gains[axis]);
            }
            int balance = resource.coins() + coins;
            Instant now = Instant.now();
            jdbcClient.sql("""
                            update learner_resource
                            set coins = :coins, ability_scores = :scores::jsonb, updated_at = :now
                            where learner_id = :learnerId
                            """)
                    .param("coins", balance)
                    .param("scores", writeArray(after))
                    .param("now", utc(now))
                    .param("learnerId", learnerId)
                    .update();
            jdbcClient.sql("""
                            update practice_session
                            set coins_earned = :coinsEarned,
                                coin_balance_after = :balance,
                                ability_before = :before::jsonb,
                                ability_gains = :gains::jsonb,
                                ability_after = :after::jsonb,
                                reward_applied_at = :now
                            where id = :sessionId
                            """)
                    .param("coinsEarned", coins)
                    .param("balance", balance)
                    .param("before", writeArray(resource.scores()))
                    .param("gains", writeArray(gains))
                    .param("after", writeArray(after))
                    .param("now", utc(now))
                    .param("sessionId", sessionId)
                    .update();
        }
        return loadSessionReward(sessionId, learnerId);
    }

    @Transactional
    public PracticeRewardView loadSessionReward(UUID sessionId, UUID learnerId) {
        SessionRewardRow row = jdbcClient.sql("""
                        select coins_earned, coin_balance_after,
                               ability_before::text as ability_before,
                               ability_gains::text as ability_gains,
                               ability_after::text as ability_after
                        from practice_session
                        where id = :sessionId
                        """)
                .param("sessionId", sessionId)
                .query((rs, rowNum) -> new SessionRewardRow(
                        rs.getInt("coins_earned"),
                        (Integer) rs.getObject("coin_balance_after"),
                        rs.getString("ability_before"),
                        rs.getString("ability_gains"),
                        rs.getString("ability_after")))
                .stream()
                .findFirst()
                .orElse(null);

        boolean hasAssessment = hasAssessment(learnerId);
        if (row == null || row.abilityBefore() == null || row.abilityGains() == null || row.abilityAfter() == null) {
            Resource resource = loadOrCreateResource(learnerId);
            List<AbilityGrowthView> abilities = new ArrayList<>();
            for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
                int score = resource.scores()[axis];
                abilities.add(new AbilityGrowthView(axis, AXIS_LABELS[axis], score, 0, score));
            }
            int balance = row != null && row.coinBalanceAfter() != null
                    ? row.coinBalanceAfter() : resource.coins();
            return new PracticeRewardView(row == null ? 0 : row.coinsEarned(), balance, hasAssessment, abilities);
        }

        int[] before = readArray(row.abilityBefore());
        int[] gains = readArray(row.abilityGains());
        int[] after = readArray(row.abilityAfter());
        List<AbilityGrowthView> abilities = new ArrayList<>();
        for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
            abilities.add(new AbilityGrowthView(axis, AXIS_LABELS[axis], before[axis], gains[axis], after[axis]));
        }
        int balance = row.coinBalanceAfter() != null ? row.coinBalanceAfter() : row.coinsEarned();
        return new PracticeRewardView(row.coinsEarned(), balance, hasAssessment, abilities);
    }

    private Resource loadOrCreateResource(UUID learnerId) {
        Optional<Resource> existing = findResource(learnerId);
        if (existing.isPresent()) {
            return existing.get();
        }
        int[] baseline = latestAssessmentScores(learnerId);
        jdbcClient.sql("""
                        insert into learner_resource (learner_id, coins, ability_scores, updated_at)
                        values (:learnerId, 0, :scores::jsonb, :now)
                        on conflict (learner_id) do nothing
                        """)
                .param("learnerId", learnerId)
                .param("scores", writeArray(baseline))
                .param("now", utc(Instant.now()))
                .update();
        return findResource(learnerId).orElse(new Resource(0, baseline));
    }

    private Optional<Resource> findResource(UUID learnerId) {
        return jdbcClient.sql("""
                        select coins, ability_scores::text as scores
                        from learner_resource
                        where learner_id = :learnerId
                        """)
                .param("learnerId", learnerId)
                .query((rs, rowNum) -> new Resource(
                        rs.getInt("coins"),
                        readArray(rs.getString("scores"))))
                .stream()
                .findFirst();
    }

    private int[] latestAssessmentScores(UUID learnerId) {
        return jdbcClient.sql("""
                        select scores::text as scores
                        from level_assessment
                        where learner_id = :learnerId
                        order by created_at desc, id desc
                        limit 1
                        """)
                .param("learnerId", learnerId)
                .query((rs, rowNum) -> normalizeScores(readNullableArray(rs.getString("scores"))))
                .stream()
                .findFirst()
                .orElseGet(() -> new int[AXIS_LABELS.length]);
    }

    private boolean hasAssessment(UUID learnerId) {
        Boolean exists = jdbcClient.sql("""
                        select exists(
                            select 1 from level_assessment where learner_id = :learnerId
                        )
                        """)
                .param("learnerId", learnerId)
                .query((rs, rowNum) -> rs.getBoolean(1))
                .stream()
                .findFirst()
                .orElse(false);
        return Boolean.TRUE.equals(exists);
    }

    private int[] normalizeScores(List<Integer> scores) {
        int[] result = new int[AXIS_LABELS.length];
        if (scores == null) {
            return result;
        }
        for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
            Integer score = axis < scores.size() ? scores.get(axis) : null;
            result[axis] = score == null ? 0 : Math.max(0, Math.min(MAX_ABILITY_SCORE, score));
        }
        return result;
    }

    private int[] normalizeScores(Integer[] scores) {
        return normalizeScores(scores == null ? List.of() : Arrays.asList(scores));
    }

    private int[] readArray(String json) {
        try {
            return objectMapper.readValue(json, int[].class);
        } catch (Exception exception) {
            throw new IllegalStateException("无法解析能力得分数据", exception);
        }
    }

    private List<Integer> readNullableArray(String json) {
        try {
            Integer[] values = objectMapper.readValue(json, Integer[].class);
            return values == null ? List.of() : Arrays.asList(values);
        } catch (Exception exception) {
            throw new IllegalStateException("无法解析测评能力得分", exception);
        }
    }

    private String writeArray(int[] values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception exception) {
            throw new IllegalStateException("无法保存能力得分数据", exception);
        }
    }

    private String normalizeDifficulty(String difficulty) {
        if (difficulty == null) {
            return "D1";
        }
        String value = difficulty.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "D2", "D3", "D4" -> value;
            default -> "D1";
        };
    }

    private int coinsFor(String difficulty) {
        return switch (difficulty) {
            case "D2" -> 20;
            case "D3" -> 30;
            case "D4" -> 40;
            default -> 10;
        };
    }

    private int abilityGainFor(String difficulty) {
        return switch (difficulty) {
            case "D2" -> 20;
            case "D3" -> 30;
            case "D4" -> 40;
            default -> 10;
        };
    }

    private int axisFor(String primarySkill, List<String> grammarTags) {
        String primary = normalizeSkill(primarySkill);
        if (!primary.isEmpty()) {
            for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
                if (AXIS_SKILLS.get(axis).contains(primary)) {
                    return axis;
                }
            }
        }
        if (grammarTags != null) {
            for (String tag : grammarTags) {
                String code = normalizeSkill(tag);
                if (code.isEmpty()) {
                    continue;
                }
                for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
                    if (AXIS_SKILLS.get(axis).contains(code)) {
                        return axis;
                    }
                }
            }
        }
        return 4;
    }

    private String normalizeSkill(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record Resource(int coins, int[] scores) {
    }

    private record SessionRewardRow(int coinsEarned, Integer coinBalanceAfter,
                                    String abilityBefore, String abilityGains, String abilityAfter) {
    }
}
