package com.restor.magicka;

/** Contract shared by companion elementals and titans for synced visuals. */
public interface ElementalBody {
    Element element();

    int action();

    int previousAction();

    float actionTime(float partial);

    String modelId();
}
