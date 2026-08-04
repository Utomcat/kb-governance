package com.xd.kbgovernance.model;

/**
 * 问题处理优先级。
 */
public enum Priority {

    P0("立即处理"),
    P1("本周处理"),
    P2("排期处理");

    private final String description;

    Priority(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
