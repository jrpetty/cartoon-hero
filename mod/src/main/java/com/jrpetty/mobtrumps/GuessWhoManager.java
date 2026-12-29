package com.jrpetty.mobtrumps;

import com.jrpetty.mobtrumps.game.GuessQuestion;
import com.jrpetty.mobtrumps.game.GuessWhoWager;
import com.jrpetty.mobtrumps.game.MobCard;
import com.jrpetty.mobtrumps.game.MobCards;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Guess Who: one hidden mob, eighty-one faces, and a fixed list of questions.
 *
 * <p>Two ways to play. <b>Against a player</b> is the real game: each of you
 * picks the mob the other has to find, then you take turns asking. <b>Against
 * the house</b> hides a random one, for when nobody else is about.
 *
 * <p><b>The elimination happens here, not on the client.</b> That is the whole
 * design. A question arrives as "template 4, value 7", the server answers it
 * against the mob being hunted, strikes off everything that would have answered
 * the other way, and sends back what is left. The client draws that and nothing
 * else. So a player cannot decline to eliminate a face they would rather keep,
 * cannot miscount in their own favour, and a modified client cannot ask what the
 * mob is — the only reply it ever receives is a yes, a no, and a shorter list.
 *
 * <p>Choosing your opponent's mob is safe now that traits exist. Before them,
 * Skeleton and Zombie, Bogged and Stray, and Cow and Sheep were identical on
 * every stat and category, so a free choice meant everyone picked one of those
 * six and every game ended in a coin flip. All 81 are separable now, and the
 * spread between the easiest and hardest to corner is one question.
 */
public final class GuessWhoManager {

    public static final int PHASE_PICKING = 0;
    public static final int PHASE_WAITING = 1;
    public static final int PHASE_YOUR_TURN = 2;
    public static final int PHASE_THEIR_TURN = 3;
    public static final int PHASE_WON = 4;
    public static final int PHASE_LOST = 5;
    /** No board yet — the player is naming their wager. */
    public static final int PHASE_STAKE = 6;


    private record Asked(int template, int value, boolean answer) {
    }

    /** One player's hunt: the mob they are looking for and what is still standing. */
    private static final class Board {
        MobCard secret;
        final List<MobCard> alive = new ArrayList<>(MobCards.ALL);
        final List<Asked> log = new ArrayList<>();
    }

    /**
     * A game. Solo has one side; a match has two, each hunting the mob the other
     * chose, taking turns.
     */
    private static final class Game {
        final UUID a;
        final UUID b;              // null for a solo board
        final Board boardA = new Board();
        final Board boardB = new Board();
        UUID turn;
        UUID winner;
        boolean done;
        final long startedMs = System.currentTimeMillis();
        /** Fragments staked on this board, or 0 for an unstaked practice game. */
        int wager;
        /** Practice for a player with no fragments: experience, and no awards. */
        boolean free;

        Game(UUID a, UUID b) {
            this.a = a;
            this.b = b;
        }

        boolean solo() {
            return b == null;
        }

        Board boardFor(UUID id) {
            return id.equals(a) ? boardA : boardB;
        }

        UUID other(UUID id) {
            return id.equals(a) ? b : a;
        }

        /** Both sides have chosen what the other must find. */
        boolean ready() {
            return boardA.secret != null && boardB.secret != null;
        }
    }

    private static final Map<UUID, Game> GAMES = new ConcurrentHashMap<>();
    /** What each player last typed into the wager box, remembered between rounds. */
    private static final Map<UUID, Integer> STAKE_CHOICE = new ConcurrentHashMap<>();

    private GuessWhoManager() {
    }

    // --- starting -----------------------------------------------------------

