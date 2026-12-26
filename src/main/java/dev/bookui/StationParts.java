package dev.bookui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The drawings of the workstation grids ([anvil], [enchant], [furnace]...): arrows, flames, bubbles, enchantment rows.
 * Nothing is drawn here: every part is a list of rectangles copied from the game's own screens (gui/container/*) and
 * their sprites. The editor's copy is BL.stationPart (engine.js): same names, same numbers.
 */
final class StationParts {
    static final Set<String> TAGS = Set.of("anvil", "enchant", "stonecutter", "smithing", "grindstone", "furnace", "brewing", "crafter", "hopper");

    /** w x h px copied from (sx, sy) of a texture to (dx, dy). */
    record Blit(String tex, int sx, int sy, int w, int h, int dx, int dy) {
    }

    /** Even sizes, 16 px tall or more: size S draws them at half height. ticks = duration of each frame. */
    record Part(int w, int h, List<List<Blit>> frames, int ticks) {
        Part(int w, int h, Blit... blits) {
            this(w, h, List.of(List.of(blits)), 1);
        }
    }

    private static final String G = "gui/container/", S = "gui/sprites/container/";
    private static final int[] BUBBLES = {0, 6, 11, 16, 20, 24, 29};

    private StationParts() {
    }

    private static Blit b(String tex, int sx, int sy, int w, int h, int dx, int dy) {
        return new Blit(tex, sx, sy, w, h, dx, dy);
    }

    /** "arrow:50", "flame:a" (animated), "row:on:90"... or null. */
    static Part of(String name) {
        String[] p = name.split(":");
        boolean anim = p.length > 1 && p[p.length - 1].equals("a");
        List<List<Blit>> frames = new ArrayList<>();
        switch (p[0]) {
            case "plus":
                return new Part(16, 16, b(G + "anvil", 53, 49, 13, 13, 1, 1));
            case "error":
                return new Part(28, 22, b(S + "anvil/error", 0, 0, 28, 21, 0, 0));
            case "anvil":
                return new Part(30, 30, b(G + "anvil", 17, 7, 30, 30, 0, 0));
            case "smithing":
                return new Part(30, 32, b(G + "smithing", 7, 7, 30, 31, 0, 0));
            case "frame":        // the two slots are 18 px apart here, 21 in the game
                return new Part(54, 54, b(G + "grindstone", 30, 15, 54, 21, 0, 0), b(G + "grindstone", 30, 39, 54, 32, 0, 21));
            case "off":
                return new Part(18, 18, b(S + "crafter/disabled_slot", 0, 0, 18, 18, 0, 0));
            case "redstone":
                return new Part(16, 16, b(S + "crafter/" + (p[1].equals("on") ? "powered" : "unpowered") + "_redstone", 0, 0, 16, 16, 0, 0));
            case "tile":
                return new Part(16, 18, p[1].equals("empty") ? b(G + "stonecutter", 60, 20, 16, 18, 0, 0)
                        : b(S + "stonecutter/recipe" + (p[1].equals("on") ? "_selected" : ""), 0, 0, 16, 18, 0, 0));
            case "lvl":
                return new Part(16, 16, b(S + "enchanting_table/level_" + p[1] + (p[2].equals("on") ? "" : "_disabled"), 0, 0, 16, 16, 0, 0));
            case "field": {
                int w = Integer.parseInt(p[1]);
                return new Part(w, 16, b(S + "anvil/text_field", 0, 0, w - 2, 16, 0, 0), b(S + "anvil/text_field", 108, 0, 2, 16, w - 2, 0));
            }
            case "row": {        // 19 px tall in the game, 18 here: two lines
                int w = Integer.parseInt(p[2]);
                String t = S + "enchanting_table/enchantment_slot" + (p[1].equals("on") ? "" : "_disabled");
                return new Part(w, 18, b(t, 0, 0, w - 2, 17, 0, 0), b(t, 106, 0, 2, 17, w - 2, 0), b(t, 0, 18, w - 2, 1, 0, 17), b(t, 106, 18, 2, 1, w - 2, 17));
            }
            case "arrow":
                for (int i = 0; i < (anim ? 24 : 1); i++) {
                    int w = anim ? (i + 12) % 24 + 1 : ceil(24, p[1]);
                    List<Blit> l = new ArrayList<>(List.of(b(G + "furnace", 79, 34, 24, 16, 0, 0)));
                    if (w > 0) l.add(b(S + "furnace/burn_progress", 0, 0, w, 16, 0, 0));
                    frames.add(l);
                }
                return new Part(24, 16, frames, 3);
            case "flame":
                for (int i = 0; i < (anim ? 14 : 1); i++) {
                    int h = anim ? 14 - i : ceil(14, p[1]);
                    List<Blit> l = new ArrayList<>(List.of(b(G + "furnace", 56, 36, 14, 14, 1, 1)));
                    if (h > 0) l.add(b(S + "furnace/lit_progress", 0, 14 - h, 14, h, 1, 15 - h));
                    frames.add(l);
                }
                return new Part(16, 16, frames, 8);
            case "brew":         // brew:pipes|bare:fuel:progress
                for (int i = 0; i < (anim ? 28 : 1); i++) {
                    int h = anim ? (i + 14) % 28 + 1 : ceil(28, p[3]), up = anim ? BUBBLES[i % 7] : h > 0 ? 29 : 0, fuel = ceil(18, p[2]);
                    List<Blit> l = new ArrayList<>();
                    String t = G + "brewing_stand";
                    if (p[1].equals("pipes")) {
                        // the bottles are 36 and 45 px below the top here, 34 and 41 in the game: the pipes are 2 + 2 px longer
                        l.add(b(t, 34, 16, 44, 18, 18, 0));
                        l.add(b(t, 34, 34, 45, 16, 18, 18));
                        l.add(b(t, 79, 34, 17, 16, 63, 18));
                        l.add(b(t, 79, 48, 17, 2, 63, 34));
                        l.add(b(t, 73, 50, 29, 7, 57, 36));
                        l.add(b(t, 79, 56, 17, 1, 63, 43));
                        l.add(b(t, 79, 56, 17, 1, 63, 44));
                        if (fuel > 0) l.add(b(S + "brewing_stand/fuel_length", 0, 0, fuel, 4, 44, 28));
                    } else l.add(b(t, 62, 16, 14, 27, 46, 0));
                    l.add(b(t, 97, 16, 10, 28, 81, 0));
                    if (up > 0) {
                        int from = Math.max(2, 29 - up);
                        l.add(b(S + "brewing_stand/bubbles", 0, from, 12, 29 - from, 47, from - 2));
                    }
                    if (h > 0) l.add(b(S + "brewing_stand/brew_progress", 0, 0, 9, h, 81, 0));
                    frames.add(l);
                }
                return new Part(104, 46, frames, 3);
            default:
                return null;
        }
    }

    private static int ceil(int full, String pct) {
        return (full * Integer.parseInt(pct) + 99) / 100;
    }
}
