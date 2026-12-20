package com.yingyou.practice;

import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 将整句练习转为短语填空：保留大部分句子，只空出 1~2 个短语供学习者填写。
 */
@Service
public class ClozeService {

    private static final Pattern TOKEN_PARTS = Pattern.compile("^(.*?)([^A-Za-z0-9']*)$");

    public record ClozeWord(int length, String trailing, int wordIndex) {
    }

    public record ClozePart(String kind, String text, Integer blankIndex, List<ClozeWord> words) {
    }

    public record ClozeBlankWord(String answer, String display, String trailing, int length) {
    }

    public record Cloze(String sentence, List<ClozePart> parts, List<ClozeBlankWord> blankWords) {
    }

    public Cloze build(SentenceContentRepository.SentenceContent content) {
        List<String> tokens = splitTokens(content.canonicalEn());
        if (tokens.isEmpty()) {
            return new Cloze(content.canonicalEn(), List.of(), List.of());
        }

        List<Span> spans = alignSegments(tokens, content.explanationSegments());
        if (spans == null || spans.size() < 2) {
            spans = fallbackSpans(tokens);
        }
        List<Span> blanks = chooseBlanks(tokens, spans, content.targetLexemes());
        if (blanks.isEmpty()) {
            blanks = fallbackSingleBlank(tokens);
        }
        return assemble(content.canonicalEn(), tokens, blanks);
    }

    public String blankText(Cloze cloze) {
        List<String> words = new ArrayList<>();
        for (ClozeBlankWord word : cloze.blankWords()) {
            words.add(word.display());
        }
        return String.join(" ", words);
    }

    private List<Span> alignSegments(List<String> tokens, List<ExplanationSegmentView> segments) {
        if (segments == null || segments.isEmpty()) {
            return null;
        }
        List<Span> spans = new ArrayList<>();
        int cursor = 0;
        for (ExplanationSegmentView segment : segments) {
            if (segment == null || segment.text() == null || segment.text().isBlank()) {
                return null;
            }
            List<String> segmentTokens = splitTokens(segment.text());
            if (segmentTokens.isEmpty() || cursor + segmentTokens.size() > tokens.size()) {
                return null;
            }
            for (int index = 0; index < segmentTokens.size(); index++) {
                if (!normalizeWord(tokens.get(cursor + index))
                        .equals(normalizeWord(segmentTokens.get(index)))) {
                    return null;
                }
            }
            spans.add(new Span(cursor, cursor + segmentTokens.size() - 1, segment.role()));
            cursor += segmentTokens.size();
        }
        return cursor == tokens.size() ? spans : null;
    }

    private List<Span> fallbackSpans(List<String> tokens) {
        int size = tokens.size();
        if (size <= 1) {
            return List.of(new Span(0, 0, "SENTENCE"));
        }
        int chunk = Math.max(1, size / 3);
        List<Span> spans = new ArrayList<>();
        int start = 0;
        while (start < size) {
            int end = Math.min(size - 1, start + chunk - 1);
            if (size - 1 - end < chunk && end < size - 1) {
                end = size - 1;
            }
            spans.add(new Span(start, end, "CHUNK"));
            start = end + 1;
        }
        return spans;
    }

    private List<Span> chooseBlanks(List<String> tokens, List<Span> spans, List<String> targetLexemes) {
        int totalWords = tokens.size();
        int limit = Math.max(2, Math.min(7, (int) Math.ceil(totalWords / 2.0)));
        List<ScoredSpan> scored = new ArrayList<>();
        for (Span span : spans) {
            int words = span.wordCount();
            int score = roleScore(span.role());
            if (words >= 2 && words <= 3) {
                score += 3;
            } else if (words == 1 || words == 4) {
                score += 1;
            } else {
                score -= 2;
            }
            score += lexemeBonus(tokens.subList(span.start(), span.end() + 1), targetLexemes);
            scored.add(new ScoredSpan(span, score));
        }
        scored.sort(Comparator.comparingInt(ScoredSpan::score).reversed()
                .thenComparingInt(item -> item.span().start()));

        List<Span> selected = new ArrayList<>();
        int selectedWords = 0;
        for (ScoredSpan candidate : scored) {
            if (selected.size() >= 2) {
                break;
            }
            int words = candidate.span().wordCount();
            if (selectedWords + words > limit) {
                continue;
            }
            if (totalWords - (selectedWords + words) < 2) {
                continue;
            }
            selected.add(candidate.span());
            selectedWords += words;
        }
        selected.sort(Comparator.comparingInt(Span::start));
        return selected;
    }

    private List<Span> fallbackSingleBlank(List<String> tokens) {
        int size = tokens.size();
        if (size <= 1) {
            return List.of(new Span(0, 0, "CHUNK"));
        }
        int start = Math.min(1, size - 2);
        int end = Math.min(size - 2, start + 1);
        if (end < start) {
            end = start;
        }
        return List.of(new Span(start, end, "CHUNK"));
    }

