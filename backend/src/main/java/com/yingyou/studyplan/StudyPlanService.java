package com.yingyou.studyplan;

import com.yingyou.account.LearnerRepository;
import com.yingyou.practice.PracticeService;
import com.yingyou.practice.PracticeSessionView;
import com.yingyou.practice.RewardService;
import com.yingyou.shared.web.ApiException;
import com.yingyou.studyplan.StudyPlanViews.AnswerResult;
import com.yingyou.studyplan.StudyPlanViews.AssessmentReportView;
import com.yingyou.studyplan.StudyPlanViews.FocusView;
import com.yingyou.studyplan.StudyPlanViews.LevelAssessmentRequest;
import com.yingyou.studyplan.StudyPlanViews.PriorityView;
import com.yingyou.studyplan.StudyPlanViews.SelfLevelRequest;
import com.yingyou.studyplan.StudyPlanViews.SentencePreview;
import com.yingyou.studyplan.StudyPlanViews.StudyPlanDayView;
import com.yingyou.studyplan.StudyPlanViews.StudyPlanView;
import com.yingyou.studyplan.StudyPlanViews.WordView;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 水平测试评分与每日学习计划：按六维得分匹配题目难度，编排未来七天的题目与单词。
 */
@Service
public class StudyPlanService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final String[] AXIS_LABELS = {
            "听力理解", "阅读理解", "写作表达", "翻译转换", "词汇语法", "逻辑思辨"
    };
    private static final String[] DIFFICULTIES = {"D1", "D2", "D3", "D4"};
    private static final int PLAN_DAYS = 7;
    private static final int SENTENCES_PER_DAY = 6;
    private static final int WORDS_PER_DAY = 5;
    private static final String GENERAL_TRACK = "GENERAL";
    private static final int SCORE_SCALE = 100;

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
    private final LearnerRepository learnerRepository;
    private final PracticeService practiceService;
    private final RewardService rewardService;
    private final ObjectMapper objectMapper;

    public StudyPlanService(JdbcClient jdbcClient,
                            LearnerRepository learnerRepository,
                            PracticeService practiceService,
                            RewardService rewardService,
                            ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.learnerRepository = learnerRepository;
        this.practiceService = practiceService;
        this.rewardService = rewardService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public StudyPlanView submitAssessment(UUID learnerId, LevelAssessmentRequest request) {
        learnerRepository.findByIdForUpdate(learnerId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "需要有效的学习身份"));
        LevelGoal goal = parseGoal(request == null ? null : request.goal());
        if (request == null || request.answers() == null || request.answers().isEmpty()) {
            throw ApiException.badRequest("ANSWERS_REQUIRED", "请提交水平测试作答");
        }
        List<Integer> scores = computeScores(request.answers());
        if (scores.stream().allMatch(Objects::isNull)) {
            throw ApiException.badRequest("ANSWERS_REQUIRED", "至少需要完成一项能力测试");
        }
        return persistAssessment(learnerId, goal, scores);
    }

    @Transactional
    public StudyPlanView submitSelfLevel(UUID learnerId, SelfLevelRequest request) {
        learnerRepository.findByIdForUpdate(learnerId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "需要有效的学习身份"));
        LevelGoal goal = parseGoal(request == null ? null : request.goal());
        String level = request == null || request.level() == null
                ? "" : request.level().trim().toUpperCase(Locale.ROOT);
        int score = switch (level) {
            case "D1" -> 20 * SCORE_SCALE;
            case "D2" -> 50 * SCORE_SCALE;
            case "D3" -> 70 * SCORE_SCALE;
            case "D4" -> 90 * SCORE_SCALE;
            default -> throw ApiException.badRequest("INVALID_LEVEL", "不支持的语言水平");
        };
        List<Integer> scores = Collections.nCopies(AXIS_LABELS.length, score);
        return persistAssessment(learnerId, goal, scores);
    }

    private LevelGoal parseGoal(String code) {
        if (code == null || code.isBlank()) {
            throw ApiException.badRequest("GOAL_REQUIRED", "请选择学习目标");
        }
        try {
            return LevelGoal.fromCode(code);
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest("INVALID_GOAL", "不支持的学习目标：" + code);
        }
    }

    private StudyPlanView persistAssessment(UUID learnerId, LevelGoal goal, List<Integer> scores) {
        Integer coverage = computeCoverage(goal, scores);
        UUID assessmentId = UUID.randomUUID();
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZONE);

        jdbcClient.sql("""
                        insert into level_assessment
                            (id, learner_id, goal_code, goal_label, scores, coverage, created_at)
                        values (:id, :learnerId, :goalCode, :goalLabel, :scores::jsonb, :coverage, :now)
                        """)
                .param("id", assessmentId)
                .param("learnerId", learnerId)
                .param("goalCode", goal.name())
                .param("goalLabel", goal.label())
                .param("scores", writeJson(scores))
                .param("coverage", coverage)
                .param("now", utc(now))
                .update();

        // 每次重新测评后，以新的自评/测试得分作为能力基线；金币余额保留。
        List<Integer> baseline = scores.stream().map(score -> score == null ? 0 : score).toList();
        rewardService.syncAbilityBaseline(learnerId, baseline);

        // 重新测试或重新选择目标后，从今天起替换尚未结束的计划，保留过去的学习记录。
        jdbcClient.sql("""
                        delete from study_plan_day
                        where learner_id = :learnerId and plan_date >= :planDate
                        """)
                .param("learnerId", learnerId)
                .param("planDate", java.sql.Date.valueOf(today))
                .update();

        AssessmentRow assessment = new AssessmentRow(assessmentId, goal.name(), goal.label(), scores,
                coverage, now);
        generateMissingDays(learnerId, assessment, today, today.plusDays(PLAN_DAYS - 1));
        return buildView(learnerId, assessment, today);
    }

    @Transactional
    public StudyPlanView getPlan(UUID learnerId) {
        LocalDate today = LocalDate.now(ZONE);
        Optional<AssessmentRow> latest = latestAssessment(learnerId);
        if (latest.isEmpty()) {
            return new StudyPlanView(null, today.toString(), List.of());
        }
        AssessmentRow assessment = latest.get();
        generateMissingDays(learnerId, assessment, today, today.plusDays(PLAN_DAYS - 1));
        return buildView(learnerId, assessment, today);
    }

    @Transactional
    public PracticeSessionView startDay(UUID learnerId, UUID dayId) {
        learnerRepository.findByIdForUpdate(learnerId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "需要有效的学习身份"));

        DayStartRow day = jdbcClient.sql("""
                        select id, sentence_version_ids::text as sentences, practice_session_id
                        from study_plan_day
                        where id = :dayId and learner_id = :learnerId
                        """)
                .param("dayId", dayId)
                .param("learnerId", learnerId)
                .query((rs, rowNum) -> new DayStartRow(
                        UUID.fromString(rs.getString("id")),
                        readJson(rs.getString("sentences"), String[].class),
                        uuidOrNull(rs.getString("practice_session_id"))))
                .stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("PLAN_DAY_NOT_FOUND", "学习计划不存在"));

        if (day.sessionId() != null) {
            String status = jdbcClient.sql("select status from practice_session where id = :id")
                    .param("id", day.sessionId())
                    .query((rs, rowNum) -> rs.getString("status"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if ("OPEN".equals(status)) {
                return practiceService.getSession(learnerId, day.sessionId());
            }
        }

        PracticeSessionView session = practiceService.createPlanSession(learnerId, Arrays.asList(day.sentenceIds()));
        jdbcClient.sql("""
                        update study_plan_day
                        set practice_session_id = :sessionId
                        where id = :dayId
                        """)
                .param("sessionId", session.id())
                .param("dayId", day.id())
                .update();
        return session;
    }

    private List<Integer> computeScores(List<AnswerResult> answers) {
        Integer[] scores = new Integer[AXIS_LABELS.length];
        for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
            final int currentAxis = axis;
            List<Boolean> values = answers.stream()
                    .filter(answer -> answer != null && answer.axis() != null && answer.axis() == currentAxis)
                    .map(AnswerResult::correct)
                    .toList();
            if (values.isEmpty() || values.stream().anyMatch(Objects::isNull)) {
                scores[axis] = null;
            } else {
                long correct = values.stream().filter(Boolean::booleanValue).count();
                scores[axis] = (int) Math.round(correct * 100.0 * SCORE_SCALE / values.size());
            }
        }
        return Arrays.asList(scores);
    }

    private Integer computeCoverage(LevelGoal goal, List<Integer> scores) {
        int[] targets = goal.targets();
        int[] weights = goal.weights();
        double gapSum = 0;
        for (int axis = 0; axis < scores.size(); axis++) {
            if (weights[axis] <= 0) {
                continue;
            }
            Integer score = scores.get(axis);
            if (score == null) {
                return null;
            }
            gapSum += weights[axis] * Math.max(0, 1 - score / (double) (targets[axis] * SCORE_SCALE));
        }
        return (int) Math.round(100 - gapSum);
    }

    private List<Integer> rankAxes(LevelGoal goal, List<Integer> scores) {
        List<Integer> weighted = new ArrayList<>();
        for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
            if (goal.weights()[axis] > 0) {
                weighted.add(axis);
            }
        }
        if (weighted.isEmpty()) {
            for (int axis = 0; axis < AXIS_LABELS.length; axis++) {
                weighted.add(axis);
            }
        }
        weighted.sort(Comparator
                .comparingDouble((Integer axis) -> gap(goal, scores, axis)).reversed()
                .thenComparing((Integer axis) -> goal.weights()[axis], Comparator.reverseOrder())
                .thenComparingInt(axis -> axis));
        return weighted;
    }

    private double gap(LevelGoal goal, List<Integer> scores, int axis) {
        Integer score = scores.get(axis);
        int effective = score == null ? 0 : score;
        return goal.weights()[axis]
                * Math.max(0, 1 - effective / (double) (goal.targets()[axis] * SCORE_SCALE));
    }

    private List<PriorityView> priorities(LevelGoal goal, List<Integer> scores) {
        List<Integer> ranked = rankAxes(goal, scores);
        List<PriorityView> result = new ArrayList<>();
        for (int axis : ranked) {
            Integer score = scores.get(axis);
            result.add(new PriorityView(axis, AXIS_LABELS[axis], score,
                    goal.targets()[axis] * SCORE_SCALE,
                    difficultyForScore(score), gap(goal, scores, axis)));
        }
        return result;
    }

    private String difficultyForScore(Integer score) {
        int value = score == null ? 0 : score;
        if (value < 40 * SCORE_SCALE) {
            return "D1";
        }
        if (value < 65 * SCORE_SCALE) {
            return "D2";
        }
        if (value < 80 * SCORE_SCALE) {
            return "D3";
        }
        return "D4";
    }

    private void generateMissingDays(UUID learnerId, AssessmentRow assessment,
                                     LocalDate fromDate, LocalDate toDate) {
        Set<LocalDate> existing = new HashSet<>(jdbcClient.sql("""
                        select plan_date from study_plan_day
                        where learner_id = :learnerId and plan_date between :fromDate and :toDate
                        """)
                .param("learnerId", learnerId)
                .param("fromDate", java.sql.Date.valueOf(fromDate))
                .param("toDate", java.sql.Date.valueOf(toDate))
                .query((rs, rowNum) -> rs.getDate("plan_date").toLocalDate())
                .list());
        List<LocalDate> missing = new ArrayList<>();
        for (LocalDate date = fromDate; !date.isAfter(toDate); date = date.plusDays(1)) {
            if (!existing.contains(date)) {
                missing.add(date);
            }
        }
        if (missing.isEmpty()) {
            return;
        }

        PlanContext context = loadPlanContext(learnerId);
        LevelGoal goal = LevelGoal.fromCode(assessment.goalCode());
        List<Integer> ranked = rankAxes(goal, assessment.scores());
        LocalDate assessmentDate = assessment.createdAt().atZone(ZONE).toLocalDate();
        Instant now = Instant.now();

        for (LocalDate date : missing) {
            long offset = ChronoUnit.DAYS.between(assessmentDate, date);
            int index = (int) Math.floorMod(offset, ranked.size());
            int primaryAxis = ranked.get(index);
            int secondaryAxis = ranked.size() > 1 ? ranked.get((index + 1) % ranked.size()) : primaryAxis;
            List<Integer> focusAxes = primaryAxis == secondaryAxis
                    ? List.of(primaryAxis) : List.of(primaryAxis, secondaryAxis);

            String primaryDifficulty = difficultyForScore(assessment.scores().get(primaryAxis));
            String secondaryDifficulty = difficultyForScore(assessment.scores().get(secondaryAxis));

            List<Integer> slotAxes = List.of(primaryAxis, primaryAxis, primaryAxis,
                    secondaryAxis, secondaryAxis, primaryAxis);
            List<String> slotDifficulties = List.of(primaryDifficulty, primaryDifficulty,
                    primaryDifficulty, secondaryDifficulty, secondaryDifficulty, lower(primaryDifficulty));

            List<String> sentenceIds = new ArrayList<>();
            Set<String> usedStableInDay = new HashSet<>();
            Set<String> usedTopicsInDay = new HashSet<>();
            for (int slot = 0; slot < SENTENCES_PER_DAY; slot++) {
                Candidate chosen = pickCandidate(context, goal.bankTrack(), slotAxes.get(slot),
                        slotDifficulties.get(slot), usedStableInDay, usedTopicsInDay);
                if (chosen == null) {
                    continue;
                }
                sentenceIds.add(chosen.id());
                usedStableInDay.add(chosen.stableId());
                usedTopicsInDay.add(chosen.topicCode());
                context.sentenceUse().merge(chosen.stableId(), 1, Integer::sum);
                context.recentSentenceIds().add(chosen.stableId());
            }
            if (sentenceIds.isEmpty()) {
                continue;
            }

            List<WordView> words = pickWords(context, assessment.scores().get(4));
            for (WordView word : words) {
                context.wordUse().merge(word.word(), 1, Integer::sum);
            }

            int dayIndex = (int) Math.max(1, offset + 1);
            UUID dayId = UUID.randomUUID();
            jdbcClient.sql("""
                            insert into study_plan_day
                                (id, learner_id, assessment_id, plan_date, day_index, focus_axes,
                                 difficulty, sentence_version_ids, words, created_at)
                            values (:id, :learnerId, :assessmentId, :planDate, :dayIndex, :focusAxes::jsonb,
                                    :difficulty, :sentences::jsonb, :words::jsonb, :now)
                            """)
                    .param("id", dayId)
                    .param("learnerId", learnerId)
                    .param("assessmentId", assessment.id())
                    .param("planDate", java.sql.Date.valueOf(date))
                    .param("dayIndex", dayIndex)
                    .param("focusAxes", writeJson(focusAxes))
                    .param("difficulty", primaryDifficulty)
                    .param("sentences", writeJson(sentenceIds))
                    .param("words", writeJson(words))
                    .param("now", utc(now))
                    .update();
        }
    }

    private PlanContext loadPlanContext(UUID learnerId) {
        LocalDate today = LocalDate.now(ZONE);
        List<ExistingDayRow> existingDays = jdbcClient.sql("""
                        select plan_date, sentence_version_ids::text as sentences, words::text as words
                        from study_plan_day
                        where learner_id = :learnerId
                          and plan_date between :fromDate and :toDate
                        order by plan_date desc
                        """)
                .param("learnerId", learnerId)
                .param("fromDate", java.sql.Date.valueOf(today.minusDays(14)))
                .param("toDate", java.sql.Date.valueOf(today.plusDays(PLAN_DAYS)))
                .query((rs, rowNum) -> new ExistingDayRow(
                        rs.getDate("plan_date").toLocalDate(),
                        readJson(rs.getString("sentences"), String[].class),
                        readJson(rs.getString("words"), WordView[].class)))
                .list();

        Map<String, Integer> sentenceUse = new HashMap<>();
        Map<String, Integer> wordUse = new HashMap<>();
        Set<String> recentSentenceIds = new HashSet<>();
        for (int i = 0; i < existingDays.size(); i++) {
            ExistingDayRow row = existingDays.get(i);
            for (String id : row.sentenceIds()) {
                sentenceUse.merge(id, 1, Integer::sum);
                if (i < 2) {
                    recentSentenceIds.add(id);
                }
            }
            for (WordView word : row.words()) {
                wordUse.merge(word.word(), 1, Integer::sum);
            }
        }

        List<Candidate> candidates = jdbcClient.sql("""
                        select distinct on (sv.sentence_id)
                               sv.id, sv.sentence_id as stable_id, sv.exam_tracks::text as exam_tracks,
                               sv.difficulty, sv.topic_code, sv.primary_skill
                        from sentence_version sv
                        join lesson_version_item lvi on lvi.sentence_version_id = sv.id
                        join lesson_version lv on lv.id = lvi.lesson_version_id and lv.published_at is not null
                        join lesson l on l.id = lv.lesson_id and l.published_version_id = lv.id
                        join course c on c.id = l.course_id and c.status = 'PUBLISHED'
                        order by sv.sentence_id, sv.version_no desc
                        """)
                .query((rs, rowNum) -> new Candidate(
                        rs.getString("id"),
                        rs.getString("stable_id"),
                        readJson(rs.getString("exam_tracks"), String[].class),
                        rs.getString("difficulty"),
                        rs.getString("topic_code"),
                        rs.getString("primary_skill")))
                .list();

        List<VocabWord> vocab = jdbcClient.sql("""
                        select vi.id, vi.word, vi.band, vi.context_en, vi.options::text as options
                        from vocab_item_version vi
                        join vocab_form_version vf on vf.id = vi.form_version_id
                        where vf.status = 'PUBLISHED'
                        order by vi.band, vi.id
                        """)
                .query((rs, rowNum) -> new VocabWord(
                        rs.getString("id"),
                        rs.getString("word"),
                        rs.getInt("band"),
                        rs.getString("context_en"),
                        correctMeaning(rs.getString("options"))))
                .list();

        Set<String> practicedRecent = new HashSet<>(jdbcClient.sql("""
                        select distinct sv.sentence_id
                        from practice_session ps
                        join practice_item pi on pi.session_id = ps.id
                        join sentence_version sv on sv.id = pi.sentence_version_id
                        where ps.learner_id = :learnerId and ps.created_at > :since
                        """)
                .param("learnerId", learnerId)
                .param("since", utc(Instant.now().minus(2, ChronoUnit.DAYS)))
                .query((rs, rowNum) -> rs.getString(1))
                .list());
        recentSentenceIds.addAll(practicedRecent);

        return new PlanContext(candidates, vocab, sentenceUse, wordUse, recentSentenceIds);
    }

    private Candidate pickCandidate(PlanContext context, String bankTrack, int axis, String difficulty,
                                    Set<String> usedStableInDay, Set<String> usedTopicsInDay) {
        return context.candidates().stream()
                .filter(candidate -> !usedStableInDay.contains(candidate.stableId()))
                .filter(candidate -> supportsTrack(candidate, bankTrack))
                .min(Comparator
                        .comparingInt((Candidate candidate) -> context.recentSentenceIds()
                                .contains(candidate.stableId()) ? 1 : 0)
                        .thenComparingInt(candidate -> context.sentenceUse()
                                .getOrDefault(candidate.stableId(), 0))
                        .thenComparingInt(candidate -> difficultyDistance(candidate.difficulty(), difficulty))
                        .thenComparingInt(candidate -> Arrays.asList(candidate.examTracks()).contains(bankTrack) ? 0 : 1)
                        .thenComparingInt(candidate -> AXIS_SKILLS.getOrDefault(axis, Set.of())
                                .contains(candidate.primarySkill()) ? 0 : 1)
                        .thenComparingInt(candidate -> usedTopicsInDay.contains(candidate.topicCode()) ? 1 : 0)
                        .thenComparing(Candidate::stableId))
                .orElse(null);
    }

    private List<WordView> pickWords(PlanContext context, Integer vocabScore) {
        int targetBand = vocabScore == null ? 2
                : Math.max(1, Math.min(6, (int) Math.round(vocabScore / (100.0 * SCORE_SCALE) * 5) + 1));
        List<VocabWord> ordered = new ArrayList<>(context.vocab());
        ordered.sort(Comparator
                .comparingInt((VocabWord word) -> context.wordUse().getOrDefault(word.word(), 0))
                .thenComparingInt(word -> Math.abs(word.band() - targetBand))
                .thenComparingInt(VocabWord::band)
                .thenComparing(VocabWord::id));
        List<WordView> result = new ArrayList<>();
        for (VocabWord word : ordered) {
            if (result.size() >= WORDS_PER_DAY) {
                break;
            }
            result.add(new WordView(word.word(), word.meaning(), word.context(), word.band()));
        }
        return result;
    }

    private boolean supportsTrack(Candidate candidate, String bankTrack) {
        List<String> tracks = Arrays.asList(candidate.examTracks());
        return tracks.contains(bankTrack) || tracks.contains(GENERAL_TRACK);
    }

    private int difficultyDistance(String actual, String wanted) {
        int actualIndex = Arrays.asList(DIFFICULTIES).indexOf(actual.toUpperCase(Locale.ROOT));
        int wantedIndex = Arrays.asList(DIFFICULTIES).indexOf(wanted.toUpperCase(Locale.ROOT));
        return Math.abs(Math.max(0, actualIndex) - Math.max(0, wantedIndex));
    }

    private String lower(String difficulty) {
        int index = Arrays.asList(DIFFICULTIES).indexOf(difficulty);
        return DIFFICULTIES[Math.max(0, index - 1)];
    }

    private Optional<AssessmentRow> latestAssessment(UUID learnerId) {
        return jdbcClient.sql("""
                        select id, goal_code, goal_label, scores::text as scores, coverage, created_at
                        from level_assessment
                        where learner_id = :learnerId
                        order by created_at desc, id desc
                        limit 1
                        """)
                .param("learnerId", learnerId)
                .query((rs, rowNum) -> mapAssessment(rs))
                .stream()
                .findFirst();
    }

    private AssessmentRow mapAssessment(ResultSet rs) throws SQLException {
        return new AssessmentRow(
                UUID.fromString(rs.getString("id")),
                rs.getString("goal_code"),
                rs.getString("goal_label"),
                Arrays.asList(readJson(rs.getString("scores"), Integer[].class)),
                (Integer) rs.getObject("coverage"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private StudyPlanView buildView(UUID learnerId, AssessmentRow assessment, LocalDate today) {
        LevelGoal goal = LevelGoal.fromCode(assessment.goalCode());
        AssessmentReportView report = new AssessmentReportView(
                assessment.id(),
                assessment.goalCode(),
                assessment.goalLabel(),
                assessment.scores(),
                Arrays.stream(goal.targets()).map(target -> target * SCORE_SCALE).boxed().toList(),
                Arrays.stream(goal.weights()).boxed().toList(),
                assessment.coverage(),
                priorities(goal, assessment.scores()),
                assessment.createdAt());

        Map<String, SentencePreview> sentenceCatalog = new HashMap<>();
        jdbcClient.sql("""
                        select id, prompt_zh, difficulty, primary_skill
                        from sentence_version
                        """)
                .query((rs, rowNum) -> new SentencePreview(
                        rs.getString("id"),
                        rs.getString("prompt_zh"),
                        rs.getString("difficulty"),
                        rs.getString("primary_skill")))
                .list()
                .forEach(preview -> sentenceCatalog.put(preview.id(), preview));

        List<DayRow> dayRows = jdbcClient.sql("""
                        select id, plan_date, day_index, focus_axes::text as focus_axes,
                               difficulty, sentence_version_ids::text as sentences, words::text as words,
                               practice_session_id
                        from study_plan_day
                        where learner_id = :learnerId and plan_date between :fromDate and :toDate
                        order by plan_date
                        """)
                .param("learnerId", learnerId)
                .param("fromDate", java.sql.Date.valueOf(today))
                .param("toDate", java.sql.Date.valueOf(today.plusDays(PLAN_DAYS - 1)))
                .query((rs, rowNum) -> new DayRow(
                        UUID.fromString(rs.getString("id")),
                        rs.getDate("plan_date").toLocalDate(),
                        rs.getInt("day_index"),
                        readJson(rs.getString("focus_axes"), Integer[].class),
                        rs.getString("difficulty"),
                        readJson(rs.getString("sentences"), String[].class),
                        readJson(rs.getString("words"), WordView[].class),
                        uuidOrNull(rs.getString("practice_session_id"))))
                .list();

        List<StudyPlanDayView> days = new ArrayList<>();
        for (DayRow row : dayRows) {
            List<FocusView> focus = new ArrayList<>();
            for (Integer axis : row.focusAxes()) {
                Integer score = assessment.scores().get(axis);
                focus.add(new FocusView(axis, AXIS_LABELS[axis], score,
                        goal.targets()[axis] * SCORE_SCALE,
                        difficultyForScore(score)));
            }
            List<SentencePreview> sentences = new ArrayList<>();
            for (String id : row.sentenceIds()) {
                SentencePreview preview = sentenceCatalog.get(id);
                if (preview != null) {
                    sentences.add(preview);
                }
            }
            SessionProgress progress = sessionProgress(row.sessionId(), sentences.size());
            days.add(new StudyPlanDayView(
                    row.id(),
                    row.date().toString(),
                    row.dayIndex(),
                    row.date().equals(today),
                    focus,
                    row.difficulty(),
                    Math.max(10, sentences.size() * 3),
                    progress.status(),
                    row.sessionId(),
                    progress.total(),
                    progress.completed(),
                    sentences,
                    Arrays.asList(row.words())));
        }
        return new StudyPlanView(report, today.toString(), days);
    }

    private SessionProgress sessionProgress(UUID sessionId, int fallbackTotal) {
        if (sessionId == null) {
            return new SessionProgress("NOT_STARTED", fallbackTotal, 0);
        }
        return jdbcClient.sql("""
                        select ps.status, ps.total,
                               (select count(*) from practice_item pi
                                where pi.session_id = ps.id and pi.status <> 'OPEN') as done
                        from practice_session ps
                        where ps.id = :sessionId
                        """)
                .param("sessionId", sessionId)
                .query((rs, rowNum) -> {
                    String status = rs.getString("status");
                    int total = rs.getInt("total");
                    int done = rs.getInt("done");
                    if ("COMPLETED".equals(status)) {
                        return new SessionProgress("COMPLETED", total, total);
                    }
                    if ("ABANDONED".equals(status)) {
                        return new SessionProgress("NOT_STARTED", total, 0);
                    }
                    return new SessionProgress("IN_PROGRESS", total, Math.min(done, total));
                })
                .stream()
                .findFirst()
                .orElseGet(() -> new SessionProgress("NOT_STARTED", fallbackTotal, 0));
    }

    private String correctMeaning(String optionsJson) {
        try {
            AnswerOption[] options = objectMapper.readValue(optionsJson, AnswerOption[].class);
            return Arrays.stream(options)
                    .filter(AnswerOption::correct)
                    .map(AnswerOption::label)
                    .findFirst()
                    .orElse("");
        } catch (Exception exception) {
            return "";
        }
    }

    private <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception exception) {
            throw new IllegalStateException("无法解析学习计划数据", exception);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("无法保存学习计划数据", exception);
        }
    }

    private UUID uuidOrNull(String value) {
        return value == null || value.isBlank() ? null : UUID.fromString(value);
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record Candidate(String id, String stableId, String[] examTracks, String difficulty,
                             String topicCode, String primarySkill) {
    }

    private record VocabWord(String id, String word, int band, String context, String meaning) {
    }

    private record AnswerOption(String id, String label, boolean correct) {
    }

    private record AssessmentRow(UUID id, String goalCode, String goalLabel, List<Integer> scores,
                                 Integer coverage, Instant createdAt) {
    }

    private record DayRow(UUID id, LocalDate date, int dayIndex, Integer[] focusAxes,
                          String difficulty, String[] sentenceIds, WordView[] words, UUID sessionId) {
    }

    private record DayStartRow(UUID id, String[] sentenceIds, UUID sessionId) {
    }

    private record ExistingDayRow(LocalDate date, String[] sentenceIds, WordView[] words) {
    }

    private record PlanContext(List<Candidate> candidates, List<VocabWord> vocab,
                               Map<String, Integer> sentenceUse, Map<String, Integer> wordUse,
                               Set<String> recentSentenceIds) {
    }

    private record SessionProgress(String status, int total, int completed) {
    }
}
