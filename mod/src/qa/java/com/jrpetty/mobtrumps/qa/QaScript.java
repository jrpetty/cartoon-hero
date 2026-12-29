package com.jrpetty.mobtrumps.qa;

import com.jrpetty.mobtrumps.BattleActionPayload;
import com.jrpetty.mobtrumps.BattleSyncPayload;
import com.jrpetty.mobtrumps.BinderStorage;
import com.jrpetty.mobtrumps.BluffActionPayload;
import com.jrpetty.mobtrumps.BluffManager;
import com.jrpetty.mobtrumps.CampaignManager;
import com.jrpetty.mobtrumps.CollectionTracker;
import com.jrpetty.mobtrumps.DraftManager;
import com.jrpetty.mobtrumps.DuelManager;
import com.jrpetty.mobtrumps.DuelTables;
import com.jrpetty.mobtrumps.DuelingTableBlockEntity;
import com.jrpetty.mobtrumps.GuessWhoManager;
import com.jrpetty.mobtrumps.ModAttachments;
import com.jrpetty.mobtrumps.ModBlocks;
import com.jrpetty.mobtrumps.ModItems;
import com.jrpetty.mobtrumps.client.BattleScreen;
import com.jrpetty.mobtrumps.client.BlackjackScreen;
import com.jrpetty.mobtrumps.client.BluffScreen;
import com.jrpetty.mobtrumps.client.CampaignScreen;
import com.jrpetty.mobtrumps.client.ClientBattle;
import com.jrpetty.mobtrumps.client.ClientBlackjack;
import com.jrpetty.mobtrumps.client.ClientBluff;
import com.jrpetty.mobtrumps.client.ClientHooks;
import com.jrpetty.mobtrumps.client.CollectionBookScreen;
import com.jrpetty.mobtrumps.client.DeckBuilderScreen;
import com.jrpetty.mobtrumps.client.DraftScreen;
import com.jrpetty.mobtrumps.client.MobCardScreen;
import com.jrpetty.mobtrumps.client.TableMenuScreen;
import com.jrpetty.mobtrumps.game.BattleItem;
import com.jrpetty.mobtrumps.game.MobCard;
import com.jrpetty.mobtrumps.game.MobCards;
import com.jrpetty.mobtrumps.game.Stat;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** The tour: boots a world, then plays the mod through its own screens. */
final class QaScript implements Runnable {

    private static final int ESC = 256;
    private static final int SPACE = 32;

    private final Robot bot = new Robot();
    private BlockPos table;

    @Override
    public void run() {
        Thread watchdog = new Thread(() -> {
            bot.sleep(20 * 60_000L);
            bot.log("FAIL  the tour ran out of time");
            Runtime.getRuntime().halt(3);
        }, "mobtrumps-qa-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();

        bot.section("world", this::world);
        bot.section("bench", this::bench);
        bot.section("cpu battle", this::cpuBattle);
        bot.section("table show", this::tableShow);
        bot.section("duel", this::duel);
        bot.section("draft", this::draft);
        bot.section("campaign", this::campaign);
        bot.section("side games", this::sideGames);
        bot.section("coming back", this::comingBack);
        bot.section("deck builder", this::deckBuilder);
        bot.section("book", this::book);
        bot.section("card pages", this::cardPages);

        bot.log(bot.failures == 0 ? "TOUR PASSED" : "TOUR FAILED: " + bot.failures + " section(s)");
        bot.sleep(500);
        bot.onClient(m -> m.stop());
    }

    // ---------------------------------------------------------------------

    private void world() {
        bot.onClient(m -> m.createWorldOpenFlows().createFreshLevel("qa",
                new LevelSettings("qa", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                m.screen));
        if (!bot.waitFor(180_000, () -> bot.mc.player != null && bot.mc.level != null
                && bot.mc.getSingleplayerServer() != null)) {
            throw new AssertionError("the world never opened");
        }
        bot.sleep(4000);
        bot.onServer(p -> {
            // a seasoned collection: everything filed, a spread of holo levels
            List<String> all = new ArrayList<>();
            Map<String, Integer> kills = new HashMap<>();
            int i = 0;
            for (MobCard card : MobCards.ALL) {
                all.add(card.id());
                kills.put(card.id(), i++ % 3 == 0 ? card.tier().foilKillThreshold() * 2 : 3);
            }
            p.setData(ModAttachments.COLLECTED.get(), all);
            p.setData(ModAttachments.STORED.get(), all);
            p.setData(ModAttachments.KILLS.get(), kills);
            p.setData(ModAttachments.DECK.get(),
                    List.of("creeper", "iron_golem", "wolf", "blaze", "warden", "dolphin"));
            p.serverLevel().setDayTime(6000);
            table = p.blockPosition().relative(Direction.NORTH, 2);
            p.serverLevel().setBlockAndUpdate(table, ModBlocks.DUELING_TABLE.get().defaultBlockState());
            p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 180f, 35f);
            CollectionTracker.sync(p);
            BinderStorage.sendNow(p);
            CampaignManager.sync(p);
        });
        bot.sleep(1500);
        bot.onClient(m -> m.setScreen(null));
        bot.shot("world-table", 500);
    }

    /** Right-click the table the way a player does. */
    private void useTable() {
        clickTable();
        bot.awaitScreen(TableMenuScreen.class);
    }

    private void clickTable() {
        bot.onClient(m -> m.gameMode.useItemOn(m.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(table), Direction.UP, table, false)));
    }

