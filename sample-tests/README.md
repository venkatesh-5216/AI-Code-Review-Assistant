# Sample test results

| Sample | Verified result |
| --- | --- |
| Clean.java | No Checkstyle findings |
| Dirty.java | Checkstyle reported `AvoidStarImport` on line 1 and `MethodName` on line 4. PMD reported `UnnecessaryImport` on line 1 and `MethodNamingConventions` on line 4. |
| NullDereference.java | SpotBugs CLI reported `NP_ALWAYS_NULL` on line 4 after compiling the trusted fixture with `-proc:none` |
| MutableDefault.py | Python AST reports `MutableDefaultArgument` on line 1. |
| LooseEquality.js | JavaScript AST reports `VarDeclaration` and `LooseEquality` on line 2. |

Clean.java and Dirty.java were submitted through the packaged app’s live review API backed by PostgreSQL 17. See [development progress](../docs/PROGRESS.md) for the full verification status.
