package com.codereview.backend.analyzer;

import com.codereview.backend.dto.ReviewData.Finding;
import com.codereview.backend.dto.ReviewData.Metrics;
import com.codereview.backend.service.SourceReader.Source;
import com.github.javaparser.*;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.ast.stmt.*;
import java.util.List;
import java.util.HashSet;
import java.util.ArrayList;
import org.springframework.stereotype.Component;

@Component
public class JavaStructureAnalyzer {
    private static final int SECURITY_LIMIT = 250;
    public record Result(Metrics metrics, List<Finding> securityFindings) {}

    public Result analyze(List<Source> sources) {
        var parser = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));
        int types = 0, methods = 0, complexity = 0, methodLines = 0, lines = 0, parsed = 0;
        int tokenCount = 0;
        var operators = new HashSet<String>();
        var operands = new HashSet<String>();
        var security = new ArrayList<Finding>();
        for (Source source : sources) {
            lines += (int) source.code().lines().filter(line -> !line.isBlank()).count();
            var result = parser.parse(source.code());
            if (!result.isSuccessful() || result.getResult().isEmpty()) {
                continue;
            }
            parsed++;
            var unit = result.getResult().orElseThrow();
            inspectSecurity(unit, source.path(), security);
            for (JavaToken token : unit.getTokenRange().orElseThrow()) {
                var category = token.getCategory();
                if (token.getText().isEmpty() || category.isWhitespaceOrComment()) continue;
                if (category.isIdentifier() || category.isLiteral()) {
                    operands.add(token.getText());
                } else {
                    operators.add(token.getText());
                }
                tokenCount++;
            }
            types += unit.findAll(TypeDeclaration.class).size();
            for (var method : unit.findAll(MethodDeclaration.class)) {
                methods++;
                methodLines += method.getRange().map(r -> r.end.line - r.begin.line + 1).orElse(0);
                if (method.getBody().isPresent()) {
                    var body = method.getBody().orElseThrow();
                    complexity += 1 + body.findAll(Node.class, node -> isDecision(node)
                            && enclosingMethod(node) == method).size();
                }
            }
        }
        double volume = tokenCount * (Math.log(Math.max(2, operators.size() + operands.size())) / Math.log(2));
        Integer maintainability = parsed == sources.size()
                ? (int) Math.round(Math.clamp((171 - 5.2 * Math.log(Math.max(1, volume))
                        - 0.23 * complexity - 16.2 * Math.log(Math.max(1, lines)))
                        * 100 / 171, 0, 100)) : null;
        var metrics = new Metrics(types, methods, complexity, lines, methods == 0 ? 0 : (double) methodLines / methods,
                maintainability, parsed, sources.size());
        return new Result(metrics, List.copyOf(security));
    }

    private static void inspectSecurity(Node source, String path, List<Finding> findings) {
        source.findAll(ObjectCreationExpr.class).stream()
                .filter(node -> node.getType().getNameAsString().equals("ObjectInputStream"))
                .limit(SECURITY_LIMIT - findings.size())
                .forEach(node -> findings.add(new Finding("WARNING", "UnsafeDeserialization",
                        "Java object deserialization is risky when the input can come from untrusted sources.",
                        "Use a format with an explicit schema for external data, or restrict allowed types with an object input filter.",
                        path, node.getBegin().map(position -> position.line).orElse(null), "Security checks")));
        source.findAll(MethodCallExpr.class).stream()
                .filter(node -> node.getNameAsString().equals("exec") && node.getScope().orElse(null) instanceof MethodCallExpr runtime
                        && runtime.getNameAsString().equals("getRuntime")
                        && runtime.getScope().map(scope -> scope.toString().equals("Runtime")
                                || scope.toString().equals("java.lang.Runtime")).orElse(false))
                .limit(SECURITY_LIMIT - findings.size())
                .forEach(node -> findings.add(new Finding("WARNING", "ProcessExecution",
                        "Commands constructed from untrusted input can cause unintended process execution.",
                        "Use a fixed executable with validated arguments and avoid invoking a shell.",
                        path, node.getBegin().map(position -> position.line).orElse(null), "Security checks")));
    }

    private static MethodDeclaration enclosingMethod(Node node) {
        for (var parent = node.getParentNode(); parent.isPresent(); parent = parent.get().getParentNode()) {
            if (parent.get() instanceof MethodDeclaration method) return method;
        }
        return null;
    }

    private static boolean isDecision(Node node) {
        return node instanceof IfStmt || node instanceof ForStmt || node instanceof ForEachStmt
                || node instanceof WhileStmt || node instanceof DoStmt || node instanceof CatchClause
                || node instanceof ConditionalExpr || node instanceof SwitchEntry entry && !entry.getLabels().isEmpty()
                || node instanceof BinaryExpr expression && (expression.getOperator() == BinaryExpr.Operator.AND
                || expression.getOperator() == BinaryExpr.Operator.OR);
    }
}