    private void press(String key) {
        int[] at = bot.client(m -> {
            for (Object b : (List<?>) Robot.get(m.screen, "buttons")) {
                if (key.equals(Robot.get(b, "key"))) {
                    return new int[]{(int) Robot.get(b, "x") + (int) Robot.get(b, "w") / 2,
                            (int) Robot.get(b, "y") + (int) Robot.get(b, "h") / 2};
                }
            }
            return null;
        });
        if (at == null) {
            throw new AssertionError("no button '" + key + "' on the bench");
        }
        bot.click(at[0], at[1]);
    }

    private void bench() {
        useTable();
        bot.shot("bench", 900);
        bot.mouse(100, 100);
        bot.shot("bench-hover", 400);
        bot.mouse(1, 1);
        bot.guiScale(2);
        bot.shot("bench-large", 400);
        bot.guiScale(3);
    }

    private int phase() {
        return bot.client(m -> ClientBattle.phase());
    }

    /** Play whatever is on the battle screen to its end, photographing the moments that matter. */
    private void playOut(String name, boolean pvp) {
        boolean pick = false;
        boolean reveal = false;
        boolean spied = false;
        boolean booms = false;
        boolean tie = false;
        long until = System.currentTimeMillis() + 150_000;
        int lastRound = -1;
        while (System.currentTimeMillis() < until) {
            int phase = phase();
            roundsPlayed = bot.client(m -> ClientBattle.roundsPlayed());
            if (phase == BattleSyncPayload.FINISHED) {
                bot.shot(name + "-result", 900);
                return;
            }
            if (phase == BattleSyncPayload.PLAYER_PICK) {
                int round = bot.client(m -> ClientBattle.round());
                if (!pick) {
                    pick = true;
                    bot.shot(name + "-your-pick", 1700); // once the opening has played
                }
                if (!spied) {
                    spied = true;
                    useItem(BattleItem.SPYGLASS, "Q");
                    bot.shot(name + "-spyglass", 700);
                } else if (!booms) {
                    useItem(BattleItem.TNT, "R");
                }
                int stat = bot.client(m -> {
                    MobCard mine = ClientBattle.myHeld() == null ? null : ClientBattle.myHeld().card();
                    Stat best = mine == null ? Stat.HEALTH : mine.bestStat();
                    return best.ordinal();
                });
                bot.key(49 + stat);
                if (!reveal) {
                    reveal = true;
                    bot.shot(name + "-flip", 260);
                    bot.shot(name + "-reveal", 900);
                } else if (!booms && bot.client(m -> ClientBattle.myArmed()) == BattleItem.TNT) {
                    booms = true;
                    bot.shot(name + "-tnt", 850);
                }
                if (round == lastRound) {
                    bot.sleep(400);
                }
                lastRound = round;
            } else if (phase == BattleSyncPayload.CPU_PICK) {
                // answer their pick with a totem, the way the clock is there to allow
                if (bot.client(m -> ClientBattle.iHave(BattleItem.TOTEM) && ClientBattle.spentOnNext() == null)) {
                    useItem(BattleItem.TOTEM, "E");
                    bot.shot(name + "-totem", 500);
                }
            } else if (phase == BattleSyncPayload.OPPONENT_PICK && pvp) {
                bot.sleep(300);
                if (bot.client(m -> ClientBattle.theyHave(BattleItem.TNT))) {
                    bot.onServer(p -> DuelManager.handleScreenAction(rival(p), BattleActionPayload.ITEM,
                            BattleActionPayload.itemCode(BattleItem.TNT.ordinal(), roundsPlayed)));
                    bot.sleep(300);
                    bot.shot(name + "-they-use-tnt", 300);
                }
                opponentPlays();
            } else if (phase == BattleSyncPayload.RESULT) {
                if (!tie && bot.client(m -> ClientBattle.winner()) == 2) {
                    tie = true;
                    bot.shot(name + "-tie", 1500);
                }
                if (!pvp) {
                    bot.sleep(500);
                    bot.key(SPACE);
                }
            }
            bot.sleep(120);
        }
        throw new AssertionError(name + " never finished; stuck in phase " + phase());
    }