    /** Solo: the house hides one and you hunt it. */
    /** Open the table. No board is dealt until a wager is named. */
    public static void openSolo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new GuessWhoMenuPayload());
        send(player);
    }

    /** What this player has in the wager box. */
    public static int stakeOf(ServerPlayer player) {
        int want = STAKE_CHOICE.getOrDefault(player.getUUID(), GuessWhoWager.MIN_STAKE);
        return GuessWhoWager.clampStake(want);
    }

    /** Type a number into the box. Refused mid-game so a live wager cannot move. */
    private static void setStake(ServerPlayer player, int stake) {
        if (inGame(player)) {
            return;
        }
        STAKE_CHOICE.put(player.getUUID(), GuessWhoWager.clampStake(stake));
        send(player);
    }

    /**
     * Take the wager and deal the board.
     *
     * <p>The stake is taken here and nowhere else, so what a player is playing
     * for is fixed at the moment the faces go down — retyping the box mid-game
     * cannot reach back and change what a finished round pays.
     */
    private static void startRound(ServerPlayer player, int stake) {
        if (inGame(player) || !BlockReach.canReach(player)) {
            return;
        }
        int want = GuessWhoWager.clampStake(stake);
        STAKE_CHOICE.put(player.getUUID(), want);
        int held = RecyclerManager.fragments(player);
        // someone without a single wager to their name still gets a game: it is
        // practice, so it pays experience and nothing else
        boolean free = held < GuessWhoWager.MIN_STAKE;
        if (!free && held < want) {
            player.displayClientMessage(err("You have " + held + " fragments — that wager needs "
                    + want + "."), true);
            send(player);
            return;
        }
        if (!free && !RecyclerManager.takeFragments(player, want)) {
            player.displayClientMessage(err("Could not take that wager."), true);
            send(player);
            return;
        }
        Game game = new Game(player.getUUID(), null);
        game.wager = free ? 0 : want;
        game.free = free;
        game.boardA.secret = MobCards.ALL.get(
                ThreadLocalRandom.current().nextInt(MobCards.ALL.size()));
        game.turn = player.getUUID();
        GAMES.put(player.getUUID(), game);
        send(player);
    }

    /** Challenge another player. They pick your mob and you pick theirs. */
    /**
     * Start a match from the dueling table. The seat is the consent — the
     * seated player chose Guess Who when they sat down and the challenger
     * pressed the table's one button — so there is no invitation, no accept
     * step and nothing in chat.
     */
    public static void startFromTable(ServerPlayer seated, ServerPlayer challenger) {
        if (inGame(seated) || inGame(challenger)) {
            return;
        }
        Game game = new Game(seated.getUUID(), challenger.getUUID());
        GAMES.put(seated.getUUID(), game);
        GAMES.put(challenger.getUUID(), game);
        for (ServerPlayer p : new ServerPlayer[]{seated, challenger}) {
            PacketDistributor.sendToPlayer(p, new GuessWhoMenuPayload());
            send(p);
        }
    }

    public static boolean inGame(ServerPlayer player) {
        Game game = GAMES.get(player.getUUID());
        return game != null && !game.done;
    }

    // --- playing --------------------------------------------------------------

    public static void handle(ServerPlayer player, int action, int template, int value,
                              String mobId) {
        switch (action) {
            case GuessWhoActionPayload.NEW_GAME -> {
                // from the result screen this only clears the board; the wager
                // screen is what deals the next one
                if (inGame(player)) {
                    return;
                }
                if (GAMES.containsKey(player.getUUID())) {
                    clearIfDone(player);
                } else {
                    startRound(player, value);
                }
            }
            case GuessWhoActionPayload.SET_STAKE -> setStake(player, value);
            case GuessWhoActionPayload.ASK -> ask(player, template, value);
            case GuessWhoActionPayload.GUESS -> guess(player, mobId);
            case GuessWhoActionPayload.PICK -> pick(player, mobId);
            case GuessWhoActionPayload.LEAVE -> quit(player);
            default -> {
            }
        }
    }

    /**
     * Choose the mob your opponent must find. Any of the 81 — every one of them
     * can be cornered, so there is no hiding place to abuse.
     */
    private static void pick(ServerPlayer player, String mobId) {
        Game game = GAMES.get(player.getUUID());
        if (game == null || game.done || game.solo()) {
            return;
        }
        MobCard chosen = MobCards.byId(mobId);
        UUID them = game.other(player.getUUID());
        if (chosen == null || them == null) {
            return;
        }
        Board theirBoard = game.boardFor(them);
        if (theirBoard.secret != null) {
            return; // already chosen; a pick cannot be changed once made
        }
        theirBoard.secret = chosen;
        player.displayClientMessage(Component.literal(
                        "You hid " + chosen.displayName() + " for them to find.")
                .withStyle(ChatFormatting.GREEN), true);
        if (game.ready()) {
            // the challenger moves first, as in any duel
            game.turn = game.a;
        }
        sendBoth(player, game);
    }

    private static void ask(ServerPlayer player, int templateIndex, int value) {
        Game game = GAMES.get(player.getUUID());
        if (game == null || game.done || !BlockReach.canReach(player)) {
            return;
        }
        if (!game.solo() && (!game.ready() || !player.getUUID().equals(game.turn))) {
            return; // not your turn, or somebody is still choosing
        }
        List<GuessQuestion.Template> all = GuessQuestion.TEMPLATES;
        if (templateIndex < 0 || templateIndex >= all.size()) {
            return;
        }
        Board board = game.boardFor(player.getUUID());
        if (board.secret == null) {
            return;
        }
        GuessQuestion.Template template = all.get(templateIndex);
        int v = template.needsValue() ? template.clamp(value) : 0;
        if (!GuessQuestion.isUseful(board.alive, template, v)) {
            player.displayClientMessage(Component.literal(
                            "Every face left answers that the same way — ask something else.")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        boolean answer = GuessQuestion.ask(template, v, board.secret);
        int before = board.alive.size();
        List<MobCard> left = GuessQuestion.eliminate(board.alive, template, v, answer);
        board.alive.clear();
        board.alive.addAll(left);
        board.log.add(new Asked(templateIndex, v, answer));
        sound(player, answer ? SoundEvents.NOTE_BLOCK_BELL.value()
                : SoundEvents.NOTE_BLOCK_BASS.value(), answer ? 1.4F : 0.8F);
        player.displayClientMessage(Component.literal(
                        (answer ? "YES" : "NO") + " — " + template.text(v)
                                + "  (" + before + " → " + board.alive.size() + " left)")
                .withStyle(answer ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        passTurn(game);
        sendBoth(player, game);
    }

    private static void guess(ServerPlayer player, String mobId) {
        Game game = GAMES.get(player.getUUID());
        if (game == null || game.done || !BlockReach.canReach(player)) {
            return;
        }
        if (!game.solo() && (!game.ready() || !player.getUUID().equals(game.turn))) {
            return;
        }
        Board board = game.boardFor(player.getUUID());
        MobCard named = MobCards.byId(mobId);
        if (named == null || board.secret == null) {
            return;
        }
        if (board.alive.stream().noneMatch(c -> c.id().equals(named.id()))) {
            return; // a face already struck off is a misclick, not a move
        }
        boolean right = named.id().equals(board.secret.id());
        StatsTracker.bump(player, "guesswho_played");
        if (right) {
            game.winner = player.getUUID();
            int asked = board.log.size();
            if (!game.free) {
                StatsTracker.bump(player, "guesswho_wins");
                ServerSync.markAwards(player);
            }
            // the rungs that actually take skill, counted separately so an
            // award can ask for them
            if (asked <= 5 && !game.free) {
                StatsTracker.bump(player, "guesswho_swift");
            }
            if (asked <= 4 && !game.free) {
                StatsTracker.bump(player, "guesswho_sharp");
            }
            if (game.wager >= 10_000 && GuessWhoWager.isProfit(asked)) {
                StatsTracker.bump(player, "guesswho_highroller");
            }
            if (game.wager > 0) {
                int paid = GuessWhoWager.payout(game.wager, asked);
                int profit = paid - game.wager;
                RecyclerManager.giveFragments(player, paid);
                player.displayClientMessage(Component.literal(
                                "Guess Who: " + named.displayName() + ", in " + asked
                                        + " question" + (asked == 1 ? "" : "s") + " — "
                                        + GuessWhoWager.percentFor(asked) + "% back, "
                                        + paid + " fragments ("
                                        + (profit >= 0 ? "+" : "") + profit + ").")
                        .withStyle(profit >= 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW,
                                ChatFormatting.BOLD), true);
            } else if (game.free) {
                player.displayClientMessage(Component.literal(
                                "Guess Who: " + named.displayName() + ", in " + asked
                                        + " question" + (asked == 1 ? "" : "s") + ".")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            } else {
                RecyclerManager.giveFragments(player, reward(asked));
                player.displayClientMessage(Component.literal(
                                "Guess Who: " + named.displayName() + ", in " + asked
                                        + " question" + (asked == 1 ? "" : "s") + " — "
                                        + reward(asked) + " fragments.")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            }
        } else {
            game.winner = game.solo() ? null : game.other(player.getUUID());
            player.displayClientMessage(Component.literal(
                            "Guess Who: not " + named.displayName() + " — it was "
                                    + board.secret.displayName() + "."
                                    + (game.wager > 0
                                            ? " Your " + game.wager + " fragments are gone." : ""))
                    .withStyle(ChatFormatting.RED), true);
        }
        game.done = true;
        // the game is over for everyone in it, right or wrong: both are paid
        GameRewards.payGame(player, game.startedMs, true);
        if (!game.solo()) {
            GameRewards.payGame(playerOf(player, game.other(player.getUUID())), game.startedMs, true);
        }
        sound(player, right ? SoundEvents.PLAYER_LEVELUP : SoundEvents.ITEM_BREAK,
                right ? 1.2F : 0.8F);
        if (!game.solo()) {
            ServerPlayer them = playerOf(player, game.other(player.getUUID()));
            if (them != null) {
                them.displayClientMessage(Component.literal(right
                                ? name(player) + " found your " + board.secret.displayName()
                                        + " in " + board.log.size() + "."
                                : name(player) + " guessed wrong — you win.")
                        .withStyle(right ? ChatFormatting.RED : ChatFormatting.GREEN), true);
                if (!right) {
                    RecyclerManager.giveFragments(them, reward(12));
                }
            }
        }
        sendBoth(player, game);
    }

    /** In a match, asking or naming hands the turn over. */
    private static void passTurn(Game game) {
        if (!game.solo() && game.ready() && game.turn != null) {
            game.turn = game.other(game.turn);
        }
    }

    /**
     * Clear a finished board so the table returns to the wager screen.
     *
     * <p>A completed game used to sit in the map for the rest of the session,
     * which with a wager attached would mean the result screen was the last
     * thing a player ever saw — no way back to the box to name a new bet.
     */
    private static void clearIfDone(ServerPlayer player) {
        Game game = GAMES.get(player.getUUID());
        if (game != null && game.done) {
            GAMES.remove(player.getUUID());
        }
        send(player);
    }

    private static void quit(ServerPlayer player) {
        Game game = GAMES.remove(player.getUUID());
        if (game == null || game.solo()) {
            return;
        }
        UUID them = game.other(player.getUUID());
        GAMES.remove(them);
        if (!game.done) {
            ServerPlayer other = playerOf(player, them);
            if (other != null) {
                other.displayClientMessage(Component.literal(name(player) + " left the game.")
                        .withStyle(ChatFormatting.GRAY), true);
                // the one left at the table is paid if a question was ever asked
                if (!game.boardA.log.isEmpty() || !game.boardB.log.isEmpty()) {
                    GameRewards.payGame(other, game.startedMs, true);
                }
                send(other);
            }
        }
    }

    /**
     * What finding it pays. The floor is log2(81) ≈ 6.34 questions and a careful
     * player needs six or seven, so the top rung is for a genuinely sharp game
     * without making an ordinary one feel like a failure.
     */
    public static int reward(int questions) {
        if (questions <= 5) {
            return 24;
        }
        if (questions <= 7) {
            return 12;
        }
        if (questions <= 10) {
            return 6;
        }
        return 2;
    }

    public static void handleLogout(ServerPlayer player) {
        quit(player);
        GAMES.remove(player.getUUID());
    }

    // --- wire format ------------------------------------------------------------

    private static ServerPlayer playerOf(ServerPlayer near, UUID id) {
        return id == null || near.getServer() == null ? null
                : near.getServer().getPlayerList().getPlayer(id);
    }

    private static void sendBoth(ServerPlayer player, Game game) {
        send(player);
        if (!game.solo()) {
            ServerPlayer them = playerOf(player, game.other(player.getUUID()));
            if (them != null) {
                send(them);
            }
        }
    }

    private static int phaseFor(Game game, UUID who) {
        if (game.done) {
            if (game.solo()) {
                return game.winner != null ? PHASE_WON : PHASE_LOST;
            }
            return who.equals(game.winner) ? PHASE_WON : PHASE_LOST;
        }
        if (!game.solo()) {
            UUID them = game.other(who);
            if (game.boardFor(them).secret == null) {
                return PHASE_PICKING;   // you still owe them a mob
            }
            if (!game.ready()) {
                return PHASE_WAITING;   // you have picked; they have not
            }
            return who.equals(game.turn) ? PHASE_YOUR_TURN : PHASE_THEIR_TURN;
        }
        return PHASE_YOUR_TURN;
    }

    private static void send(ServerPlayer player) {
        Game game = GAMES.get(player.getUUID());
        if (game == null) {
            // No board dealt: the client is on the wager screen and still needs
            // state, or it has nothing to draw. Bailing out here left it holding
            // whatever the last finished game looked like.
            PacketDistributor.sendToPlayer(player, new GuessWhoSyncPayload(
                    PHASE_STAKE, 0, List.of(), List.of(), "",
                    // leading empty field keeps opponentName blank, so the client
                    // does not read a solo table as a match; the wager and the
                    // purse ride in the two numeric slots the client reads back
                    "|" + stakeOf(player) + "|" + RecyclerManager.fragments(player)));
            return;
        }
        UUID me = player.getUUID();
        Board board = game.boardFor(me);
        int phase = phaseFor(game, me);

        List<String> alive = new ArrayList<>();
        // before both have picked there is nothing to hunt yet, so the board
        // shows every face — that is the pool you are choosing from
        for (MobCard card : board.secret == null ? MobCards.ALL : board.alive) {
            alive.add(card.id());
        }
        List<String> log = new ArrayList<>(board.log.size());
        for (Asked asked : board.log) {
            log.add(asked.template() + "|" + asked.value() + "|" + (asked.answer() ? 1 : 0));
        }
        // the hidden mob crosses the wire only once the game is settled
        String secret = game.done && board.secret != null ? board.secret.id() : "";

        String opponent = "|" + game.wager + "|" + RecyclerManager.fragments(player);
        if (!game.solo()) {
            UUID them = game.other(me);
            ServerPlayer other = playerOf(player, them);
            Board theirs = game.boardFor(them);
            opponent = (other == null ? "?" : name(other)) + "|"
                    + (theirs.secret == null ? MobCards.ALL.size() : theirs.alive.size()) + "|"
                    + theirs.log.size();
        }
        PacketDistributor.sendToPlayer(player, new GuessWhoSyncPayload(
                phase, board.log.size(), alive, log, secret, opponent));
    }

    private static void sound(ServerPlayer player, net.minecraft.sounds.SoundEvent event,
                              float pitch) {
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                event, SoundSource.PLAYERS, 0.7F, pitch);
    }

    private static String name(ServerPlayer player) {
        return player.getGameProfile().getName();
    }

    private static Component err(String text) {
        return Component.literal(text).withStyle(ChatFormatting.RED);
    }
}
