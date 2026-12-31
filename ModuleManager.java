package com.example.client;

import java.util.ArrayList;
import java.util.List;

public class ModuleManager {
    public static final List<Module> MODULES = new ArrayList<>();
    /** HUD-модули отдельно, чтобы не фильтровать весь список каждый кадр. */
    public static final List<Module> HUD_MODULES = new ArrayList<>();

    private static Cosmetics cosmetics;
    private static Trajectories trajectories;
    private static HitParticles hitParticles;
    private static DamageIndicators damageIndicators;

    public static void init() {
        MODULES.clear();
        HUD_MODULES.clear();
        // Visuals
        MODULES.add(new JumpCircles());
        MODULES.add(new Trails());
        MODULES.add(new TargetESP());
        MODULES.add(new ViewModel());
        trajectories = new Trajectories();
        MODULES.add(trajectories);
        cosmetics = new Cosmetics();
        MODULES.add(cosmetics);
        Waypoints waypoints = new Waypoints();
        waypoints.register();
        MODULES.add(waypoints);
        hitParticles = new HitParticles();
        hitParticles.register();
        MODULES.add(hitParticles);
        damageIndicators = new DamageIndicators();
        damageIndicators.register();
        MODULES.add(damageIndicators);
        Ambience ambience = new Ambience();
        ambience.register();
        MODULES.add(ambience);
        // Utilities
        Friends friends = new Friends();
        friends.register(waypoints);
        MODULES.add(friends);
        // HUD
        MODULES.add(new InterfaceModule());
        MODULES.add(new WatermarkHUD());
        MODULES.add(new TargetHUD());
        MODULES.add(new CoordsHUD());
        MODULES.add(new ActiveModulesHUD());
        MODULES.add(new HotkeysHUD());

        for (Module m : MODULES) {
            if (m.getCategory() == Module.Category.HUD) HUD_MODULES.add(m);
        }
    }

    public static Cosmetics cosmetics() {
        return cosmetics;
    }

    public static Trajectories trajectories() {
        return trajectories;
    }

    public static HitParticles hitParticles() {
        return hitParticles;
    }

    public static DamageIndicators damageIndicators() {
        return damageIndicators;
    }

    public static void onTick() {
        for (int i = 0, n = MODULES.size(); i < n; i++) {
            Module m = MODULES.get(i);
            if (m.isEnabled()) m.onTick();
        }
    }
}
