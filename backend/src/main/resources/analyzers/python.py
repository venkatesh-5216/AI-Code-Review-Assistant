import ast
import json
import sys


def analyze(sources):
    findings = []
    documentation = []

    def report(path, line, severity, issue, explanation, suggestion, analyzer="Python AST"):
        if len(findings) < 250:
            findings.append(dict(fileName=path, lineNumber=line, severity=severity,
                                 issue=issue, explanation=explanation, suggestion=suggestion,
                                 analyzer=analyzer))

    for source in sources:
        path = source["path"]
        try:
            tree = ast.parse(source["code"], filename=path)
        except SyntaxError as error:
            report(path, error.lineno, "ERROR", "SyntaxError", error.msg,
                   "Correct the syntax at the reported line and submit again.")
            continue

        symbols = []
        for node in ast.walk(tree):
            if isinstance(node, (ast.ClassDef, ast.FunctionDef, ast.AsyncFunctionDef)) and len(symbols) < 50:
                kind = "class" if isinstance(node, ast.ClassDef) else "function"
                symbols.append(f"- {kind} {node.name[:160]} (line {node.lineno})")
            if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
                defaults = node.args.defaults + node.args.kw_defaults
                if any(isinstance(value, (ast.List, ast.Dict, ast.Set)) for value in defaults):
                    report(path, node.lineno, "WARNING", "MutableDefaultArgument",
                           "A mutable default is shared across calls to this function.",
                           "Use None as the default and create the collection inside the function.")
            if isinstance(node, ast.ExceptHandler) and node.type is None:
                report(path, node.lineno, "WARNING", "BareExcept",
                       "A bare except also catches termination and interrupt exceptions.",
                       "Catch the specific exceptions the handler can handle.")
            if isinstance(node, ast.ImportFrom) and any(alias.name == "*" for alias in node.names):
                report(path, node.lineno, "INFO", "WildcardImport",
                       "A wildcard import hides which names the file depends on.",
                       "Import the required names explicitly.")
            if isinstance(node, ast.Call):
                target = node.func
                if isinstance(target, ast.Name) and target.id in {"eval", "exec"}:
                    report(path, node.lineno, "WARNING", "DynamicCodeExecution",
                           "Dynamic evaluation can execute unexpected code when the input is untrusted.",
                           "Parse expected data with a dedicated parser and validate its shape.", "Security checks")
                if (isinstance(target, ast.Attribute) and isinstance(target.value, ast.Name)
                        and target.value.id == "subprocess" and any(
                            keyword.arg == "shell" and isinstance(keyword.value, ast.Constant)
                            and keyword.value.value is True for keyword in node.keywords)):
                    report(path, node.lineno, "WARNING", "ShellExecution",
                           "Shell execution is risky when command arguments include untrusted input.",
                           "Pass a list of validated arguments and leave shell mode disabled.", "Security checks")
        documentation.append(f"## {path}\n" + ("\n".join(symbols) or "No declared classes or functions."))
    return dict(findings=findings, documentation="\n\n".join(documentation)[:24000])


if __name__ == "__main__":
    json.dump(analyze(json.load(sys.stdin.buffer)), sys.stdout, ensure_ascii=True)
