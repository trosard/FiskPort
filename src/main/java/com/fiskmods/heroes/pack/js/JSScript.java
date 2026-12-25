package com.fiskmods.heroes.pack.js;

import org.openjdk.nashorn.api.scripting.JSObject;

import javax.script.Bindings;
import javax.script.CompiledScript;
import javax.script.ScriptException;

public class JSScript {
    private final CompiledScript compiled;
    private Bindings bindings;

    private JSScript(CompiledScript compiled) {
        this.compiled = compiled;
    }

    public static JSScript compile(String raw) throws ScriptException {
        return new JSScript(JSExecutor.compile(raw));
    }

    public Bindings requireBindings() {
        if (this.bindings == null) {
            this.bindings = JSExecutor.createBindings();
        }
        return this.bindings;
    }

    public JSScript bind(String key, Object value) {
        requireBindings().put(key, value);
        return this;
    }

    public Bindings eval() throws ScriptException {
        Bindings b = requireBindings();
        this.compiled.eval(b);
        return b;
    }

    public Bindings evalWith(Bindings customBindings) throws ScriptException {
        this.compiled.eval(customBindings);
        return customBindings;
    }

    public Object invoke(String functionName, Object... args) throws NoSuchMethodException {
        Object fn = requireBindings().get(functionName);
        if (fn instanceof JSObject jsObj && jsObj.isFunction()) {
            return jsObj.call(null, args);
        }
        throw new NoSuchMethodException("Function not found in JS script: " + functionName);
    }
}