    private int lexemeBonus(List<String> spanTokens, List<String> targetLexemes) {
        if (targetLexemes == null || targetLexemes.isEmpty()) {
            return 0;
        }
        List<String> normalizedSpan = spanTokens.stream().map(this::normalizeWord).toList();
        int bonus = 0;
        for (String lexeme : targetLexemes) {
            if (lexeme == null || lexeme.isBlank()) {
                continue;
            }
            List<String> lexemeTokens = splitTokens(lexeme).stream()
                    .map(this::normalizeWord)
                    .filter(token -> !token.isEmpty())
                    .toList();
            if (!lexemeTokens.isEmpty() && containsSequence(normalizedSpan, lexemeTokens)) {
                bonus += 2;
            }
        }
        return bonus;
    }

    private boolean containsSequence(List<String> sequence, List<String> target) {
        if (target.size() > sequence.size()) {
            return false;
        }
        for (int start = 0; start <= sequence.size() - target.size(); start++) {
            boolean matched = true;
            for (int offset = 0; offset < target.size(); offset++) {
                if (!sequence.get(start + offset).equals(target.get(offset))) {
                    matched = false;
                    break;
                }
            }
            if (matched) {
                return true;
            }
        }
        return false;
    }

    private int roleScore(String role) {
        if (role == null) {
            return 2;
        }
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "VERB", "VERB_PHRASE", "CONJUNCTION_VERB" -> 5;
            case "PREDICATE", "PREDICATE_1", "PREDICATE_2", "OBJECT", "OBJECT_COMPLEMENT" -> 4;
            case "PURPOSE", "CONDITION", "CONDITION_CLAUSE", "TIME_CLAUSE", "CONCESSION_CLAUSE" -> 3;
            default -> 2;
        };
    }

    private Cloze assemble(String sentence, List<String> tokens, List<Span> blanks) {
        List<ClozePart> parts = new ArrayList<>();
        List<ClozeBlankWord> blankWords = new ArrayList<>();
        StringBuilder fixedText = new StringBuilder();
        int tokenIndex = 0;
        int blankNumber = 0;

        for (Span blank : blanks) {
            while (tokenIndex < blank.start()) {
                appendTextToken(fixedText, tokens.get(tokenIndex));
                tokenIndex++;
            }
            flushText(parts, fixedText);

            List<ClozeWord> wordViews = new ArrayList<>();
            for (int index = blank.start(); index <= blank.end(); index++) {
                TokenParts tokenParts = splitToken(tokens.get(index));
                if (tokenParts.word().isEmpty()) {
                    appendTextToken(fixedText, tokens.get(index));
                    tokenIndex++;
                    continue;
                }
                int length = tokenParts.word().codePointCount(0, tokenParts.word().length());
                int flatIndex = blankWords.size();
                blankWords.add(new ClozeBlankWord(
                        normalizeWord(tokenParts.word()),
                        tokenParts.word(),
                        tokenParts.trailing(),
                        length));
                wordViews.add(new ClozeWord(length, tokenParts.trailing(), flatIndex));
                tokenIndex++;
            }
            if (!wordViews.isEmpty()) {
                parts.add(new ClozePart("BLANK", null, blankNumber++, wordViews));
            }
        }

        while (tokenIndex < tokens.size()) {
            appendTextToken(fixedText, tokens.get(tokenIndex));
            tokenIndex++;
        }
        flushText(parts, fixedText);
        return new Cloze(sentence, parts, blankWords);
    }

    private void appendTextToken(StringBuilder buffer, String token) {
        if (!buffer.isEmpty()) {
            buffer.append(' ');
        }
        buffer.append(token);
    }

    private void flushText(List<ClozePart> parts, StringBuilder buffer) {
        if (!buffer.isEmpty()) {
            parts.add(new ClozePart("TEXT", buffer.toString(), null, List.of()));
            buffer.setLength(0);
        }
    }

    private TokenParts splitToken(String token) {
        Matcher matcher = TOKEN_PARTS.matcher(token);
        if (!matcher.matches()) {
            return new TokenParts(token, "");
        }
        String word = matcher.group(1);
        String trailing = matcher.group(2);
        if (word.isEmpty() && !trailing.isEmpty()) {
            return new TokenParts("", trailing);
        }
        return new TokenParts(word, trailing);
    }

    private List<String> splitTokens(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String[] raw = text.trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String token : raw) {
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private String normalizeWord(String token) {
        String value = Normalizer.normalize(token, Normalizer.Form.NFKC);
        value = value.replace('\u2018', '\'').replace('\u2019', '\'');
        value = value.toLowerCase(Locale.ROOT);
        return value.replaceAll("^[^a-z0-9']+|[^a-z0-9']+$", "");
    }

    private record Span(int start, int end, String role) {
        int wordCount() {
            return end - start + 1;
        }
    }

    private record ScoredSpan(Span span, int score) {
    }

    private record TokenParts(String word, String trailing) {
    }
}
