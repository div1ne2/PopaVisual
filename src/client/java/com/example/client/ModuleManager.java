package com.example.client;

import java.util.ArrayList;
import java.util.List;

public class ModuleManager {
    public static final List<Module> MODULES = new ArrayList<>();

    public static void init() {
        MODULES.clear();
        // Visuals
        MODULES.add(new JumpCircles());
        MODULES.add(new Trails());
        MODULES.add(new TargetESP());
        MODULES.add(new ViewModel());
        MODULES.add(new Cosmetics());
        Waypoints waypoints = new Waypoints();
        waypoints.register();
        MODULES.add(waypoints);
        // HUD
        MODULES.add(new WatermarkHUD());
        MODULES.add(new TargetHUD());
        MODULES.add(new CoordsHUD());
        MODULES.add(new ActiveModulesHUD());
        MODULES.add(new HotkeysHUD());
    }

    public static void onTick() {
        for (Module m : MODULES) {
            if (m.isEnabled()) m.onTick();
        }
    }
}
