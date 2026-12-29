package com.example.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** Тиковая баллистика на примитивах: в цикле расчёта объекты не создаются. */
final class TrajectorySimulator implements Shapes.DoubleLineConsumer {

    static final int MAX_TICKS = 300;

    enum Type {
        ARROW(0.05, 0.6, true),
        TRIDENT(0.05, 0.99, true),
        PEARL(0.03, 0.8, false),
        LIGHT(0.03, 0.8, false),   // снежки и яйца
        POTION(0.05, 0.8, false);

        final double gravity, waterDrag;
        final boolean arrowLike;

        Type(double gravity, double waterDrag, boolean arrowLike) {
            this.gravity = gravity;
            this.waterDrag = waterDrag;
            this.arrowLike = arrowLike;
        }
    }

    static final class Path {
        final double[] points = new double[(MAX_TICKS + 1) * 3];
        int count;
        boolean hitBlock, hitEntity;
        /** Нормаль грани в точке удара. */
        int nx, ny, nz;
        double minX, minY, minZ, maxX, maxY, maxZ;
        /** Сколько тиков лететь до последней точки. */
        double ticks;

        private void add(double x, double y, double z) {
            int i = count++ * 3;
            points[i] = x;
            points[i + 1] = y;
            points[i + 2] = z;
        }
    }

    private final List<LivingEntity> targets = new ArrayList<>();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    // текущий отрезок и лучшее пересечение
    private double ax, ay, az, dx, dy, dz;
    private int cellX, cellY, cellZ;
    private double best;
    private int bnx, bny, bnz;

    // результат slab-теста
    private int snx, sny, snz;