    private int roundsPlayed;

    private static final Map<String, Integer> KEYS = Map.of("Q", 81, "W", 87, "E", 69, "R", 82);

    /** Press an item's key and see that the server took it. */
    private void useItem(BattleItem item, String key) {
        if (!bot.client(m -> ClientBattle.iHave(item))) {
            return;
        }
        bot.key(KEYS.get(key));
        bot.check(bot.waitFor(3000, () -> !ClientBattle.iHave(item)), item.label + " was used by pressing " + key);
    }

    /** What the game just finished left standing on the table. */
    private void tableShow() {
        bot.onClient(m -> m.setScreen(null));
        useTable();
        press("cpu_0");
        bot.awaitScreen(BattleScreen.class);
        bot.sleep(400);
        bot.key(49);
        bot.sleep(500);
        bot.onClient(m -> m.setScreen(null)); // step out from behind the screen without leaving the game
        bot.shot("world-show", 700);
        bot.check(bot.server(p -> p.serverLevel().getBlockEntity(table) instanceof DuelingTableBlockEntity be
                && be.showing() && !be.leftMob().isEmpty() && !be.rightMob().isEmpty()),
                "the round just played is standing on the table");
        // and from where a bystander would watch it
        bot.onServer(p -> p.teleportTo(p.serverLevel(), p.getX() + 1.5, p.getY(), p.getZ() + 1.5, 157f, 12f));
        bot.shot("world-show-bystander", 900);
        // and from right across the table, where left and right have swapped over
        for (float[] look : new float[][]{{337f, 12f}, {157f, 12f}}) {
            bot.onServer(p -> p.teleportTo(p.serverLevel(), 2 * table.getX() + 1 - p.getX(), p.getY(),
                    2 * table.getZ() + 1 - p.getZ(), look[0], look[1]));
            if (look[0] > 180f) {
                bot.shot("world-show-behind", 900);
            }
        }
        bot.onServer(p -> p.teleportTo(p.serverLevel(), p.getX() - 1.5, p.getY(), p.getZ() - 1.5, 180f, 35f));
        bot.sleep(300);
        bot.onClient(m -> m.setScreen(new BattleScreen()));
        bot.sleep(300);
        bot.key(ESC);
        bot.key(ESC);
        bot.sleep(700);
        bot.check(bot.server(p -> !(p.serverLevel().getBlockEntity(table) instanceof DuelingTableBlockEntity be)
                || !be.showing()), "leaving the game clears the table");
        bot.onClient(m -> m.setScreen(null));
    }

    /** Every other game on the bench opens from its own button. */
    private void sideGames() {
        for (String[] game : new String[][]{{"twentyone", "BlackjackScreen"}, {"guesswho", "GuessWhoScreen"},
                {"bluff", "BluffScreen"}, {"memory", "MemoryScreen"}, {"ranked", "RankedScreen"}, {"hall", "HallScreen"}}) {
            useTable();
            bot.sleep(300);
            press(game[0]);
            bot.check(bot.waitFor(8000, () -> bot.mc.screen != null
                    && bot.mc.screen.getClass().getSimpleName().equals(game[1])), game[0] + " opens " + game[1]);
            bot.shot("side-" + game[0], 900);
            freeRound(game[0]);
            for (int i = 0; i < 3 && bot.client(m -> m.screen != null); i++) {
                bot.key(ESC);
                bot.sleep(300);
            }
            bot.onClient(m -> m.setScreen(null));
            bot.sleep(300);
        }
    }

