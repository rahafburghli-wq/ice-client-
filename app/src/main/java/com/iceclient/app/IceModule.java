package com.iceclient.app;

/** A catalogue entry for an Ice in-game module. */
public final class IceModule {
    public final String id;
    public final String name;
    public final String category;
    public final String description;
    public final boolean requiresBedrockRuntime;

    public IceModule(String id, String name, String category, String description,
                     boolean requiresBedrockRuntime) {
        if (id == null || id.trim().isEmpty()) throw new IllegalArgumentException("Module id is required");
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Module name is required");
        this.id = id;
        this.name = name;
        this.category = category == null ? "Other" : category;
        this.description = description == null ? "" : description;
        this.requiresBedrockRuntime = requiresBedrockRuntime;
    }
}
