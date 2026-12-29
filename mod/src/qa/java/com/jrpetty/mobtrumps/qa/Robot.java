package com.jrpetty.mobtrumps.qa;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Hands and a camera for the QA script. The script runs on its own thread and
 * reads top to bottom; everything here hops onto the client or server thread
 * and waits, so no step races the frame it is looking at.
 */
final class Robot {

    final Minecraft mc = Minecraft.getInstance();
    private final List<String> report = new ArrayList<>();
    private int shots;
    int failures;

    interface Body {
        void run() throws Exception;
    }

    void log(String line) {
        System.out.println("[QA] " + line);
        report.add(line);
        try {
            Files.write(Path.of("qa-report.txt"), report);
        } catch (IOException ignored) {
            // the console still has it
        }
    }

    /** One independent part of the tour: a failure is recorded and the rest carries on. */
    void section(String name, Body body) {
        log("== " + name);
        try {
            onClient(m -> m.getToasts().clear()); // the last section's news does not belong in this one's pictures
            body.run();
            log("ok    " + name);
        } catch (Throwable t) {
            failures++;
            log("FAIL  " + name + ": " + t);
            for (StackTraceElement e : t.getStackTrace()) {
                if (e.getClassName().startsWith("com.jrpetty")) {
                    log("        at " + e);
                }
            }
            t.printStackTrace();
            try {
                shot("FAILED-" + name.replaceAll("[^a-zA-Z0-9]+", "-"));
            } catch (Throwable ignored) {
                // the camera failing must not hide the real failure
            }
        }
    }

    void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        log("ok    " + what);
    }

    void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    <T> T client(Function<Minecraft, T> work) {
        try {
            return mc.submit(() -> work.apply(mc)).get(60, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("client step failed", e.getCause() == null ? e : e.getCause());
        }
    }

    void onClient(Consumer<Minecraft> work) {
        client(m -> {
            work.accept(m);
            return null;
        });
    }

    <T> T server(Function<ServerPlayer, T> work) {
        var server = mc.getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("no integrated server");
        }
        try {
            return server.submit(() -> work.apply(server.getPlayerList().getPlayers().get(0)))
                    .get(60, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("server step failed", e.getCause() == null ? e : e.getCause());
        }
    }

    void onServer(Consumer<ServerPlayer> work) {
        server(p -> {
            work.accept(p);
            return null;
        });
    }

    boolean waitFor(long timeoutMs, BooleanSupplier ready) {
        long until = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < until) {
            if (client(m -> ready.getAsBoolean())) {
                return true;
            }
            sleep(25);
        }
        return false;
    }

    void awaitScreen(Class<? extends Screen> type) {
        if (!waitFor(20_000, () -> type.isInstance(mc.screen))) {
            throw new AssertionError("expected " + type.getSimpleName() + ", still on "
                    + client(m -> m.screen == null ? "the world" : m.screen.getClass().getSimpleName()));
        }
    }

    /** Photograph the last frame drawn. Numbered, so the files read in tour order. */
    void shot(String name) {
        String file = String.format("%03d-%s.png", ++shots, name);
        onClient(m -> Screenshot.grab(m.gameDirectory, file, m.getMainRenderTarget(), c -> { }));
        log("shot  " + file);
    }

    void shot(String name, long afterMs) {
        sleep(afterMs);
        shot(name);
    }

    /** Put the mouse at a GUI position, so hover states are really hovered. */
    void mouse(double x, double y) {
        onClient(m -> {
            double k = m.getWindow().getGuiScale();
            set(m.mouseHandler, "xpos", x * k);
            set(m.mouseHandler, "ypos", y * k);
        });
    }

    void click(double x, double y) {
        mouse(x, y);
        sleep(60);
        onClient(m -> {
            if (m.screen != null) {
                m.screen.mouseClicked(x, y, 0);
            }
        });
    }

    void key(int code) {
        onClient(m -> {
            if (m.screen != null) {
                m.screen.keyPressed(code, 0, 0);
            }
        });
    }

    void open(Function<Minecraft, Screen> screen) {
        onClient(m -> m.setScreen(screen.apply(m)));
    }

    void guiScale(int scale) {
        onClient(m -> {
            m.options.guiScale().set(scale);
            m.resizeDisplay();
        });
        sleep(250);
    }

    static Object get(Object from, String field) {
        try {
            Field f = find(from.getClass(), field);
            f.setAccessible(true);
            return f.get(from);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void set(MouseHandler on, String field, double value) {
        try {
            Field f = find(MouseHandler.class, field);
            f.setAccessible(true);
            f.setDouble(on, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field find(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // look in the superclass
            }
        }
        throw new NoSuchFieldException(type + "." + name);
    }
}
