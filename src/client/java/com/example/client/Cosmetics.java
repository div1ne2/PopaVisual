package com.example.client;

public class Cosmetics extends Module {

    // Первый вариант в списке — значение по умолчанию
    public final ModeSetting wings = add(new ModeSetting("Wings", "Dragon", "Demon", "Off"));
    public final ModeSetting head = add(new ModeSetting("Head", "Halo", "Horns", "Crown", "China Hat", "Off"));
    public final ModeSetting wisps = add(new ModeSetting("Wisps", "3", "2", "Off"));
    public final ModeSetting showOn = add(new ModeSetting("Show On", "Self", "Everyone"));
    public final ModeSetting onFriends = add(new ModeSetting("Show on Friends", "On", "Off"));
    public final SliderSetting scale = add(new SliderSetting("Scale", 0.5f, 1.8f, 1.0f));
    public final Palette palette = new Palette(0x7B61FF, 0x38E0FF);

    public Cosmetics() {
        super("Cosmetics", Category.VISUALS);
    }
}
