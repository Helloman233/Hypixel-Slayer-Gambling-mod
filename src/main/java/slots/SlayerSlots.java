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
    final List<Held> showing = new ArrayList<>();
    final List<List<Drop>> reels = new ArrayList<>();
    String slayer = "Zombies";
    boolean questActive = true;
    boolean resolved;
    long start;           // start of the running animation, 0 = idle
    int baitReel = -1;    // reel that teases this spin, -1 = none
    int[] lastIndex;
    boolean[] stopped;
    int fanfare;

    static final int LANDING = 40, REELS = 3, ROW = 60, W = 120, GAP = 8;
    static final long COLLECT = 2500, HOLD = 900, BACK = 700;
    static final Drop NOTHING = new Drop("Nothing", 0);

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((msg, overlay) -> overlay || onChat(msg));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> {
            boolean bait = cmd.equals("slotbait");
            if (!bait && !cmd.equals("slottest")) return true;
            if (start != 0) return false;
            begin();
            showing.add(new Held(null, new Drop("Revenant Catalyst", 1), 0));
            showing.add(new Held(null, new Drop("Snake Rune I", 3), 0));
            if (bait) baitReel = REELS - 1;
            return false;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("slayerslots", "reels"), this::render);
    }

    /** Returns false to hide the line until the reels reveal it. */
    boolean onChat(Component msg) {
        String s = msg.getString().replaceAll("§.", "").trim();
        for (String key : POOLS.keySet())
            if (s.startsWith("» Slay") && s.contains(key)) { slayer = key; questActive = true; }
        if (s.startsWith("SLAYER QUEST STARTED")) questActive = true;
        if (s.startsWith("SLAYER QUEST FAILED")) { questActive = false; flush(held); }
        if (s.startsWith("NICE! SLAYER BOSS SLAIN") || s.startsWith("SLAYER QUEST COMPLETE")) {
            questActive = false;
            if (start == 0) begin();
        }
        Matcher m = DROP.matcher(s);
        boolean collecting = start != 0 && !resolved;
        if (!m.matches() || !(questActive || collecting)) return true;
        int tier = switch (m.group(1)) {
            case "RARE" -> 1; case "VERY RARE" -> 2; case "CRAZY RARE" -> 3;
            case "INSANE" -> 4; default -> 5;
        };
        String name = m.group(2);
        if (name.startsWith("(") && name.endsWith(")")) name = name.substring(1, name.length() - 1);
        Held h = new Held(msg, new Drop(name, tier), System.currentTimeMillis());
        (collecting ? showing : held).add(h);
        return false;
    }

    void tick() {
        long now = System.currentTimeMillis();
        if (start != 0) {
            if (!resolved && now - start >= COLLECT) resolve();
        } else {
            // drops that were not from a boss: never hide them longer than 15s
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

    /** Opens the reels right away; the real results are filled in while they are still spinning. */
    void begin() {
        showing.clear();
        showing.addAll(held);
        held.clear();
        String[] pool = POOLS.get(slayer);
        reels.clear();
        for (int r = 0; r < REELS; r++) {
            List<Drop> strip = new ArrayList<>();
            for (int i = 0; i < LANDING + 4; i++) {
                int n = random.nextInt(pool.length);
                strip.add(new Drop(pool[n], 1 + n * 5 / pool.length));
            }
            // the item a baiting reel rests on before rolling back
            strip.set(LANDING + 1, new Drop(pool[pool.length - 1 - random.nextInt(2)], 5));
            reels.add(strip);
        }
        baitReel = random.nextFloat() < 0.3f ? REELS - 1 : -1;
        lastIndex = new int[REELS];
        stopped = new boolean[REELS];
        resolved = false;
        fanfare = 0;
        start = System.currentTimeMillis();
    }

    void resolve() {
        resolved = true;
        for (int r = 0; r < REELS; r++)
            reels.get(r).set(LANDING, r < showing.size() ? showing.get(r).drop() : NOTHING);
    }

    static long duration(int reel) { return 7000 + reel * 1500L; }

    long settleTime(int reel) { return duration(reel) + (reel == baitReel ? HOLD + BACK : 0); }

    float position(int reel, long t) {
        boolean bait = reel == baitReel;
        float target = bait ? LANDING + 1 : LANDING;
        float p = Math.min(1f, t / (float) duration(reel));
        float pos = target * (1 - (float) Math.pow(1 - p, 3));
        long after = t - duration(reel) - HOLD;
        if (bait && after > 0) {
            float q = Math.min(1f, after / (float) BACK);
            pos = target - q * q * (3 - 2 * q);
        }
        return pos;
    }

    static void sound(SoundEvent e, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume));
    }

    static ItemStack icon(String n) {
        Item item = n.equals("Nothing") ? Items.BARRIER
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
        if (!resolved && System.currentTimeMillis() - start >= COLLECT) resolve();
        var font = Minecraft.getInstance().font;
        long t = System.currentTimeMillis() - start;
        long end = settleTime(REELS - 1);
        if (t > end + 4500) { start = 0; flush(showing); showing.clear(); return; }

        boolean done = t >= end;
        int width = REELS * (W + GAP) - GAP;
        int half = ROW * 3 / 2;
        float scale = Math.min(g.guiWidth() * 0.96f / width, g.guiHeight() * 0.94f / (half * 2 + 60));
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int best = done ? reels.stream().mapToInt(r -> r.get(LANDING).tier()).max().orElse(0) : 0;

        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xE0000000);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.centeredText(font, done ? (best > 0 ? "YOU GOT" : "NO RARE DROP") : "SLAYER SLOTS", 0, -half - 18, 0xFFFFFFFF);

        for (int i = 0; i < REELS; i++) {
            float pos = position(i, t);
            int index = Math.round(pos);
            boolean settled = t >= settleTime(i);
            if (index != lastIndex[i] && !settled) {
                lastIndex[i] = index;
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8f + Math.min(1f, t / (float) duration(i)), 0.7f);
            }
            if (settled && !stopped[i]) {
                stopped[i] = true;
                sound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f + i * 0.2f, 1f);
            }
            int x = -width / 2 + i * (W + GAP);
            int border = settled ? COLORS[reels.get(i).get(LANDING).tier()] : 0xFF555566;
            g.fill(x - 3, -half - 3, x + W + 3, half + 3, border);
            g.fill(x, -half, x + W, half, 0xFF14141C);
            g.enableScissor(x, -half, x + W, half);
            for (int k = (int) pos - 2; k <= (int) pos + 3; k++) {
                if (k < 0 || k >= reels.get(i).size()) continue;
                // once a reel stops, only what you actually got stays visible
                if (settled && k != LANDING) continue;
                Drop d = reels.get(i).get(k);
                g.pose().pushMatrix();
                g.pose().translate(x + W / 2f, (pos - k) * ROW);   // float position = smooth scrolling
                g.pose().pushMatrix();
                g.pose().translate(-20, -26);
                g.pose().scale(2.5f, 2.5f);
                g.item(icon(d.name()), 0, 0);
                g.pose().popMatrix();
                String label = font.width(d.name()) > W - 4 ? font.plainSubstrByWidth(d.name(), W - 10) + ".." : d.name();
                g.centeredText(font, label, 0, 17, COLORS[d.tier()]);
                g.pose().popMatrix();
            }
            g.disableScissor();
            g.fill(x - 6, -1, x + 4, 1, 0xFFFFFFFF);
            g.fill(x + W - 4, -1, x + W + 6, 1, 0xFFFFFFFF);
        }

        if (done) {
            long since = t - end;
            float[] notes = {0.7f, 0.9f, 1.05f, 1.4f, 1.6f, 1.8f, 2.0f};
            int count = best == 0 ? 0 : Math.min(notes.length, 2 + best);
            if (fanfare < count && since > fanfare * 110L) {
                sound(SoundEvents.NOTE_BLOCK_PLING.value(), notes[fanfare], 1f);
                if (++fanfare == count) sound(best >= 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1f, 1f);
            }
            // more than three drops: list the rest underneath
            for (int i = REELS; i < showing.size(); i++) {
                Drop d = showing.get(i).drop();
                g.centeredText(font, "+ " + d.name(), 0, half + 8 + (i - REELS) * 10, COLORS[d.tier()]);
            }
        }
        g.pose().popMatrix();

        if (done && best > 0) {
            float s = (t - end) / 1000f;
            Random r = new Random(7);
            for (int i = 0; i < 50 * best; i++) {
                double angle = r.nextDouble() * Math.PI * 2, speed = 80 + r.nextDouble() * 300;
                g.pose().pushMatrix();
                g.pose().translate((float) (cx + Math.cos(angle) * speed * s), (float) (cy + Math.sin(angle) * speed * s + 90 * s * s));
                g.fill(0, 0, 4, 4, COLORS[1 + r.nextInt(5)]);
                g.pose().popMatrix();
            }
        }
    }
}
