package com.company.diary.mood;

import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.MoodDoc;
import com.company.diary.doc.TagDoc;
import com.company.diary.entity.EmotionTag;
import com.company.diary.vault.VaultService;
import io.jmix.core.CoreProperties;
import io.jmix.core.DataManager;
import io.jmix.core.Messages;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.DoublePredicate;
import java.util.stream.Collectors;

/**
 * Mood check-ins and own emotion tags, sealed like everything else. Tags are keys: built-in codes or
 * {@code own:<uuid>}. While the diary is hidden only built-in tags (and new own ones) can be picked.
 */
@Service
public class MoodService {

    public static final double LOW_DAY = 2.0;
    public static final double HIGH_DAY = 4.0;
    public static final int MAX_TAG_NAME = 64;
    static final int TOP_TAGS = 10;
    private static final String MESSAGES = "com.company.diary.mood";
    private static final String OWN = "own:";

    private final DiaryCache cache;
    private final VaultService vaultService;
    private final DataManager dataManager;
    private final Messages messages;
    private final CoreProperties coreProperties;
    private final Clock clock;

    public MoodService(final DiaryCache cache, final VaultService vaultService, final DataManager dataManager,
                       final Messages messages, final CoreProperties coreProperties, final Clock clock) {
        this.cache = cache;
        this.vaultService = vaultService;
        this.dataManager = dataManager;
        this.messages = messages;
        this.coreProperties = coreProperties;
        this.clock = clock;
    }

    /** Built-in tags in their fixed order, then own tags by name (own only while the diary is open). */
    public List<TagChoice> availableTags() {
        List<TagChoice> result = new ArrayList<>(builtIn().stream()
                .map(t -> new TagChoice(t.getCode(), builtInName(t.getCode()), false)).toList());
        if (vaultService.isUnlocked()) {
            result.addAll(ownTags());
        }
        return result;
    }

    public List<TagChoice> ownTags() {
        return cache.tags().stream().filter(t -> !t.isTrashed())
                .sorted(Comparator.comparing(TagDoc::getName, String.CASE_INSENSITIVE_ORDER))
                .map(t -> new TagChoice(OWN + t.getId(), t.getName(), true))
                .toList();
    }

    public String tagName(final String key) {
        if (key.startsWith(OWN)) {
            if (!vaultService.isUnlocked()) {
                return "?";
            }
            return cache.find(UUID.fromString(key.substring(OWN.length())), TagDoc.class)
                    .map(TagDoc::getName).orElse("?");
        }
        return builtInName(key);
    }

    /**
     * The tag with this name, ignoring case and surrounding spaces: a built-in one (in any UI language),
     * an own one, or a new own tag. Blank names give nothing. While hidden, own tags cannot be compared,
     * so a new one is created.
     */
    public Optional<String> findOrCreateTag(@Nullable final String name) {
        String wanted = name == null ? "" : name.strip();
        if (wanted.isEmpty()) {
            return Optional.empty();
        }
        Optional<String> existing = keyOfName(wanted, null);
        if (existing.isPresent()) {
            return existing;
        }
        if (wanted.length() > MAX_TAG_NAME) {
            throw new MoodInvalidException("tag.tooLong");
        }
        TagDoc tag = new TagDoc();
        tag.setName(wanted);
        return Optional.of(OWN + cache.save(tag).getId());
    }

    public MoodDoc checkIn(final int score, final Collection<String> tags, @Nullable final String note,
                           @Nullable final UUID entryId) {
        if (score < 1 || score > 5) {
            throw new MoodInvalidException("score");
        }
        MoodDoc mood = new MoodDoc();
        mood.setAt(OffsetDateTime.now(clock));
        mood.setScore(score);
        mood.setTags(new ArrayList<>(tags));
        mood.setNote(note == null || note.isBlank() ? null : note);
        mood.setEntryId(entryId);
        return cache.save(mood);
    }

    /** Check-ins of days {@code from}..{@code to} (inclusive, in {@code zone}), newest first. */
    public List<MoodDoc> checkIns(final LocalDate from, final LocalDate to, final ZoneId zone) {
        OffsetDateTime start = from.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
        return cache.moods().stream()
                .filter(m -> !m.isTrashed() && m.getAt() != null)
                .filter(m -> !m.getAt().isBefore(start) && m.getAt().isBefore(end))
                .sorted(Comparator.comparing(MoodDoc::getAt).reversed())
                .toList();
    }

