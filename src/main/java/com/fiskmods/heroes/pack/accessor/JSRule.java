package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.config.Rule;

public class JSRule<T> {
    private final Rule<T> rule;
    private final T value;

    private JSRule(Rule<T> rule, T value) {
        this.rule = rule;
        this.value = value;
    }

    public static <T> JSRule<T> wrap(Rule<T> rule, T value) {
        return new JSRule<>(rule, value);
    }

    public String name() { return rule.name; }
    public T value() { return value; }
    public T defaultValue() { return rule.defaultValue; }
    public boolean isBoolean() { return rule.ofType(Boolean.class); }
    public boolean isInteger() { return rule.ofType(Integer.class); }
    public boolean isFloat() { return rule.ofType(Float.class); }
    public boolean isDouble() { return rule.ofType(Double.class); }
}
