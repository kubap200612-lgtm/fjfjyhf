package pl.creators.autokit;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Set;

/**
 * Maszyna stanów: /kit -> klata z kolczugi -> zielony barwnik (prawy dolny róg) -> perły + koxy.
 */
public class KitBot {
    private enum Stage { IDLE, WAIT_KIT_MENU, WAIT_CONFIRM, PICK_ITEMS }

    private static final Set<Item> CONFIRM_ITEMS = Set.of(Items.GREEN_DYE, Items.LIME_DYE);
    private static final Set<Item> WANTED_ITEMS = Set.of(Items.ENDER_PEARL, Items.ENCHANTED_GOLDEN_APPLE);

    private final AutoKitConfig cfg;

    private Stage stage = Stage.IDLE;
    private int countdownTicks;
    private int stageTicks;
    private int cooldown;
    private int noScreenTicks;

    // śledzenie aktualnego GUI
    private int seenSyncId = -1;
    private int seenTicks;

    // co kliknęliśmy ostatnio (żeby wykryć, że GUI się zmieniło)
    private int clickedSyncId = -1;
    private int clickedSlot = -1;
    private Item clickedItem = Items.AIR;
    private int pickedCount;

    public KitBot(AutoKitConfig cfg) {
        this.cfg = cfg;
        resetCountdown();
    }

    // ---------------- API dla komend / klawiszy ----------------

    public boolean isEnabled() { return cfg.enabled; }

    public void setEnabled(boolean on) {
        cfg.enabled = on;
        cfg.save();
        stage = Stage.IDLE;
        if (on) countdownTicks = 20; // pierwszy kit od razu po włączeniu (po 1 s)
        msg(on ? "§aAutoKit włączony §7(co " + formatTime(cfg.intervalSeconds) + ")" : "§cAutoKit wyłączony");
    }

    public void setInterval(int seconds) {
        cfg.intervalSeconds = seconds;
        cfg.clamp();
        cfg.save();
        if (stage == Stage.IDLE) countdownTicks = Math.min(countdownTicks, cfg.intervalSeconds * 20);
        msg("§eCzas AutoKit: §f" + formatTime(cfg.intervalSeconds));
    }

    public void addInterval(int deltaSeconds) {
        setInterval(cfg.intervalSeconds + deltaSeconds);
    }

    public void claimNow() {
        if (stage != Stage.IDLE) return;
        countdownTicks = 0;
        if (!cfg.enabled) {
            // jednorazowe odebranie, nawet gdy bot jest wyłączony
            startSequence(MinecraftClient.getInstance());
        }
    }

    public String hudText() {
        if (!cfg.enabled) return null;
        return switch (stage) {
            case IDLE -> "§aAutoKit §f" + formatTime(Math.max(0, (countdownTicks + 19) / 20));
            case WAIT_KIT_MENU -> "§eAutoKit §7otwieram /kit...";
            case WAIT_CONFIRM -> "§eAutoKit §7potwierdzam...";
            case PICK_ITEMS -> "§eAutoKit §7biorę perły i koxy...";
        };
    }

    // ---------------- tick ----------------

    public void tick(MinecraftClient mc) {
        if (mc.player == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            stage = Stage.IDLE;
            return;
        }

        trackScreen(mc);

        if (stage == Stage.IDLE) {
            if (!cfg.enabled) return;
            if (countdownTicks > 0) {
                countdownTicks--;
                return;
            }
            // czekamy aż gracz zamknie czat / ekwipunek / inne GUI
            if (mc.currentScreen != null) return;
            startSequence(mc);
            return;
        }

        stageTicks++;
        if (cooldown > 0) cooldown--;

        if (stageTicks > cfg.timeoutTicks) {
            msg("§cAutoKit: nie udało się odebrać kitu (" + stageName() + ") – spróbuję ponownie później.");
            finish(mc);
            return;
        }

        switch (stage) {
            case WAIT_KIT_MENU -> tickKitMenu(mc);
            case WAIT_CONFIRM -> tickConfirm(mc);
            case PICK_ITEMS -> tickPick(mc);
            default -> { }
        }
    }

    private void startSequence(MinecraftClient mc) {
        if (mc.player == null || mc.getNetworkHandler() == null) return;
        mc.getNetworkHandler().sendChatCommand("kit");
        enterStage(Stage.WAIT_KIT_MENU);
        clickedSyncId = -1;
        clickedSlot = -1;
        pickedCount = 0;
    }

    /** Krok 1: w GUI /kit klikamy "kit gracza" (klata z kolczugi). */
    private void tickKitMenu(MinecraftClient mc) {
        ScreenHandler h = handler(mc);
        if (h == null || !ready()) return;
        Slot slot = findContainerSlot(mc, h, Set.of(Items.CHAINMAIL_CHESTPLATE), false);
        if (slot == null) return; // GUI jeszcze się nie zsynchronizowało
        click(mc, h, slot, SlotActionType.PICKUP);
        enterStage(Stage.WAIT_CONFIRM);
    }

