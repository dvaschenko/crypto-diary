package com.company.diary.mood;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.Entry;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.SecretText;
import io.jmix.core.CoreProperties;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.Messages;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.DoublePredicate;
import java.util.stream.Collectors;

/**
 * Mood check-ins of the current user: tags, saving a check-in, and the numbers behind the charts.
 */
@Service
public class MoodService {

    public static final double LOW_DAY = 2.0;
    public static final double HIGH_DAY = 4.0;
    static final int TOP_TAGS = 10;
    private static final String MESSAGES = "com.company.diary.mood";

    private final DataManager dataManager;
    private final Messages messages;
    private final CoreProperties coreProperties;
    private final Clock clock;

    public MoodService(final DataManager dataManager, final Messages messages, final CoreProperties coreProperties,
                       final Clock clock) {
        this.dataManager = dataManager;
        this.messages = messages;
        this.coreProperties = coreProperties;
        this.clock = clock;
    }

    /** Built-in tags in their fixed order, then own tags by name. */
    public List<EmotionTag> availableTags() {
        List<EmotionTag> all = dataManager.load(EmotionTag.class).all().list();
        List<EmotionTag> result = new ArrayList<>(all.stream().filter(t -> t.getCode() != null)
                .sorted(Comparator.comparing(EmotionTag::getPosition, Comparator.nullsLast(Integer::compare)))
                .toList());
        all.stream().filter(t -> t.getCode() == null)
                .sorted(Comparator.comparing(EmotionTag::getName, String.CASE_INSENSITIVE_ORDER))
                .forEach(result::add);
        return result;
    }

    public String tagName(final EmotionTag tag) {
        return tag.getCode() != null ? messages.getMessage(MESSAGES, "emotion." + tag.getCode()) : tag.getName();
    }

    /**
     * The tag with this name, ignoring case and surrounding spaces: a built-in one (in any UI language),
     * an own one, or a new own tag. Blank names give nothing.
     */
    public Optional<EmotionTag> findOrCreateTag(@Nullable final String name) {
        String wanted = name == null ? "" : name.strip();
        if (wanted.isEmpty()) {
            return Optional.empty();
        }
        for (EmotionTag tag : availableTags()) {
            if (namesOf(tag).stream().anyMatch(wanted::equalsIgnoreCase)) {
                return Optional.of(tag);
            }
        }
        EmotionTag tag = dataManager.create(EmotionTag.class);
        tag.setName(wanted);
        return Optional.of(dataManager.save(tag));
    }

    /** The current user's own tags, by name. */
    public List<EmotionTag> ownTags() {
        return availableTags().stream().filter(t -> t.getCode() == null).toList();
    }

    /**
     * Renames an own tag. Names of other tags (built-in in any UI language, or own) are refused.
     */
    public EmotionTag renameTag(final EmotionTag tag, @Nullable final String name) {
        requireOwn(tag);
        String wanted = name == null ? "" : name.strip();
        boolean taken = availableTags().stream()
                .filter(t -> !t.getId().equals(tag.getId()))
                .anyMatch(t -> namesOf(t).stream().anyMatch(wanted::equalsIgnoreCase));
        if (taken) {
            throw new MoodInvalidException("tag.duplicate");
        }
        EmotionTag fresh = dataManager.load(EmotionTag.class).id(tag.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("owner", FetchPlan.INSTANCE_NAME))
                .one();
        fresh.setName(wanted);
        return dataManager.save(fresh);
    }

    /** Deletes an own tag; check-ins keep their other tags. */
    public void deleteTag(final EmotionTag tag) {
        requireOwn(tag);
        dataManager.remove(dataManager.load(EmotionTag.class).id(tag.getId()).one());
    }

    private static void requireOwn(final EmotionTag tag) {
        if (tag.getCode() != null) {
            throw new MoodInvalidException("tag.builtIn");
        }
    }

