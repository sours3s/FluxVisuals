package ru.fluxvisuals.config.friend;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class Friend {
    private String name;
    private String alias;

    public Friend(String name) {
        this(name, "");
    }

    public Friend(String name, String alias) {
        this.name = name;
        this.alias = alias == null ? "" : alias;
    }

    public String getName() {
        return this.name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAlias() {
        return this.alias;
    }

    public void setAlias(String alias) {
        this.alias = alias == null ? "" : alias;
    }
}