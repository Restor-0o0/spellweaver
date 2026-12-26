package com.restor.magicka;

public interface ElementalBody {
    Element element();
    int action();
    int previousAction();
    float actionTime(float partial);
    String modelId();
}
