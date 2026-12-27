package com.codereview.backend.analyzer;

import com.codereview.backend.service.SourceReader.Source;
import com.github.javaparser.*;
import com.github.javaparser.ast.body.TypeDeclaration;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class SourceDocumentation {
    public String generate(List<Source> sources) {
        var parser = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));
        var output = new StringBuilder("# Java API reference\n");
        for (Source source : sources) {
            var result = parser.parse(source.code());
            if (!result.isSuccessful() || result.getResult().isEmpty()) continue;
            for (TypeDeclaration<?> type : result.getResult().orElseThrow().findAll(TypeDeclaration.class)) {
                output.append("\n## ").append(type.getNameAsString()).append('\n')
                        .append(source.path()).append('\n');
                type.getJavadocComment().ifPresent(comment -> output.append(comment.getContent().strip()).append('\n'));
                for (var method : type.getMethods()) {
                    output.append("\n- ").append(method.getDeclarationAsString(true, false, true));
                    method.getJavadocComment().ifPresent(comment ->
                            output.append(" — ").append(comment.getContent().strip()));
                    output.append('\n');
                    if (output.length() >= 24_000) return output.substring(0, 24_000);
                }
                if (output.length() >= 24_000) return output.substring(0, 24_000);
            }
        }
        return output.length() > "# Java API reference\n".length() ? output.toString() : null;
    }
}
