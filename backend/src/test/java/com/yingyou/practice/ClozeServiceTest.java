package com.yingyou.practice;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClozeServiceTest {

    private final ClozeService clozeService = new ClozeService();

    @Test
    void leavesOnlyOneOrTwoPhrasesBlank() {
        SentenceContentRepository.SentenceContent content = new SentenceContentRepository.SentenceContent(
                "sv-1",
                "和去年相比，今年更多学生选择住校。",
                "描述学生住宿选择的变化。",
                "Compared with last year, more students choose to live on campus this year.",
                List.of(),
                List.of(
                        new ExplanationSegmentView("Compared with last year,", "ADVERBIAL", "和去年相比"),
                        new ExplanationSegmentView("more students", "SUBJECT", "更多学生"),
                        new ExplanationSegmentView("choose", "VERB", "选择"),
                        new ExplanationSegmentView("to live on campus", "OBJECT", "住校"),
                        new ExplanationSegmentView("this year", "ADVERBIAL", "今年")),
                "compared with 引导比较状语；choose to do 表示选择做某事。",
                List.of("COMPARISON", "PAST_PARTICIPLE_PHRASE", "SIMPLE_PRESENT"),
                List.of("compared with", "live on campus"),
                "D2",
                "COMPARISON");

        ClozeService.Cloze cloze = clozeService.build(content);

        long blankParts = cloze.parts().stream().filter(part -> "BLANK".equals(part.kind())).count();
        assertTrue(blankParts >= 1 && blankParts <= 2, "应只空出 1~2 个短语");
        assertFalse(cloze.blankWords().isEmpty());
        assertTrue(cloze.blankWords().size() < 13, "不应要求拼写整句");
        assertTrue(cloze.parts().stream().anyMatch(part -> "TEXT".equals(part.kind()) && part.text() != null));
        assertEquals(cloze.blankWords().size(),
                cloze.parts().stream()
                        .filter(part -> "BLANK".equals(part.kind()))
                        .mapToInt(part -> part.words().size())
                        .sum());
        assertFalse(clozeService.blankText(cloze).isBlank());
    }
}
