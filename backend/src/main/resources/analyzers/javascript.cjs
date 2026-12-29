const fs = require('node:fs');
const ts = require(process.argv[2]);

const findings = [];
const documentation = [];

function report(fileName, lineNumber, severity, issue, explanation, suggestion, analyzer = 'JavaScript AST') {
  if (findings.length < 250) {
    findings.push({ fileName, lineNumber, severity, issue, explanation, suggestion, analyzer });
  }
}

for (const { path, code } of JSON.parse(fs.readFileSync(0, 'utf8'))) {
  const file = ts.createSourceFile(path, code, ts.ScriptTarget.Latest, true, ts.ScriptKind.JS);
  const lineAt = position => file.getLineAndCharacterOfPosition(position).line + 1;
  if (file.parseDiagnostics.length) {
    for (const diagnostic of file.parseDiagnostics) {
      report(path, lineAt(diagnostic.start ?? 0), 'ERROR', 'SyntaxError',
        ts.flattenDiagnosticMessageText(diagnostic.messageText, ' '),
        'Correct the syntax at the reported line and submit again.');
    }
    continue;
  }

  const symbols = [];
  const pending = [file];
  while (pending.length) {
    const node = pending.pop();
    const line = lineAt(node.getStart(file));
    if ((ts.isFunctionDeclaration(node) || ts.isClassDeclaration(node)) && node.name && symbols.length < 50) {
      const kind = ts.isClassDeclaration(node) ? 'class' : 'function';
      symbols.push(`- ${kind} ${node.name.text.slice(0, 160)} (line ${line})`);
    }
    if (ts.isDebuggerStatement(node)) {
      report(path, line, 'WARNING', 'DebuggerStatement', 'A debugger statement can pause execution.',
        'Remove development breakpoints before shipping.');
    }
    if (ts.isVariableDeclarationList(node) && !(node.flags & ts.NodeFlags.BlockScoped)) {
      report(path, line, 'INFO', 'VarDeclaration', 'A var declaration uses function scope.',
        'Prefer const, or let when reassignment is required.');
    }
    if (ts.isBinaryExpression(node) &&
        [ts.SyntaxKind.EqualsEqualsToken, ts.SyntaxKind.ExclamationEqualsToken].includes(node.operatorToken.kind) &&
        node.left.kind !== ts.SyntaxKind.NullKeyword && node.right.kind !== ts.SyntaxKind.NullKeyword) {
      report(path, line, 'WARNING', 'LooseEquality', 'Loose equality can coerce operands to different types.',
        'Confirm the intended operand types and use strict equality where appropriate.');
    }
    if ((ts.isCallExpression(node) || ts.isNewExpression(node)) && ts.isIdentifier(node.expression) &&
        (node.expression.text === 'Function' || (ts.isCallExpression(node) && node.expression.text === 'eval'))) {
      report(path, line, 'WARNING', 'DynamicCodeExecution',
        'Dynamic evaluation can execute unexpected code when the input is untrusted.',
        'Use a dedicated data parser or call a known function directly.', 'Security checks');
    }
    if (ts.isBinaryExpression(node) && node.operatorToken.kind === ts.SyntaxKind.EqualsToken &&
        ts.isPropertyAccessExpression(node.left) && node.left.name.text === 'innerHTML' &&
        !ts.isStringLiteralLike(node.right)) {
      report(path, line, 'WARNING', 'DynamicHtmlAssignment',
        'Assigning dynamic HTML can expose the page to script injection if the value is untrusted.',
        'Use textContent for plain text or sanitize markup before rendering it.', 'Security checks');
    }
    const children = [];
    ts.forEachChild(node, child => { children.push(child); });
    for (let index = children.length - 1; index >= 0; index--) pending.push(children[index]);
  }
  documentation.push(`## ${path}\n${symbols.join('\n') || 'No declared classes or functions.'}`);
}

process.stdout.write(JSON.stringify({ findings, documentation: documentation.join('\n\n').slice(0, 24000) }));
