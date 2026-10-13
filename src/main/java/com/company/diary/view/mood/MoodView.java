package com.company.diary.view.mood;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.SecretText;
import com.company.diary.mood.MoodService;
import com.company.diary.mood.MoodStats;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.router.Route;
import io.jmix.chartsflowui.component.Chart;
import io.jmix.chartsflowui.data.item.MapDataItem;
import io.jmix.chartsflowui.kit.component.model.DataSet;
import io.jmix.chartsflowui.kit.component.model.axis.AxisType;
import io.jmix.chartsflowui.kit.component.model.axis.XAxis;
import io.jmix.chartsflowui.kit.component.model.axis.YAxis;
import io.jmix.chartsflowui.kit.component.model.series.AbstractSeries;
import io.jmix.chartsflowui.kit.component.model.series.BarSeries;
import io.jmix.chartsflowui.kit.component.model.series.Encode;
import io.jmix.chartsflowui.kit.component.model.series.LineSeries;
import io.jmix.chartsflowui.kit.data.chart.ListChartItems;
import io.jmix.core.Messages;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.UiComponents;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Mood over the last 30 or 90 days: daily average, tags of low and high days, the check-ins themselves.
 */
@Route(value = "mood", layout = MainView.class)
@ViewController(id = "MoodCheckIn.list")
@ViewDescriptor(path = "mood-view.xml")
public class MoodView extends StandardView {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM");
    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    @ViewComponent
    private HorizontalLayout toolbar;
    @ViewComponent
    private Span emptyHint;
    @ViewComponent
    private VerticalLayout chartsBox;
    @ViewComponent
    private VerticalLayout listBox;

    @Autowired
    private MoodService moodService;
    @Autowired
    private MoodDialogs moodDialogs;
    @Autowired
    private VaultService vaultService;
    @Autowired
    private UiComponents uiComponents;
    @Autowired
    private Messages messages;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private CurrentAuthentication currentAuthentication;

    private final RadioButtonGroup<Integer> periodField = new RadioButtonGroup<>();
    private final Grid<MoodCheckIn> grid = new Grid<>();
    private Chart dailyChart;
    private Chart lowTagsChart;
    private Chart highTagsChart;
    private List<MapDataItem> dailyItems = List.of();
    private List<MapDataItem> lowTagItems = List.of();
    private List<MapDataItem> highTagItems = List.of();
    private List<MoodCheckIn> checkIns = List.of();

