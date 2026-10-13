package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.practice.PracticeService;
import com.company.diary.view.mood.MoodDialogs;
import com.vaadin.flow.router.BeforeEnterEvent;
import io.jmix.core.DataManager;
import io.jmix.core.EntityStates;
import io.jmix.core.FetchPlan;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import io.jmix.flowui.Notifications;
import org.springframework.context.event.EventListener;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Route;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.DataContext;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;

@Route(value = "entries/:id", layout = MainView.class)
@ViewController(id = "Entry.detail")
@ViewDescriptor(path = "entry-detail-view.xml")
@EditedEntityContainer("entryDc")
public class EntryDetailView extends StandardDetailView<Entry> implements BlockEditor.Callbacks {

    /** Query parameter of {@code entries/new}: id of the template to start a practice from. */
    public static final String TEMPLATE_PARAM = "template";

    @ViewComponent
    private VerticalLayout blocksBox;
    @ViewComponent
    private Span saveStatus;
    @ViewComponent
    private CollectionContainer<Block> blocksDc;
    @ViewComponent
    private DataContext dataContext;
    @ViewComponent
    private MessageBundle messageBundle;
    @ViewComponent
    private JmixButton addBlockButton;
    @ViewComponent
    private JmixButton addRowButton;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private MoodDialogs moodDialogs;
    @Autowired
    private EntityStates entityStates;
    @Autowired
    private Notifications notifications;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private PracticeService practiceService;
    @Autowired
    private DataManager dataManager;

    private UUID startTemplateId;

    private final List<BlockEditor> editors = new ArrayList<>();
    /** Plaintext of locked blocks as last sealed, by block id. */
    private final Map<UUID, String> sealedText = new HashMap<>();
    /** Locked-block edits not yet sealed (e.g. the vault was closed), by block id. */
    private final Map<UUID, String> pending = new HashMap<>();

    @Subscribe
    public void onInit(final InitEvent event) {
        // autosave reports in saveStatus instead of a toast every few seconds
        setShowSaveNotification(false);
    }

    @Override
    public void beforeEnter(final BeforeEnterEvent event) {
        startTemplateId = event.getLocation().getQueryParameters().getSingleParameter(TEMPLATE_PARAM)
                .map(UUID::fromString).orElse(null);
        super.beforeEnter(event);
    }

    @Subscribe
    public void onInitEntity(final InitEntityEvent<Entry> event) {
        Entry entry = event.getEntity();
        entry.setEntryDate(LocalDate.now());
        entry.setKind(EntryKind.FREE);
        if (startTemplateId != null) {
            PracticeTemplate template = dataManager.load(PracticeTemplate.class).id(startTemplateId)
                    .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                    .one();
            entry.setKind(EntryKind.PRACTICE);
            entry.setTemplate(template);
            entry.setTitle(practiceService.displayName(template));
        }
    }

    @Subscribe
    public void onReady(final ReadyEvent event) {
        if (isPractice()) {
            addBlockButton.setVisible(false);
            addRowButton.setVisible(getEditedEntity().getTemplate().getRowCount() == null);
            ensureCells(practiceRows());
            rebuildEditors();
            return;
        }
        if (blocksDc.getItems().isEmpty()) {
            addBlock();
        } else {
            rebuildEditors();
        }
        Shortcuts.addShortcutListener(blocksBox, this::addBlock, Key.ENTER, KeyModifier.CONTROL)
                .listenOn(blocksBox);
    }

    private boolean isPractice() {
        return getEditedEntity().getKind() == EntryKind.PRACTICE && getEditedEntity().getTemplate() != null;
    }

