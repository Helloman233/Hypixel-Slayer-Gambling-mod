package slots;

import java.util.*;
import java.util.regex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class SlayerSlots implements ClientModInitializer {
    record Drop(String name, int tier) {}
    record Held(Component msg, Drop drop, long time) {}

    static final Pattern DROP = Pattern.compile("^\\s*(PRAY RNGESUS|CRAZY RARE|VERY RARE|INSANE|RARE) DROP!\\s+(.+?)\\s*(?:\\(\\+[^)]*Magic Find[^)]*\\))?\\s*$");
    static final int[] COLORS = {0xFF9E9E9E, 0xFF55AAFF, 0xFFC04BFF, 0xFFFF55FF, 0xFFFF4444, 0xFFFFD700};
    static final Map<String, String[]> POOLS = Map.of(
        "Zombies", new String[]{"Foul Flesh", "Pestilence Rune", "Undead Catalyst", "Beheaded Horror", "Revenant Catalyst", "Snake Rune", "Scythe Blade", "Shard of the Shredded", "Warden Heart"},
        "Spiders", new String[]{"Toxic Arrow Poison", "Bite Rune", "Spider Catalyst", "Fly Swatter", "Tarantula Talisman", "Digested Mosquito"},
        "Wolves", new String[]{"Hamster Wheel", "Spirit Rune", "Furball", "Red Claw Egg", "Couture Rune", "Grizzly Bait", "Overflux Capacitor"},
        "Endermen", new String[]{"Twilight Arrow Poison", "Endersnake Rune", "Summoning Eye", "Null Atom", "Transmission Tuner", "Etherwarp Merger", "Judgement Core", "Ender Slayer VII Book"},
        "Blazes", new String[]{"Lavatears Rune", "Wisp's Ice Water", "Bundle of Magma Arrows", "Scorched Power Crystal", "Subzero Inverter", "High Class Archfiend Dice"},
        "Vampires", new String[]{"Coven Seal", "Quantum Bundle", "Bubba Blister", "McGrubber's Burger", "Unfanged Vampire Part"});

    final Random random = new Random();
    final List<Held> held = new ArrayList<>();
    String slayer = "Zombies";
    boolean questActive;
    long spinAt;          // when the pending spin starts, 0 = none
    long start;           // start of the running animation, 0 = idle
    List<Held> showing = List.of();
    List<List<Drop>> reels = new ArrayList<>();
    int[] lastIndex;
    boolean[] stopped;
    int fanfare;

    static final int LANDING = 34;

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((msg, overlay) -> overlay || onChat(msg));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> {
            if (!cmd.equals("slottest")) return true;
            showing = List.of(
                new Held(null, new Drop("Revenant Catalyst", 1), 0),
                new Held(null, new Drop("Snake Rune I", 3), 0),
                new Held(null, new Drop("Scythe Blade", 5), 0));
            begin();
            return false;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("slayerslots", "reels"), this::render);
    }

    /** Returns false to hide the line until the reels reveal it. */
    boolean onChat(Component msg) {
        String s = msg.getString().replaceAll("§.", "").trim();
        for (String key : POOLS.keySet())
            if (s.startsWith("» Slay") && s.contains(key)) slayer = key;
        if (s.startsWith("SLAYER QUEST STARTED")) questActive = true;
        if (s.startsWith("SLAYER QUEST FAILED")) { questActive = false; flush(held); }
        if (s.startsWith("NICE! SLAYER BOSS SLAIN") || s.startsWith("SLAYER QUEST COMPLETE")) {
            questActive = false;
            if (spinAt == 0 && start == 0) spinAt = System.currentTimeMillis() + 2000;
        }
        Matcher m = DROP.matcher(s);
        if (!m.matches() || !(questActive || spinAt != 0)) return true;
        int tier = switch (m.group(1)) {
            case "RARE" -> 1; case "VERY RARE" -> 2; case "CRAZY RARE" -> 3;
            case "INSANE" -> 4; default -> 5;
        };
        String name = m.group(2);
        if (name.startsWith("(") && name.endsWith(")")) name = name.substring(1, name.length() - 1);
        held.add(new Held(msg, new Drop(name, tier), System.currentTimeMillis()));
        return false;
    }

    void tick() {
        long now = System.currentTimeMillis();
        if (spinAt != 0 && now >= spinAt) {
            spinAt = 0;
            showing = new ArrayList<>(held);
            held.clear();
            begin();
        } else if (spinAt == 0) {
            // drops from minibosses etc: never hold them longer than 15s
            List<Held> old = new ArrayList<>(held.stream().filter(h -> now - h.time() > 15000).toList());
            held.removeAll(old);
            flush(old);
        }
    }

    void flush(List<Held> list) {
        var player = Minecraft.getInstance().player;
        for (Held h : list)
            if (player != null && h.msg() != null) player.sendSystemMessage(h.msg());
        if (list == held) held.clear();
    }

    void begin() {
        List<Drop> results = new ArrayList<>(showing.stream().map(Held::drop).limit(5).toList());
        if (results.isEmpty()) results.add(new Drop("No rare drop", 0));
        String[] pool = POOLS.get(slayer);
        reels = new ArrayList<>();
        for (Drop result : results) {
            List<Drop> strip = new ArrayList<>();
            for (int i = 0; i < LANDING + 3; i++) {
                int n = random.nextInt(pool.length);
                strip.add(new Drop(pool[n], 1 + n * 5 / pool.length));
            }
            strip.set(LANDING, result);
            reels.add(strip);
        }
        lastIndex = new int[reels.size()];
        stopped = new boolean[reels.size()];
        fanfare = 0;
        start = System.currentTimeMillis();
    }

    static long duration(int reel) { return 6000 + reel * 1400L; }

    static void sound(SoundEvent e, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume));
    }

    static ItemStack icon(String n) {
        Item item = n.startsWith("No rare") ? Items.BARRIER
            : n.contains("Rune") ? Items.MAGMA_CREAM
            : n.contains("Book") || n.contains("Enchant") ? Items.ENCHANTED_BOOK
            : n.contains("Flesh") ? Items.ROTTEN_FLESH
            : n.contains("Blade") ? Items.DIAMOND_HOE
            : n.contains("Catalyst") || n.contains("Core") ? Items.NETHER_STAR
            : n.contains("Poison") || n.contains("Water") ? Items.EXPERIENCE_BOTTLE
            : n.contains("Eye") ? Items.ENDER_EYE
            : n.contains("Heart") ? Items.HEART_OF_THE_SEA
            : Items.EMERALD;
        return new ItemStack(item);
    }

    void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (start == 0) return;
        var font = Minecraft.getInstance().font;
        long t = System.currentTimeMillis() - start;
        long end = duration(reels.size() - 1);
        if (t > end + 5000) { start = 0; flush(showing); return; }

        int w = 104, gap = 6, rows = 36;
        int width = reels.size() * (w + gap) - gap;
        float scale = Math.min(1f, (g.guiWidth() - 10f) / width);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int best = reels.stream().mapToInt(r -> r.get(LANDING).tier()).max().orElse(0);
        boolean done = t >= end;

        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x90000000);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);

        int rainbow = 0xFF000000 | java.awt.Color.HSBtoRGB(t / 900f, 0.8f, 1f);
        g.centeredText(font, done ? (best >= 3 ? "★ JACKPOT ★" : best > 0 ? "YOU GOT:" : "NEXT ONE...") : "SLAYER SLOTS", 0, -78, rainbow);

        for (int i = 0; i < reels.size(); i++) {
            float p = Math.min(1f, t / (float) duration(i));
            float pos = LANDING * (1 - (float) Math.pow(1 - p, 3.5));
            int index = Math.round(pos);
            if (index != lastIndex[i] && p < 1) {
                lastIndex[i] = index;
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8f + p, 0.7f);
            }
            if (p >= 1 && !stopped[i]) {
                stopped[i] = true;
                sound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f + i * 0.2f, 1f);
            }
            int x = -width / 2 + i * (w + gap);
            Drop result = reels.get(i).get(LANDING);
            int border = p >= 1 ? COLORS[result.tier()] : rainbow;
            g.fill(x - 2, -62, x + w + 2, 62, border);
            g.fill(x, -60, x + w, 60, 0xFF14141C);
            g.enableScissor(x, -60, x + w, 60);
            for (int k = (int) pos - 2; k <= (int) pos + 3; k++) {
                if (k < 0 || k >= reels.get(i).size()) continue;
                Drop d = reels.get(i).get(k);
                int y = Math.round((pos - k) * rows);
                g.pose().pushMatrix();
                g.pose().translate(x + w / 2f - 12, y - 16);
                g.pose().scale(1.5f, 1.5f);
                g.item(icon(d.name()), 0, 0);
                g.pose().popMatrix();
                String label = font.width(d.name()) > w - 4 ? font.plainSubstrByWidth(d.name(), w - 10) + ".." : d.name();
                g.centeredText(font, label, x + w / 2, y + 9, COLORS[d.tier()]);
            }
            g.disableScissor();
            g.fill(x - 4, -1, x + 2, 1, 0xFFFFFFFF);
            g.fill(x + w - 2, -1, x + w + 4, 1, 0xFFFFFFFF);
        }

        if (done) {
            long since = t - end;
            // rising arpeggio, longer for better drops
            float[] notes = {0.7f, 0.9f, 1.05f, 1.4f, 1.6f, 1.8f, 2.0f};
            int count = best == 0 ? 0 : Math.min(notes.length, 2 + best);
            if (fanfare < count && since > fanfare * 110L) {
                sound(SoundEvents.NOTE_BLOCK_PLING.value(), notes[fanfare], 1f);
                if (++fanfare == count) sound(best >= 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1f, 1f);
            }
            for (int i = 0; i < reels.size(); i++) {
                Drop d = reels.get(i).get(LANDING);
                g.centeredText(font, d.name(), 0, 70 + i * 11, COLORS[d.tier()]);
            }
        }
        g.pose().popMatrix();

        if (done && best > 0) {
            float s = (t - end) / 1000f;
            Random r = new Random(7);
            for (int i = 0; i < 40 * best; i++) {
                double angle = r.nextDouble() * Math.PI * 2, speed = 60 + r.nextDouble() * 220;
                int x = (int) (cx + Math.cos(angle) * speed * s);
                int y = (int) (cy + Math.sin(angle) * speed * s + 90 * s * s);
                g.fill(x, y, x + 3, y + 3, COLORS[1 + r.nextInt(5)]);
            }
            int flash = (int) (Math.max(0, 1 - s * 3) * 150);
            if (flash > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (flash << 24) | 0xFFFFFF);
        }
    }
}