    private List<String> namesOf(final EmotionTag tag) {
        if (tag.getCode() == null) {
            return List.of(tag.getName());
        }
        return coreProperties.getAvailableLocales().stream()
                .map(locale -> messages.getMessage(MESSAGES, "emotion." + tag.getCode(), locale))
                .toList();
    }

    /**
     * Saves a check-in made now. A blank note is not stored; a locked note is sealed on save
     * ({@link com.company.diary.vault.VaultLockedException} if the vault is closed).
     */
    public MoodCheckIn checkIn(final int score, final Collection<EmotionTag> tags, @Nullable final String note,
                               final boolean lockNote, @Nullable final Entry entry) {
        MoodCheckIn checkIn = dataManager.create(MoodCheckIn.class);
        checkIn.setAt(OffsetDateTime.now(clock));
        checkIn.setScore(score);
        checkIn.setTags(new ArrayList<>(tags));
        checkIn.setEntry(entry);
        SecretText text = checkIn.getNote();
        if (note == null || note.isBlank()) {
            text.setPlain(null);
            text.setLocked(false);
        } else {
            text.setPlain(note);
            text.setLocked(lockNote);
        }
        return dataManager.save(checkIn);
    }

    /** Check-ins of days {@code from}..{@code to} (inclusive, in {@code zone}), newest first. */
    public List<MoodCheckIn> checkIns(final LocalDate from, final LocalDate to, final ZoneId zone) {
        return dataManager.load(MoodCheckIn.class)
                .query("e.at >= ?1 and e.at < ?2 order by e.at desc",
                        from.atStartOfDay(zone).toOffsetDateTime(),
                        to.plusDays(1).atStartOfDay(zone).toOffsetDateTime())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE)
                        .add("tags", FetchPlan.BASE)
                        .add("entry", FetchPlan.INSTANCE_NAME))
                .list();
    }

    public MoodStats stats(final LocalDate from, final LocalDate to, final ZoneId zone) {
        Map<LocalDate, List<MoodCheckIn>> byDay = checkIns(from, to, zone).stream()
                .collect(Collectors.groupingBy(c -> c.getAt().atZoneSameInstant(zone).toLocalDate()));
        List<MoodStats.DayMood> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            List<MoodCheckIn> day = byDay.getOrDefault(d, List.of());
            days.add(new MoodStats.DayMood(d, average(day), day.size()));
        }
        return new MoodStats(days, tagCounts(byDay, avg -> avg <= LOW_DAY), tagCounts(byDay, avg -> avg >= HIGH_DAY));
    }

    public void delete(final MoodCheckIn checkIn) {
        dataManager.remove(checkIn);
    }

    @Nullable
    private static Double average(final List<MoodCheckIn> day) {
        if (day.isEmpty()) {
            return null;
        }
        double avg = day.stream().mapToInt(MoodCheckIn::getScore).average().orElseThrow();
        return Math.round(avg * 100) / 100.0;
    }

    private List<MoodStats.TagCount> tagCounts(final Map<LocalDate, List<MoodCheckIn>> byDay,
                                               final DoublePredicate dayMatches) {
        Map<UUID, EmotionTag> tags = new HashMap<>();
        Map<UUID, Long> counts = new HashMap<>();
        byDay.values().stream()
                .filter(day -> dayMatches.test(Objects.requireNonNull(average(day))))
                .flatMap(List::stream)
                .flatMap(c -> c.getTags().stream())
                .forEach(t -> {
                    tags.put(t.getId(), t);
                    counts.merge(t.getId(), 1L, Long::sum);
                });
        return counts.entrySet().stream()
                .map(e -> new MoodStats.TagCount(tags.get(e.getKey()), e.getValue()))
                .sorted(Comparator.comparingLong(MoodStats.TagCount::count).reversed()
                        .thenComparing(t -> tagName(t.tag()), String.CASE_INSENSITIVE_ORDER))
                .limit(TOP_TAGS)
                .toList();
    }
}
