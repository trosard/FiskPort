package com.fiskmods.heroes.pack.js;

import org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory;

import javax.script.Bindings;
import javax.script.Compilable;
import javax.script.CompiledScript;
import javax.script.ScriptEngine;
import javax.script.ScriptException;

public enum JSExecutor {
    INSTANCE;

    private final ScriptEngine engine;

    JSExecutor() {
        NashornScriptEngineFactory factory = new NashornScriptEngineFactory();
        this.engine = factory.getScriptEngine(new String[]{"--no-java"}, JSExecutor.class.getClassLoader());
        if (this.engine == null) {
            throw new IllegalStateException("Failed to initialize OpenJDK Nashorn ScriptEngine");
        }
    }

    public static ScriptEngine getEngine() {
        return INSTANCE.engine;
    }

    public static Bindings createBindings() {
        return INSTANCE.engine.createBindings();
    }

    public static CompiledScript compile(String script) throws ScriptException {
        return ((Compilable) INSTANCE.engine).compile(JSArrowFuncConverter.convert(script));
    }
}
