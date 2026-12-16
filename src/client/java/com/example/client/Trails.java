package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class Trails extends Module {

    private final ModeSetting mode = add(new ModeSetting("Mode", "Ribbon", "Line", "Sparkles"));
    private final Palette palette = new Palette(0x38E0FF, 0x7B61FF);
    private final SliderSetting size = add(new SliderSetting("Size", 0.3f, 2.0f, 1.0f));
    private final SliderSetting thickness = add(new SliderSetting("Thickness", 0.02f, 0.2f, 0.07f));
    private final SliderSetting duration = add(new SliderSetting("Length", 0.3f, 3.0f, 1.0f));

    private final List<Point> points = new ArrayList<>();
    private Object lastLevel;
    private int counter;

    private record Point(Vec3 pos, long time, int id) {}

    public Trails() {
        super("Trails");
        GlowRender.register(this, this::render);
    }

    private void render(GlowRender g) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return;

        long now = System.currentTimeMillis();
        long life = (long) (duration.get() * 1000);
        Vec3 pos = player.getPosition(GlowRender.partialTick());

        if (lastLevel != mc.level
                || (!points.isEmpty() && points.getLast().pos().distanceToSqr(pos) > 64.0)) {
            points.clear();
            lastLevel = mc.level;
        }
        if (points.isEmpty() || points.getLast().pos().distanceToSqr(pos) > 0.01) {
            points.add(new Point(pos, now, counter++));
        }
        points.removeIf(p -> now - p.time() > life);
        if (points.size() < 2) return;

        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        List<Vec3> visible = new ArrayList<>();
        List<Float> strength = new ArrayList<>();
        List<Integer> ids = new ArrayList<>();
        for (Point p : points) {
            Vec3 local = g.local(p.pos());
            // От первого лица не рисуем хвост вплотную к камере
            if (firstPerson && local.x * local.x + local.z * local.z < 1.0) continue;
            visible.add(local);
            strength.add(Math.max(0.0f, 1.0f - (now - p.time()) / (float) life));
            ids.add(p.id());
        }
        if (visible.size() < 2) return;

        switch (mode.get()) {
            case "Ribbon" -> ribbon(g, visible, strength, ids, player.getBbHeight() * 0.5f * size.get());
            case "Line" -> line(g, visible, strength, ids, player.getBbHeight() * 0.4f);
            default -> sparkles(g, visible, strength, ids);
        }
    }

    private void ribbon(GlowRender g, List<Vec3> path, List<Float> strength, List<Integer> ids, float height) {
        int n = path.size();
        Vec3[] bottom = new Vec3[n];
        Vec3[] top = new Vec3[n];
        float[] widths = new float[n];
        int[] edge = new int[n];
        for (int i = 0; i < n; i++) {
            float s = strength.get(i);
            Vec3 middle = path.get(i).add(0, 0.1 + height * 0.5, 0);
            bottom[i] = middle.add(0, -height * 0.5 * s, 0);
            top[i] = middle.add(0, height * 0.5 * s, 0);
            widths[i] = thickness.get() * 0.25f * s;
            edge[i] = palette.color(ids.get(i) * 0.02f, s * s);
        }
        for (int i = 1; i < n; i++) {
            Vec3 m0 = bottom[i - 1].lerp(top[i - 1], 0.5);
            Vec3 m1 = bottom[i].lerp(top[i], 0.5);
            int c0 = GlowRender.fade(edge[i - 1], 0.55f);
            int c1 = GlowRender.fade(edge[i], 0.55f);
            g.quad(bottom[i - 1], GlowRender.fade(c0, 0.2f), bottom[i], GlowRender.fade(c1, 0.2f), m1, c1, m0, c0);
            g.quad(m0, c0, m1, c1, top[i], GlowRender.fade(c1, 0.2f), top[i - 1], GlowRender.fade(c0, 0.2f));
        }
        g.neon(bottom, widths, edge);
        g.neon(top, widths, edge);
    }

    private void line(GlowRender g, List<Vec3> path, List<Float> strength, List<Integer> ids, float height) {
        int n = path.size();
        Vec3[] line = new Vec3[n];
        float[] widths = new float[n];
        int[] colors = new int[n];
        for (int i = 0; i < n; i++) {
            float s = strength.get(i);
            line[i] = path.get(i).add(0, height, 0);
            widths[i] = thickness.get() * size.get() * s;
            colors[i] = palette.color(ids.get(i) * 0.02f, s);
        }
        g.neon(line, widths, colors);
    }

    private void sparkles(GlowRender g, List<Vec3> path, List<Float> strength, List<Integer> ids) {
        for (int i = 0; i < path.size(); i++) {
            int id = ids.get(i);
            if (id % 2 != 0) continue;
            float s = strength.get(i);
            Vec3 pos = path.get(i).add(
                    Math.sin(id * 12.9898) * 0.28,
                    0.7 + Math.sin(id * 78.233) * 0.55 - (1.0f - s) * 0.3,
                    Math.sin(id * 37.719) * 0.28);
            g.star(pos, thickness.get() * size.get() * 1.8f * (0.3f + 0.7f * s),
                    id + (1.0f - s) * 4.0f, palette.color(id * 0.02f, s));
        }
    }
}
