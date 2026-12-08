// Validates AsyncAPI 3.0 files; fails on any error or warning. Usage: node validate-asyncapi.mjs <files...>
import { Parser, fromFile } from '@asyncapi/parser';

const parser = new Parser();
let failed = 0;
for (const file of process.argv.slice(2)) {
  const { document, diagnostics } = await fromFile(parser, file).parse();
  const problems = diagnostics.filter((d) => d.severity <= 1); // 0 error, 1 warning
  console.log(`${document && problems.length === 0 ? 'ok  ' : 'FAIL'} ${file}`);
  for (const d of problems) {
    console.log(`     ${d.severity === 0 ? 'error' : 'warning'} ${d.code}: ${d.message} at ${(d.path || []).join('.')}`);
  }
  if (!document || problems.length) failed++;
}
process.exit(failed ? 1 : 0);
