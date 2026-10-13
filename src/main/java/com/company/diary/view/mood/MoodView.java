package com.company.diary.view.mood;

import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.doc.MoodDoc;
import com.company.diary.entry.EntryService;
import com.company.diary.mood.MoodService;
import com.company.diary.mood.MoodStats;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.common.HiddenDiaryPanel;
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
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Mood over the last 30 or 90 days of the opened diary: daily average, tags of low and high days, check-ins.
 */
@Route(value = "mood", layout = MainView.class)
@ViewController(id = "Mood")
@ViewDescriptor(path = "mood-view.xml")
public class MoodView extends StandardView {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM");
    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    @ViewComponent
    private VerticalLayout content;

    @Autowired
    private MoodService moodService;
    @Autowired
    private MoodDialogs moodDialogs;
    @Autowired
    private DiaryCache cache;
    @Autowired
    private EntryService entryService;
    @Autowired
    private VaultService vaultService;
    @Autowired
    private ObjectProvider<HiddenDiaryPanel> hiddenPanels;
    @Autowired
    private UiComponents uiComponents;
    @Autowired
    private Messages messages;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private CurrentAuthentication currentAuthentication;

    private final RadioButtonGroup<Integer> periodField = new RadioButtonGroup<>();
    private final Grid<MoodDoc> grid = new Grid<>();
    private final Span emptyHint = new Span();
    private final VerticalLayout chartsBox = new VerticalLayout();
    private Chart dailyChart;
    private Chart lowTagsChart;
    private Chart highTagsChart;
    private List<MapDataItem> dailyItems = List.of();
    private List<MoodDoc> checkIns = List.of();

    @Subscribe
    public void onInit(final InitEvent event) {
        periodField.setId("periodField");
        periodField.setItems(30, 90);
        periodField.setItemLabelGenerator(days -> message("period." + days));
        periodField.setValue(30);
        periodField.addValueChangeListener(e -> refresh());
        emptyHint.setId("emptyHint");
        emptyHint.setText(message("empty"));
        dailyChart = lineChart("dailyChart", message("chart.average"));
        lowTagsChart = barChart("lowTagsChart", message("chart.count"));
        highTagsChart = barChart("highTagsChart", message("chart.count"));
        chartsBox.setPadding(false);
        chartsBox.addClassName("diary-sensitive");
        chartsBox.add(new H4(message("chart.daily")), dailyChart);
        HorizontalLayout tags = new HorizontalLayout(
                titled(message("chart.lowDays"), lowTagsChart), titled(message("chart.highDays"), highTagsChart));
        tags.setWidthFull();
        chartsBox.add(tags);

        grid.setId("checkInsGrid");
        grid.addClassName("diary-sensitive");
        grid.setAllRowsVisible(true);
        grid.addColumn(c -> c.getAt().atZoneSameInstant(zone()).format(AT)).setHeader(message("col.at"))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(MoodDoc::getScore).setHeader(message("col.score")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(c -> c.getTags().stream().map(moodService::tagName).collect(Collectors.joining(", ")))
                .setHeader(message("col.tags"));
        grid.addColumn(c -> c.getNote() == null ? "" : c.getNote()).setHeader(message("col.note")).setFlexGrow(2);
        grid.addColumn(this::entryTitle).setHeader(message("col.entry"));
        grid.addComponentColumn(c -> {
            Button delete = new Button(VaadinIcon.TRASH.create(), e -> confirmDelete(c));
            delete.setId("delete-" + c.getId());
            delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            return delete;
        }).setAutoWidth(true).setFlexGrow(0);
    }

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        render();
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        render();
    }

    List<MapDataItem> dailyItems() {
        return dailyItems;
    }

    List<MoodDoc> checkIns() {
        return checkIns;
    }

    private void render() {
        content.removeAll();
        if (!vaultService.isUnlocked()) {
            checkIns = List.of();
            dailyItems = List.of();
            grid.setItems(List.of()); // nothing decrypted stays in the components
            setData(dailyChart, List.of(), "day", "average");
            setData(lowTagsChart, List.of(), "tag", "count");
            setData(highTagsChart, List.of(), "tag", "count");
            content.add(hiddenPanels.getObject().create(this::render));
            return;
        }
        Button newCheckIn = new Button(message("newCheckIn"), VaadinIcon.PLUS.create(),
                e -> moodDialogs.open(null, this::refresh));
        newCheckIn.setId("newCheckInButton");
        HorizontalLayout toolbar = new HorizontalLayout(periodField, newCheckIn);
        content.add(toolbar, emptyHint, chartsBox, grid);
        refresh();
    }

    private void refresh() {
        if (!vaultService.isUnlocked()) {
            return;
        }
        ZoneId zone = zone();
        LocalDate to = LocalDate.now(zone);
        LocalDate from = to.minusDays(periodField.getValue() - 1L);
        checkIns = moodService.checkIns(from, to, zone);
        MoodStats stats = moodService.stats(checkIns, from, to, zone);
        dailyItems = new ArrayList<>();
        for (MoodStats.DayMood d : stats.days()) {
            dailyItems.add(new MapDataItem().add("day", d.day().format(DAY)).add("average", d.average()));
        }
        setData(dailyChart, dailyItems, "day", "average");
        setData(lowTagsChart, tagItems(stats.lowDayTags()), "tag", "count");
        setData(highTagsChart, tagItems(stats.highDayTags()), "tag", "count");
        grid.setItems(checkIns);
        boolean empty = checkIns.isEmpty();
        emptyHint.setVisible(empty);
        chartsBox.setVisible(!empty);
        grid.setVisible(!empty);
    }

    private String entryTitle(final MoodDoc mood) {
        if (mood.getEntryId() == null) {
            return "";
        }
        return cache.find(mood.getEntryId(), EntryDoc.class).filter(e -> !e.isTrashed())
                .map(entryService::displayTitle).orElse("");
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

    private void confirmDelete(final MoodDoc mood) {
        dialogs.createOptionDialog()
                .withText(message("delete.confirm"))
                .withActions(new DialogAction(DialogAction.Type.YES).withHandler(e -> {
                    moodService.delete(mood.getId());
                    refresh();
                }), new DialogAction(DialogAction.Type.NO))
                .open();
    }

    private ZoneId zone() {
        return currentAuthentication.getTimeZone().toZoneId();
    }

    private String message(final String key) {
        return messages.getMessage(getClass(), key);
    }
}
