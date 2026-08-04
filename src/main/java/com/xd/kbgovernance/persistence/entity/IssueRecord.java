package com.xd.kbgovernance.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * 问题条目记录：某次扫描检出的单个问题及其治理建议。
 */
@Entity
@Table(name = "issue_record", indexes = {
        @Index(name = "idx_issue_scan_id", columnList = "scan_id"),
        @Index(name = "idx_issue_article_id", columnList = "article_id")
})
public class IssueRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所属扫描记录ID */
    @Column(name = "scan_id", nullable = false)
    private Long scanId;

    /** 问题条目ID（覆盖缺口为 NEW-xx 虚拟ID） */
    @Column(name = "article_id", nullable = false, length = 32)
    private String articleId;

    @Column(name = "question", columnDefinition = "text")
    private String question;

    /** 问题类型：OUTDATED/CONFLICT/INCOMPLETE/DUPLICATE/STYLE/COVERAGE_GAP */
    @Column(name = "issue_type", nullable = false, length = 32)
    private String issueType;

    /** 优先级：P0/P1/P2 */
    @Column(name = "priority", nullable = false, length = 8)
    private String priority;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "evidence", columnDefinition = "text")
    private String evidence;

    /** 关联条目ID（矛盾/重复场景的另一条） */
    @Column(name = "related_article_id", length = 32)
    private String relatedArticleId;

    /** 治理动作：修改/合并/删除/新增/补全 */
    @Column(name = "recommendation_action", length = 16)
    private String recommendationAction;

    @Column(name = "recommendation_detail", columnDefinition = "text")
    private String recommendationDetail;

    @Column(name = "suggested_answer", columnDefinition = "text")
    private String suggestedAnswer;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getScanId() {
        return scanId;
    }

    public void setScanId(Long scanId) {
        this.scanId = scanId;
    }

    public String getArticleId() {
        return articleId;
    }

    public void setArticleId(String articleId) {
        this.articleId = articleId;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getIssueType() {
        return issueType;
    }

    public void setIssueType(String issueType) {
        this.issueType = issueType;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getEvidence() {
        return evidence;
    }

    public void setEvidence(String evidence) {
        this.evidence = evidence;
    }

    public String getRelatedArticleId() {
        return relatedArticleId;
    }

    public void setRelatedArticleId(String relatedArticleId) {
        this.relatedArticleId = relatedArticleId;
    }

    public String getRecommendationAction() {
        return recommendationAction;
    }

    public void setRecommendationAction(String recommendationAction) {
        this.recommendationAction = recommendationAction;
    }

    public String getRecommendationDetail() {
        return recommendationDetail;
    }

    public void setRecommendationDetail(String recommendationDetail) {
        this.recommendationDetail = recommendationDetail;
    }

    public String getSuggestedAnswer() {
        return suggestedAnswer;
    }

    public void setSuggestedAnswer(String suggestedAnswer) {
        this.suggestedAnswer = suggestedAnswer;
    }
}