    /** Active columns plus archived ones that still hold answers in this entry. */
    private List<PracticeColumn> practiceColumns() {
        Set<UUID> answered = blocksDc.getItems().stream()
                .filter(b -> b.getColumn() != null && hasContent(b))
                .map(b -> b.getColumn().getId())
                .collect(Collectors.toSet());
        return getEditedEntity().getTemplate().getColumns().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getArchived()) || answered.contains(c.getId()))
                .sorted(Comparator.comparing(PracticeColumn::getPosition))
                .toList();
    }

    private static boolean hasContent(final Block block) {
        return Boolean.TRUE.equals(block.getContent().getLocked())
                || (block.getContent().getPlain() != null && !block.getContent().getPlain().isBlank());
    }

    /** Template row count, but never fewer rows than this entry already has answers in. */
    private int practiceRows() {
        int answered = blocksDc.getItems().stream()
                .filter(b -> b.getRowIndex() != null && hasContent(b))
                .mapToInt(b -> b.getRowIndex() + 1)
                .max().orElse(0);
        Integer fixed = getEditedEntity().getTemplate().getRowCount();
        if (fixed != null) {
            return Math.max(fixed, answered);
        }
        int existing = blocksDc.getItems().stream().map(Block::getRowIndex).filter(Objects::nonNull)
                .max(Integer::compare).map(i -> i + 1).orElse(1);
        return Math.max(existing, answered);
    }

    private Map<String, Block> cellsByKey() {
        Map<String, Block> cells = new HashMap<>();
        for (Block block : blocksDc.getItems()) {
            if (block.getColumn() != null && block.getRowIndex() != null) {
                cells.put(PracticeGrid.key(block.getRowIndex(), block.getColumn()), block);
            }
        }
        return cells;
    }

    /** Every cell of the table exists as a block, so a row lock always covers the whole row. */
    private void ensureCells(final int rows) {
        Map<String, Block> cells = cellsByKey();
        List<PracticeColumn> columns = practiceColumns();
        for (int row = 0; row < rows; row++) {
            for (PracticeColumn column : columns) {
                if (!cells.containsKey(PracticeGrid.key(row, column))) {
                    Block cell = dataContext.create(Block.class);
                    cell.setEntry(getEditedEntity());
                    cell.setType(BlockType.CELL);
                    cell.setRowIndex(row);
                    cell.setColumn(column);
                    cell.setPosition(row * 1000 + column.getPosition());
                    blocksDc.getMutableItems().add(cell);
                }
            }
        }
    }

    @Subscribe(id = "addRowButton", subject = "clickListener")
    public void onAddRowButtonClick(final ClickEvent<JmixButton> event) {
        ensureCells(practiceRows() + 1);
        saveNow();
        rebuildEditors();
    }

    /** Cells of the row in the columns currently shown; hidden archived cells are left alone. */
    private List<Block> rowCells(final int row) {
        Set<UUID> shown = practiceColumns().stream().map(PracticeColumn::getId).collect(Collectors.toSet());
        return blocksDc.getItems().stream()
                .filter(b -> b.getRowIndex() != null && b.getRowIndex() == row)
                .filter(b -> b.getColumn() != null && shown.contains(b.getColumn().getId()))
                .toList();
    }

    private boolean isRowLocked(final int row) {
        List<Block> cells = rowCells(row);
        return !cells.isEmpty() && cells.stream().allMatch(b -> Boolean.TRUE.equals(b.getContent().getLocked()));
    }

    /**
     * Locks every cell of the row, or unlocks all of them if the whole row is locked. Public for UI tests.
     */
    public void lockRow(final int row) {
        vaultDialogs.ensureUnlocked(() -> {
            boolean lock = !isRowLocked(row);
            for (Block cell : rowCells(row)) {
                boolean locked = Boolean.TRUE.equals(cell.getContent().getLocked());
                if (lock && !locked) {
                    String plain = cell.getContent().getPlain() == null ? "" : cell.getContent().getPlain();
                    vaultService.seal(cell.getContent(), plain, vaultService.blockAad(cell));
                    sealedText.put(cell.getId(), plain);
                } else if (!lock && locked) {
                    unlockText(cell);
                }
            }
            saveNow();
            rebuildEditors();
        });
    }

    private void unlockText(final Block block) {
        UUID id = block.getId();
        String plain = pending.containsKey(id) ? pending.remove(id)
                : sealedText.containsKey(id) ? sealedText.get(id)
                : vaultService.reveal(block.getContent(), vaultService.blockAad(block));
        block.getContent().setLocked(false);
        block.getContent().setCipher(null);
        block.getContent().setNonce(null);
        block.getContent().setPlain(plain);
        sealedText.remove(id);
    }

    /** Saves the entry first (a new one has nothing to link to yet), then opens the check-in dialog. */
    @Subscribe(id = "moodButton", subject = "clickListener")
    public void onMoodButtonClick(final ClickEvent<JmixButton> event) {
        if (entityStates.isNew(getEditedEntity()) || hasUnsavedChanges()) {
            saveNow();
        }
        if (!entityStates.isNew(getEditedEntity())) {
            moodDialogs.open(getEditedEntity(), () -> notifications.create(
                    messageBundle.getMessage("moodSaved")).show());
        }
    }

    @Subscribe(id = "addBlockButton", subject = "clickListener")
    public void onAddBlockButtonClick(final ClickEvent<JmixButton> event) {
        addBlock();
    }

    private void addBlock() {
        Block block = dataContext.create(Block.class);
        block.setEntry(getEditedEntity());
        block.setType(BlockType.PARAGRAPH);
        block.setPosition(blocksDc.getItems().size());
        blocksDc.getMutableItems().add(block);
        rebuildEditors();
    }

    private List<Block> sortedBlocks() {
        return blocksDc.getItems().stream().sorted(Comparator.comparing(Block::getPosition)).toList();
    }

    private void rebuildEditors() {
        blocksBox.removeAll();
        editors.clear();
        if (isPractice()) {
            ensureCells(practiceRows());
            blocksBox.add(new PracticeGrid(practiceColumns(), practiceRows(), cellsByKey(),
                    practiceService::columnTitle, practiceService::columnHint,
                    cell -> createEditor(cell,
                            "cell-" + cell.getRowIndex() + "-" + cell.getColumn().getPosition(), true),
                    this::lockRow, this::isRowLocked));
            return;
        }
        for (Block block : sortedBlocks()) {
            blocksBox.add(createEditor(block, "block-" + block.getPosition(), false));
        }
    }

    private BlockEditor createEditor(final Block block, final String idPrefix, final boolean compact) {
        BlockEditor editor = new BlockEditor(block,
                messageBundle.getMessage("block.hidden"),
                messageBundle.getMessage("block.reveal"),
                messageBundle.getMessage("block.lost"), this, idPrefix, compact);
        String known = pending.containsKey(block.getId()) ? pending.get(block.getId())
                : sealedText.get(block.getId());
        if (known != null && vaultService.isUnlocked()) {
            editor.showRevealed(known);
        }
        editors.add(editor);
        return editor;
    }

    @Override
    public void textChanged(final BlockEditor editor, final String text) {
        Block block = editor.getBlock();
        if (!Boolean.TRUE.equals(block.getContent().getLocked())) {
            block.getContent().setPlain(text);
            saveNow();
            return;
        }
        pending.put(block.getId(), text);
        if (vaultService.isUnlocked()) {
            saveNow();
        } else {
            saveStatus.setText(messageBundle.getMessage("notSavedLocked"));
            vaultDialogs.ensureUnlocked(this::saveNow);
        }
    }

    @Override
    public void toggleLock(final BlockEditor editor) {
        vaultDialogs.ensureUnlocked(() -> {
            Block block = editor.getBlock();
            UUID id = block.getId();
            if (Boolean.TRUE.equals(block.getContent().getLocked())) {
                unlockText(block);
            } else {
                String plain = editor.getText();
                vaultService.seal(block.getContent(), plain, vaultService.blockAad(block));
                sealedText.put(id, plain);
            }
            saveNow();
            rebuildEditors();
        });
    }

    @Override
    public void reveal(final BlockEditor editor) {
        vaultDialogs.ensureUnlocked(this::revealAll);
    }

    private void revealAll() {
        for (BlockEditor editor : editors) {
            Block block = editor.getBlock();
            if (Boolean.TRUE.equals(block.getContent().getLocked())
                    && !Boolean.TRUE.equals(block.getContent().getLost()) && !editor.isRevealed()) {
                String plain = vaultService.reveal(block.getContent(), vaultService.blockAad(block));
                sealedText.put(block.getId(), plain);
                editor.showRevealed(plain);
            }
        }
    }

    @Override
    public void move(final BlockEditor editor, final int delta) {
        List<Block> sorted = sortedBlocks();
        int from = sorted.indexOf(editor.getBlock());
        int to = from + delta;
        if (to < 0 || to >= sorted.size()) {
            return;
        }
        sorted.get(to).setPosition(from);
        editor.getBlock().setPosition(to);
        saveNow();
        rebuildEditors();
    }

    @Override
    public void remove(final BlockEditor editor) {
        Block block = editor.getBlock();
        boolean empty = !Boolean.TRUE.equals(block.getContent().getLocked()) && editor.getText().isBlank();
        if (empty) {
            removeBlock(editor);
            return;
        }
        dialogs.createOptionDialog()
                .withHeader(messageBundle.getMessage("block.deleteHeader"))
                .withText(messageBundle.getMessage("block.deleteText"))
                .withActions(
                        new DialogAction(DialogAction.Type.YES).withHandler(e -> removeBlock(editor)),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    private void removeBlock(final BlockEditor editor) {
        Block block = editor.getBlock();
        blocksDc.getMutableItems().remove(block);
        dataContext.remove(block);
        List<Block> sorted = sortedBlocks();
        for (int i = 0; i < sorted.size(); i++) {
            sorted.get(i).setPosition(i);
        }
        sealedText.remove(block.getId());
        pending.remove(block.getId());
        saveNow();
        rebuildEditors();
    }

    /**
     * The vault was closed (idle, header button, session end): hide decrypted text again.
     * Pending edits stay in memory and are sealed after the next unlock.
     */
    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        if (event.isLocked()) {
            sealedText.clear();
            rebuildEditors();
        }
    }

    @Override
    public boolean hasUnsavedChanges() {
        return super.hasUnsavedChanges() || !pending.isEmpty();
    }

    @Subscribe
    public void onBeforeSave(final BeforeSaveEvent event) {
        if (pending.isEmpty()) {
            return;
        }
        if (vaultService.isUnlocked()) {
            sealPending();
        } else {
            event.preventSave();
            vaultDialogs.ensureUnlocked(() -> {
                sealPending();
                event.resume();
            });
        }
    }

    private void sealPending() {
        for (Map.Entry<UUID, String> e : new ArrayList<>(pending.entrySet())) {
            Block block = blocksDc.getItem(e.getKey());
            vaultService.seal(block.getContent(), e.getValue(), vaultService.blockAad(block));
            sealedText.put(e.getKey(), e.getValue());
            pending.remove(e.getKey());
        }
    }

    /**
     * Seals pending locked edits and saves the entry. Public for UI tests.
     */
    public void saveNow() {
        try {
            sealPending();
            dataContext.save();
            if (vaultService.isUnlocked()) {
                vaultService.touch();
            }
            saveStatus.setText(messageBundle.getMessage("saved"));
        } catch (VaultLockedException e) {
            saveStatus.setText(messageBundle.getMessage("notSavedLocked"));
        }
    }
}
