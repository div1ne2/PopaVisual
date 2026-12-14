package com.example.client;

public class ViewModel extends Module {
    // Main Hand (Правая / основная рука)
    public float mainX = 0.0f;
    public float mainY = 0.0f;
    public float mainZ = 0.0f;
    public float mainScale = 1.0f;
    public float mainRotX = 0.0f;
    public float mainRotY = 0.0f;
    public float mainRotZ = 0.0f;

    // Off Hand (Левая / вторая рука)
    public float offX = 0.0f;
    public float offY = 0.0f;
    public float offZ = 0.0f;
    public float offScale = 1.0f;
    public float offRotX = 0.0f;
    public float offRotY = 0.0f;
    public float offRotZ = 0.0f;

    public ViewModel() {
        super("ViewModel");
    }
}