    public MoodStats stats(final LocalDate from, final LocalDate to, final ZoneId zone) {
        return stats(checkIns(from, to, zone), from, to, zone);
    }

    /** Statistics over already loaded check-ins (a view shows the list and the charts from one load). */
    public MoodStats stats(final List<MoodDoc> checkIns, final LocalDate from, final LocalDate to,
                           final ZoneId zone) {
        Map<LocalDate, List<MoodDoc>> byDay = checkIns.stream()
                .collect(Collectors.groupingBy(c -> c.getAt().atZoneSameInstant(zone).toLocalDate()));
        List<MoodStats.DayMood> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            List<MoodDoc> day = byDay.getOrDefault(d, List.of());
            days.add(new MoodStats.DayMood(d, average(day), day.size()));
        }
        return new MoodStats(days, tagCounts(byDay, avg -> avg <= LOW_DAY), tagCounts(byDay, avg -> avg >= HIGH_DAY));
    }

    public void delete(final UUID id) {
        cache.delete(id);
    }

    public void renameTag(final String key, @Nullable final String name) {
        TagDoc tag = own(key);
        String wanted = name == null ? "" : name.strip();
        if (wanted.isEmpty() || wanted.length() > MAX_TAG_NAME) {
            throw new MoodInvalidException("tag.badName");
        }
        if (keyOfName(wanted, key).isPresent()) {
            throw new MoodInvalidException("tag.duplicate");
        }
        tag.setName(wanted);
        cache.save(tag);
    }

    /** Deletes an own tag and takes it off every check-in; the check-ins stay. */
    public void deleteTag(final String key) {
        TagDoc tag = own(key);
        for (MoodDoc mood : cache.moods()) {
            if (mood.getTags().remove(key)) {
                cache.save(mood);
            }
        }
        cache.delete(tag.getId());
    }

    private TagDoc own(final String key) {
        if (!key.startsWith(OWN)) {
            throw new MoodInvalidException("tag.builtIn");
        }
        return cache.find(UUID.fromString(key.substring(OWN.length())), TagDoc.class)
                .orElseThrow(() -> new MoodInvalidException("tag.missing"));
    }

    /** The key of a tag called {@code name} (any UI language for built-ins), other than {@code except}. */
    private Optional<String> keyOfName(final String name, @Nullable final String except) {
        for (EmotionTag t : builtIn()) {
            boolean match = coreProperties.getAvailableLocales().stream()
                    .map(l -> messages.getMessage(MESSAGES, "emotion." + t.getCode(), l))
                    .anyMatch(name::equalsIgnoreCase);
            if (match && !t.getCode().equals(except)) {
                return Optional.of(t.getCode());
            }
        }
        if (vaultService.isUnlocked()) {
            return ownTags().stream()
                    .filter(t -> !t.key().equals(except) && t.name().equalsIgnoreCase(name))
                    .map(TagChoice::key)
                    .findFirst();
        }
        return Optional.empty();
    }

    private List<EmotionTag> builtIn() {
        return dataManager.load(EmotionTag.class).all().list().stream()
                .sorted(Comparator.comparing(EmotionTag::getPosition))
                .toList();
    }

    private String builtInName(final String code) {
        return messages.getMessage(MESSAGES, "emotion." + code);
    }

    @Nullable
    private static Double average(final List<MoodDoc> day) {
        if (day.isEmpty()) {
            return null;
        }
        double avg = day.stream().mapToInt(MoodDoc::getScore).average().orElseThrow();
        return Math.round(avg * 100) / 100.0;
    }

    private List<MoodStats.TagCount> tagCounts(final Map<LocalDate, List<MoodDoc>> byDay,
                                               final DoublePredicate dayMatches) {
        Map<String, Long> counts = new HashMap<>();
        byDay.values().stream()
                .filter(day -> dayMatches.test(Objects.requireNonNull(average(day))))
                .flatMap(List::stream)
                .flatMap(c -> c.getTags().stream())
                .forEach(t -> counts.merge(t, 1L, Long::sum));
        return counts.entrySet().stream()
                .map(e -> new MoodStats.TagCount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(MoodStats.TagCount::count).reversed()
                        .thenComparing(t -> tagName(t.tag()), String.CASE_INSENSITIVE_ORDER))
                .limit(TOP_TAGS)
                .toList();
    }
}