    /** The robot owns no fragments, so the wagering games must each still deal it a practice round. */
    private void freeRound(String game) {
        String button = switch (game) {
            case "twentyone" -> "dealRect";
            case "guesswho" -> "startRect";
            case "bluff" -> "newRect";
            default -> null;
        };
        if (button == null) {
            return;
        }
        clickRect(button);
        BooleanSupplier dealt = switch (game) {
            case "twentyone" -> ClientBlackjack::inHand;
            case "guesswho" -> () -> bot.server(GuessWhoManager::inGame);
            default -> () -> bot.server(BluffManager::isPlaying);
        };
        boolean ok = false;
        for (int i = 0; i < 40 && !ok; i++) {
            bot.sleep(100);
            ok = dealt.getAsBoolean();
        }
        bot.check(ok, game + " deals a free round to somebody with no fragments");
        bot.shot("side-" + game + "-playing", 1200);
    }

    /** A game left half played has to be somewhere the player can get back to. */
    private void comingBack() {
        bot.onServer(p -> p.getInventory().add(new ItemStack(ModItems.CARD_FRAGMENT.get(), 64)));
        // a staked hand of Bluff survives Escape, and the bench knows it
        useTable();
        press("bluff");
        bot.awaitScreen(BluffScreen.class);
        bot.shot("bluff-staking", 500);
        clickRect("newRect");
        bot.check(bot.waitFor(6000, () -> !ClientBluff.idle() && !ClientBluff.over()), "a staked hand of Mob Bluff is dealt");
        bot.check(bot.client(m -> ClientBluff.wagered()) > 0, "the hand knows what was staked on it");
        bot.sleep(2500);
        bot.check(bot.client(m -> ClientBluff.log().stream().noneMatch(line -> line.matches("(?i).*seat \\d.*"))),
                "the log calls the players by name");
        bot.key(ESC);
        bot.sleep(500);
        bot.check(bot.server(BluffManager::isPlaying), "leaving keeps a staked hand on the table");
        useTable();
        press("memory");
        bot.sleep(800);
        bot.check(bot.client(m -> m.screen instanceof TableMenuScreen), "the bench turns a second game away");
        bot.mouse(1, 1);
        bot.shot("bench-still-in-play", 300);
        press("bluff");
        bot.awaitScreen(BluffScreen.class);
        bot.check(bot.waitFor(6000, () -> !ClientBluff.idle() && !ClientBluff.over()), "pressing MOB BLUFF goes back to the hand");
        bot.shot("bluff-resumed", 600);
        bot.onServer(p -> BluffManager.handle(p, BluffActionPayload.FORFEIT, List.of(), 0));
        bot.sleep(400);
        bot.key(ESC);
        bot.sleep(300);

        // Escape asks before it burns a stake
        useTable();
        press("twentyone");
        bot.awaitScreen(BlackjackScreen.class);
        bot.sleep(500);
        clickRect("dealRect");
        bot.check(bot.waitFor(6000, ClientBlackjack::inHand), "a staked hand of Twenty-One is dealt");
        bot.key(ESC);
        bot.shot("twentyone-leaving", 300);
        bot.check(bot.client(m -> m.screen instanceof BlackjackScreen), "one Escape only warns about the stake");
        bot.key(ESC);
        bot.sleep(400);
        bot.check(bot.client(m -> m.screen == null), "a second Escape leaves");

        // a battle whose screen was taken away comes back from the table
        useTable();
        press("cpu_0");
        bot.awaitScreen(BattleScreen.class);
        bot.sleep(400);
        bot.onClient(m -> m.setScreen(null));
        bot.sleep(300);
        clickTable();
        bot.awaitScreen(BattleScreen.class);
        bot.log("ok    the table hands a lost battle back");
        bot.sleep(300);
        bot.key(ESC);
        bot.key(ESC);
        bot.sleep(500);
        bot.onServer(p -> p.getInventory().clearOrCountMatchingItems(
                item -> item.is(ModItems.CARD_FRAGMENT.get()), -1, p.inventoryMenu.getCraftSlots()));
        bot.onClient(m -> m.setScreen(null));
    }

    /** Press a button the screen remembers as an {x, y, w, h} field. */
    private void clickRect(String field) {
        int[] at = bot.client(m -> (int[]) Robot.get(m.screen, field));
        if (at == null) {
            throw new AssertionError("nothing to press at " + field);
        }
        bot.click(at[0] + at[2] / 2.0, at[1] + at[3] / 2.0);
    }

