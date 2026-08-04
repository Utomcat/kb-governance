package com.xd.kbgovernance.parser;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.xd.kbgovernance.model.KbArticle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 知识库 JSON 数据加载器：读取并校验 FAQ 条目。
 */
@Component
public class KbArticleLoader {

    private final ObjectMapper objectMapper;

    public KbArticleLoader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<KbArticle> load(Path jsonFile) throws IOException {
        if (!Files.exists(jsonFile)) {
            throw new IOException("知识库文件不存在: " + jsonFile.toAbsolutePath());
        }
        List<KbArticle> articles = objectMapper.readValue(jsonFile.toFile(),
                new TypeReference<>() {
                });
        for (KbArticle article : articles) {
            validate(article);
        }
        return articles;
    }

    private void validate(KbArticle article) {
        if (article.id() == null || article.id().isBlank()) {
            throw new IllegalArgumentException("存在缺少 id 的知识库条目");
        }
        if (article.question() == null || article.question().isBlank()) {
            throw new IllegalArgumentException("条目 " + article.id() + " 缺少 question 字段");
        }
    }
}