    /** Krok 2: klikamy zielony barwnik w prawym dolnym rogu. */
    private void tickConfirm(MinecraftClient mc) {
        ScreenHandler h = handler(mc);
        if (h == null || !ready() || !guiChanged(h)) return;
        Slot slot = findContainerSlot(mc, h, CONFIRM_ITEMS, true); // najbardziej w prawo-dół
        if (slot == null) return;
        click(mc, h, slot, SlotActionType.PICKUP);
        enterStage(Stage.PICK_ITEMS);
    }

    /** Krok 3: bierzemy tylko perły kresu i koxy (shift-klik), resztę zostawiamy. */
    private void tickPick(MinecraftClient mc) {
        ScreenHandler h = handler(mc);
        if (h == null) {
            // serwer zamknął GUI po potwierdzeniu – kit odebrany
            if (++noScreenTicks > 20) finish(mc);
            return;
        }
        noScreenTicks = 0;
        if (!ready()) return;
        if (pickedCount == 0 && !guiChanged(h)) return;

        Slot slot = findContainerSlot(mc, h, WANTED_ITEMS, false);
        if (slot != null && hasFreeSpace(mc, slot.getStack())) {
            click(mc, h, slot, SlotActionType.QUICK_MOVE);
            pickedCount++;
            return;
        }
        if (slot != null) msg("§cAutoKit: brak miejsca w ekwipunku na perły/koxy.");
        else if (pickedCount > 0) msg("§aAutoKit: odebrano perły i koxy §7(" + pickedCount + " kliknięć)");
        finish(mc);
    }

    // ---------------- pomocnicze ----------------

    private void enterStage(Stage s) {
        stage = s;
        stageTicks = 0;
        noScreenTicks = 0;
        cooldown = cfg.clickDelayTicks;
    }

    private void finish(MinecraftClient mc) {
        if (mc.player != null && mc.currentScreen instanceof HandledScreen<?>) {
            mc.player.closeHandledScreen();
        }
        stage = Stage.IDLE;
        resetCountdown();
    }

    private void resetCountdown() {
        countdownTicks = cfg.intervalSeconds * 20;
    }

    private void trackScreen(MinecraftClient mc) {
        if (mc.currentScreen instanceof HandledScreen<?> hs) {
            int id = hs.getScreenHandler().syncId;
            if (id != seenSyncId) {
                seenSyncId = id;
                seenTicks = 0;
            } else {
                seenTicks++;
            }
        } else {
            seenSyncId = -1;
            seenTicks = 0;
        }
    }

    /** GUI jest otwarte wystarczająco długo i minął odstęp od ostatniego kliknięcia. */
    private boolean ready() {
        return cooldown <= 0 && seenTicks >= cfg.clickDelayTicks;
    }

    /** Czy po kliknięciu pojawiło się nowe GUI (inne okno albo zmieniona zawartość). */
    private boolean guiChanged(ScreenHandler h) {
        if (h.syncId != clickedSyncId) return true;
        if (clickedSlot < 0 || clickedSlot >= h.slots.size()) return true;
        return !h.slots.get(clickedSlot).getStack().isOf(clickedItem);
    }

    private ScreenHandler handler(MinecraftClient mc) {
        if (mc.currentScreen instanceof HandledScreen<?> hs) return hs.getScreenHandler();
        return null;
    }

    /**
     * Szuka slotu w górnej części GUI (nie w ekwipunku gracza).
     * lastMatch = true -> bierze ostatni pasujący slot (prawy dolny róg).
     */
    private Slot findContainerSlot(MinecraftClient mc, ScreenHandler h, Set<Item> items, boolean lastMatch) {
        PlayerInventory inv = mc.player.getInventory();
        Slot found = null;
        for (Slot s : h.slots) {
            if (s.inventory == inv) continue;
            ItemStack st = s.getStack();
            if (st.isEmpty() || !items.contains(st.getItem())) continue;
            found = s;
            if (!lastMatch) return s;
        }
        return found;
    }

    private boolean hasFreeSpace(MinecraftClient mc, ItemStack stack) {
        PlayerInventory inv = mc.player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getStack(i);
            if (s.isEmpty()) return true;
            if (ItemStack.areItemsAndComponentsEqual(s, stack) && s.getCount() < s.getMaxCount()) return true;
        }
        return false;
    }

    private void click(MinecraftClient mc, ScreenHandler h, Slot slot, SlotActionType type) {
        clickedSyncId = h.syncId;
        clickedSlot = slot.id;
        clickedItem = slot.getStack().getItem();
        mc.interactionManager.clickSlot(h.syncId, slot.id, 0, type, mc.player);
        cooldown = cfg.clickDelayTicks;
    }

    private String stageName() {
        return switch (stage) {
            case WAIT_KIT_MENU -> "brak klaty z kolczugi w /kit";
            case WAIT_CONFIRM -> "brak zielonego barwnika";
            case PICK_ITEMS -> "branie przedmiotów";
            default -> "";
        };
    }

    public static String formatTime(int seconds) {
        int m = seconds / 60, s = seconds % 60;
        return m > 0 ? String.format("%d:%02d", m, s) : s + " s";
    }

    public static void msg(String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal("§8[§bAutoKit§8] §r" + text).formatted(Formatting.RESET), false);
        }
    }
}