    void collectTargets(ClientLevel level) {
        targets.clear();
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof LivingEntity l && l.isAlive() && !l.isSpectator() && l.isPickable()) {
                targets.add(l);
            }
        }
    }

    void simulate(ClientLevel level, Path out, Type type, double x, double y, double z,
                  double vx, double vy, double vz, Entity owner, int age) {
        out.count = 0;
        out.hitBlock = false;
        out.hitEntity = false;
        out.ticks = 0;
        out.add(x, y, z);

        for (int tick = 0; tick < MAX_TICKS; tick++) {
            // порядок как в ванилле 26.x: у брошенных предметов гравитация и drag до шага
            if (type.arrowLike) {
                if (water(level, x, y, z)) {
                    vx *= type.waterDrag;
                    vy *= type.waterDrag;
                    vz *= type.waterDrag;
                }
            } else {
                double drag = water(level, x, y, z) ? type.waterDrag : 0.99;
                vy -= type.gravity;
                vx *= drag;
                vy *= drag;
                vz *= drag;
            }

            ax = x;
            ay = y;
            az = z;
            dx = vx;
            dy = vy;
            dz = vz;
            best = 2.0;
            clipBlocks(level);
            boolean block = best <= 1.0;
            LivingEntity hit = clipEntities(owner, age + tick, tick);

            if (best <= 1.0) {
                out.add(x + vx * best, y + vy * best, z + vz * best);
                out.ticks = tick + best;
                out.nx = bnx;
                out.ny = bny;
                out.nz = bnz;
                if (hit != null) {
                    AABB box = hit.getBoundingBox();
                    out.hitEntity = true;
                    out.minX = box.minX;
                    out.minY = box.minY;
                    out.minZ = box.minZ;
                    out.maxX = box.maxX;
                    out.maxY = box.maxY;
                    out.maxZ = box.maxZ;
                } else {
                    out.hitBlock = block;
                }
                return;
            }

            x += vx;
            y += vy;
            z += vz;
            out.add(x, y, z);
            out.ticks = tick + 1;

            if (type.arrowLike) {
                if (!water(level, x, y, z)) {
                    vx *= 0.99;
                    vy *= 0.99;
                    vz *= 0.99;
                }
                vy -= type.gravity;
            }
            if (y < level.getMinY() - 64 || !level.hasChunk(floor(x) >> 4, floor(z) >> 4)) return;
        }
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    private boolean water(ClientLevel level, double x, double y, double z) {
        pos.set(floor(x), floor(y), floor(z));
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) && y < pos.getY() + fluid.getHeight(level, pos);
    }

    /** Обход ячеек вдоль отрезка (DDA), без ClipContext и Vec3. */
    private void clipBlocks(ClientLevel level) {
        int x = floor(ax), y = floor(ay), z = floor(az);
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double tdx = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dx);
        double tdy = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dy);
        double tdz = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dz);
        double tx = dx == 0 ? Double.POSITIVE_INFINITY : (dx > 0 ? x + 1 - ax : ax - x) * tdx;
        double ty = dy == 0 ? Double.POSITIVE_INFINITY : (dy > 0 ? y + 1 - ay : ay - y) * tdy;
        double tz = dz == 0 ? Double.POSITIVE_INFINITY : (dz > 0 ? z + 1 - az : az - z) * tdz;
        double entry = 0;

        while (entry <= 1.0 && entry <= best) {
            clipCell(level, x, y, z, false);
            clipCell(level, x, y - 1, z, true); // заборы и стены выше одного блока
            if (tx <= ty && tx <= tz) {
                entry = tx;
                tx += tdx;
                x += sx;
            } else if (ty <= tz) {
                entry = ty;
                ty += tdy;
                y += sy;
            } else {
                entry = tz;
                tz += tdz;
                z += sz;
            }
        }
    }

    private void clipCell(ClientLevel level, int x, int y, int z, boolean onlyTall) {
        pos.set(x, y, z);
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        VoxelShape shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty() || onlyTall && shape.max(Direction.Axis.Y) <= 1.0) return;
        cellX = x;
        cellY = y;
        cellZ = z;
        if (shape == Shapes.block()) consume(0, 0, 0, 1, 1, 1);
        else shape.forAllBoxes(this);
    }

    @Override
    public void consume(double x1, double y1, double z1, double x2, double y2, double z2) {
        double t = slab(cellX + x1, cellY + y1, cellZ + z1, cellX + x2, cellY + y2, cellZ + z2);
        if (t < best) {
            best = t;
            bnx = snx;
            bny = sny;
            bnz = snz;
        }
    }

    private LivingEntity clipEntities(Entity owner, int age, int tick) {
        LivingEntity hit = null;
        double margin = Math.max(0.0, Math.min(0.3, (age - 2) / 20.0));
        for (int i = 0, n = targets.size(); i < n; i++) {
            LivingEntity e = targets.get(i);
            // стрелка не задеваем, пока снаряд не отлетел
            if (e == owner && age < 6 && tick < 6) continue;
            AABB b = e.getBoundingBox();
            double t = slab(b.minX - margin, b.minY - margin, b.minZ - margin,
                    b.maxX + margin, b.maxY + margin, b.maxZ + margin);
            if (t < best) {
                best = t;
                bnx = snx;
                bny = sny;
                bnz = snz;
                hit = e;
            }
        }
        return hit;
    }

    /** Доля отрезка до входа в бокс или 2.0, если пересечения нет. */
    private double slab(double x1, double y1, double z1, double x2, double y2, double z2) {
        double enter = -Double.MAX_VALUE, exit = Double.MAX_VALUE;
        int axis = -1;

        if (dx == 0) {
            if (ax < x1 || ax > x2) return 2.0;
        } else {
            double a = (x1 - ax) / dx, b = (x2 - ax) / dx;
            double lo = Math.min(a, b);
            if (lo > enter) {
                enter = lo;
                axis = 0;
            }
            exit = Math.min(exit, Math.max(a, b));
        }
        if (dy == 0) {
            if (ay < y1 || ay > y2) return 2.0;
        } else {
            double a = (y1 - ay) / dy, b = (y2 - ay) / dy;
            double lo = Math.min(a, b);
            if (lo > enter) {
                enter = lo;
                axis = 1;
            }
            exit = Math.min(exit, Math.max(a, b));
        }
        if (dz == 0) {
            if (az < z1 || az > z2) return 2.0;
        } else {
            double a = (z1 - az) / dz, b = (z2 - az) / dz;
            double lo = Math.min(a, b);
            if (lo > enter) {
                enter = lo;
                axis = 2;
            }
            exit = Math.min(exit, Math.max(a, b));
        }
        if (axis < 0 || enter > exit || enter < 0 || enter > 1) return 2.0;
        snx = axis == 0 ? (dx > 0 ? -1 : 1) : 0;
        sny = axis == 1 ? (dy > 0 ? -1 : 1) : 0;
        snz = axis == 2 ? (dz > 0 ? -1 : 1) : 0;
        return enter;
    }
}
