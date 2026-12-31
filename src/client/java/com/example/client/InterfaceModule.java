package com.example.client;

/** Настройки стекла; значения сохраняет ConfigManager вместе с остальными настройками модулей. */
public class InterfaceModule extends Module {

    private static InterfaceModule instance;

    private final SliderSetting blur = add(new SliderSetting("Blur Strength", 0, 20, 10));
    private final SliderSetting opacity = add(new SliderSetting("Glass Opacity", 0.1f, 1.0f, 0.55f));
    private final SliderSetting glow = add(new SliderSetting("Border Glow", 0, 1, 0.6f));
    private final SliderSetting radius = add(new SliderSetting("Corner Radius", 2, 12, 8));

    public InterfaceModule() {
        super("Interface", Category.HUD);
        instance = this;
    }

    public static float blur() { return instance == null ? 10 : instance.blur.get(); }
    public static float opacity() { return instance == null ? 0.55f : instance.opacity.get(); }
    public static float glow() { return instance == null ? 0.6f : instance.glow.get(); }
    public static int radius() { return instance == null ? 8 : Math.round(instance.radius.get()); }
}