    @Subscribe
    public void onInit(final InitEvent event) {
        periodField.setId("periodField");
        periodField.setItems(30, 90);
        periodField.setItemLabelGenerator(days -> message("period." + days));
        periodField.setValue(30);
        periodField.addValueChangeListener(e -> refresh());
        Button newCheckIn = new Button(message("newCheckIn"), VaadinIcon.PLUS.create(),
                e -> moodDialogs.open(null, this::refresh));
        newCheckIn.setId("newCheckInButton");
        toolbar.add(periodField, newCheckIn);

        dailyChart = lineChart("dailyChart", message("chart.average"));
        lowTagsChart = barChart("lowTagsChart", message("chart.count"));
        highTagsChart = barChart("highTagsChart", message("chart.count"));
        chartsBox.add(new H4(message("chart.daily")), dailyChart);
        HorizontalLayout tags = new HorizontalLayout(
                titled(message("chart.lowDays"), lowTagsChart), titled(message("chart.highDays"), highTagsChart));
        tags.setWidthFull();
        chartsBox.add(tags);

        grid.setId("checkInsGrid");
        grid.setAllRowsVisible(true);
        grid.addColumn(this::atText).setHeader(message("col.at"))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(MoodCheckIn::getScore).setHeader(message("col.score")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(c -> c.getTags().stream().map(moodService::tagName).collect(Collectors.joining(", ")))
                .setHeader(message("col.tags"));
        grid.addColumn(this::noteText).setHeader(message("col.note")).setFlexGrow(2);
        grid.addColumn(c -> c.getEntry() == null || c.getEntry().getTitle() == null ? "" : c.getEntry().getTitle())
                .setHeader(message("col.entry"));
        grid.addComponentColumn(c -> {
            Button delete = new Button(VaadinIcon.TRASH.create(), e -> confirmDelete(c));
            delete.setId("delete-" + c.getId());
            delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            return delete;
        }).setAutoWidth(true).setFlexGrow(0);
        listBox.add(grid);
        refresh();
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        grid.getDataProvider().refreshAll();
    }

    /** Text shown for a note: hidden while the diary is closed, lost after a vault reset. */
    public String noteText(final MoodCheckIn checkIn) {
        SecretText note = checkIn.getNote();
        if (Boolean.TRUE.equals(note.getLost())) {
            return message("note.lost");
        }
        if (Boolean.TRUE.equals(note.getLocked())) {
            return vaultService.isUnlocked()
                    ? vaultService.reveal(note, vaultService.moodAad(checkIn))
                    : message("note.hidden");
        }
        return note.getPlain() == null ? "" : note.getPlain();
    }

    public String atText(final MoodCheckIn checkIn) {
        return checkIn.getAt().atZoneSameInstant(zone()).format(AT);
    }

    /** Deletes without asking. Public for UI tests; the trash button asks first. */
    public void deleteConfirmed(final MoodCheckIn checkIn) {
        moodService.delete(checkIn);
        refresh();
    }

    public List<MapDataItem> dailyItems() {
        return dailyItems;
    }

    public List<MapDataItem> lowTagItems() {
        return lowTagItems;
    }

    public List<MapDataItem> highTagItems() {
        return highTagItems;
    }

    public List<MoodCheckIn> checkIns() {
        return checkIns;
    }

    public String message(final String key) {
        return messages.getMessage(getClass(), key);
    }

    private void refresh() {
        ZoneId zone = zone();
        LocalDate to = LocalDate.now(zone);
        LocalDate from = to.minusDays(periodField.getValue() - 1L);
        MoodStats stats = moodService.stats(from, to, zone);
        checkIns = moodService.checkIns(from, to, zone);

        dailyItems = new ArrayList<>();
        for (MoodStats.DayMood d : stats.days()) {
            dailyItems.add(new MapDataItem().add("day", d.day().format(DAY)).add("average", d.average()));
        }
        lowTagItems = tagItems(stats.lowDayTags());
        highTagItems = tagItems(stats.highDayTags());
        setData(dailyChart, dailyItems, "day", "average");
        setData(lowTagsChart, lowTagItems, "tag", "count");
        setData(highTagsChart, highTagItems, "tag", "count");

        grid.setItems(checkIns);
        boolean empty = checkIns.isEmpty();
        emptyHint.setVisible(empty);
        chartsBox.setVisible(!empty);
        listBox.setVisible(!empty);
    }

    private List<MapDataItem> tagItems(final List<MoodStats.TagCount> counts) {
        List<MapDataItem> items = new ArrayList<>();
        for (MoodStats.TagCount t : counts) {
            items.add(new MapDataItem().add("tag", moodService.tagName(t.tag())).add("count", t.count()));
        }
        return items;
    }

    private static void setData(final Chart chart, final List<MapDataItem> items, final String category,
                                final String value) {
        chart.setDataSet(new DataSet().withSource(new DataSet.Source<MapDataItem>()
                .withDataProvider(new ListChartItems<>(items))
                .withCategoryField(category)
                .withValueFields(value)));
    }

    private Chart lineChart(final String id, final String name) {
        return chart(id, new YAxis().withType(AxisType.VALUE).withMin("1").withMax("5"),
                new LineSeries().withName(name).withConnectNulls(false)
                        .withEncode(new Encode().withX("day").withY("average")));
    }

    private Chart barChart(final String id, final String name) {
        return chart(id, new YAxis().withType(AxisType.VALUE).withMinInterval(1),
                new BarSeries().withName(name).withEncode(new Encode().withX("tag").withY("count")));
    }

    private Chart chart(final String id, final YAxis yAxis, final AbstractSeries<?> series) {
        Chart chart = uiComponents.create(Chart.class)
                .withXAxis(new XAxis().withType(AxisType.CATEGORY))
                .withYAxis(yAxis)
                .withSeries(series);
        chart.setId(id);
        chart.setWidthFull();
        chart.setHeight("18em");
        return chart;
    }

    private static VerticalLayout titled(final String title, final Chart chart) {
        VerticalLayout box = new VerticalLayout(new H4(title), chart);
        box.setPadding(false);
        box.setWidth("50%");
        return box;
    }

    private void confirmDelete(final MoodCheckIn checkIn) {
        dialogs.createOptionDialog()
                .withText(message("delete.confirm"))
                .withActions(new DialogAction(DialogAction.Type.YES).withHandler(e -> deleteConfirmed(checkIn)),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    /** The user's time zone (browser or profile); Jmix falls back to the server's. */
    private ZoneId zone() {
        return currentAuthentication.getTimeZone().toZoneId();
    }
}