    /** Turn the book to one of its sections by its tab. */
    private void tab(String key) {
        int[] at = bot.client(m -> {
            for (Object chip : (List<?>) Robot.get(m.screen, "tabs")) {
                if (key.equals(Robot.get(chip, "key"))) {
                    return new int[]{(int) Robot.get(chip, "x") + (int) Robot.get(chip, "w") / 2,
                            (int) Robot.get(chip, "y") + 5};
                }
            }
            return null;
        });
        if (at == null) {
            throw new AssertionError("no tab " + key);
        }
        bot.click(at[0], at[1]);
    }

    private void cpuBattle() {
        useTable();
        bot.sleep(500);
        press("cpu_1");
        bot.awaitScreen(BattleScreen.class);
        // a first battle opens on the rules, and any key puts them away
        bot.shot("how-to-play", 900);
        bot.check(bot.client(m -> (boolean) Robot.get(m.screen, "helpOpen")), "the first battle opens on the rules");
        bot.key(SPACE);
        bot.shot("opening", 700);
        bot.check(!bot.client(m -> (boolean) Robot.get(m.screen, "helpOpen")), "a key puts the rules away");
        int xp = bot.server(p -> p.totalExperience);
        playOut("cpu", false);
        bot.check(bot.server(p -> p.totalExperience) > xp, "a finished CPU game paid experience");
        bot.key(ESC);
        bot.sleep(500);
        bot.check(bot.client(m -> m.screen == null), "leaving a finished game returns to the world");
    }

    private FakePlayer rival;

    private FakePlayer rival(ServerPlayer p) {
        if (rival == null) {
            rival = FakePlayerFactory.get(p.serverLevel(),
                    new GameProfile(UUID.nameUUIDFromBytes("qa-rival".getBytes()), "Steve"));
            rival.setPos(p.position());
        }
        return rival;
    }

    private void opponentPlays() {
        bot.onServer(p -> DuelManager.play(rival(p), Stat.values()[(int) (Math.random() * 6)].key()));
    }

    private void duel() {
        bot.onServer(p -> DuelManager.startFromTable(rival(p), p, 3));
        bot.awaitScreen(BattleScreen.class);
        playOut("duel", true);
        bot.key(ESC);
        bot.sleep(500);
    }

    private void draft() {
        bot.onServer(p -> DraftManager.startDirect(p, rival(p)));
        bot.awaitScreen(DraftScreen.class);
        bot.mouse(214, 100);
        bot.shot("draft", 900);
        bot.key(ESC);
        bot.key(ESC);
        bot.sleep(600);
        bot.check(bot.server(p -> !DraftManager.isDrafting(p)), "leaving the draft ends it");
    }

    private void campaign() {
        bot.open(m -> new CampaignScreen());
        bot.shot("campaign", 900);
        bot.key(257);
        bot.awaitScreen(BattleScreen.class);
        playOut("mission", false);
        bot.key(ESC);
        bot.awaitScreen(CampaignScreen.class);
        bot.shot("campaign-after", 900);
        bot.onClient(m -> m.setScreen(null));
    }

    private void deckBuilder() {
        bot.open(m -> new DeckBuilderScreen(null));
        bot.shot("deck-builder", 900);
        bot.mouse(150, 150);
        bot.shot("deck-builder-hover", 500);
        bot.onClient(m -> m.setScreen(null));
    }

    /** A card at full size, at both of the sizes people play at. */
    private void cardPages() {
        for (String id : new String[]{"zombie", "warden", "cow"}) {
            bot.open(m -> new MobCardScreen(MobCards.byId(id), null, id.equals("warden")));
            bot.shot("card-" + id, 1200);
        }
        bot.guiScale(2);
        bot.shot("card-large", 800);
        bot.guiScale(3);
        bot.onClient(m -> m.setScreen(null));
    }

    private void book() {
        bot.onClient(m -> ClientHooks.openCollectionBook());
        bot.awaitScreen(CollectionBookScreen.class);
        bot.shot("book", 1200);
        for (String section : new String[]{"AWARDS", "SETS", "PROFILE", "SETTINGS"}) {
            tab("tab_" + section);
            bot.shot("book-" + section.toLowerCase(java.util.Locale.ROOT), 600);
        }
        tab("tab_CARDS");
        // filing says so on screen, not in chat
        bot.onServer(p -> BinderStorage.depositAll(p));
        bot.shot("book-notice", 1200);
        bot.guiScale(2);
        bot.shot("book-large", 900);
        bot.guiScale(3);
        bot.onClient(m -> m.setScreen(null));
        bot.sleep(300);
        bot.onServer(p -> DuelTables.clearSeatsOf(p.getUUID()));
    }
}
