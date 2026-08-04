package com.xd.kbgovernance.model;

/**
 * 知识库条目问题类型。
 */
public enum IssueType {

    OUTDATED("内容过时/与业务规则矛盾", Priority.P0),
    CONFLICT("条目间互相矛盾", Priority.P0),
    INCOMPLETE("内容缺失/低质量", Priority.P1),
    DUPLICATE("重复条目", Priority.P1),
    STYLE("表述/风格问题", Priority.P2),
    COVERAGE_GAP("知识库覆盖缺口", Priority.P2);

    private final String label;
    private final Priority defaultPriority;

    IssueType(String label, Priority defaultPriority) {
        this.label = label;
        this.defaultPriority = defaultPriority;
    }

    public String getLabel() {
        return label;
    }

    public Priority getDefaultPriority() {
        return defaultPriority;
    }
}
