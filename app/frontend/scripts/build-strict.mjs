// Runs `ng build` and fails when it exits non-zero or prints any warning
// (`ng build` has no warnings-as-errors flag; TAC-005-01).
import { spawnSync } from 'node:child_process';

const command = ['npx', 'ng', 'build', ...process.argv.slice(2)].join(' ');
const result = spawnSync(command, { encoding: 'utf8', shell: true });

const output = `${result.stdout ?? ''}${result.stderr ?? ''}`;
process.stdout.write(output);

if (result.status !== 0) {
  console.error(`\nFAIL: ng build exited with code ${result.status}`);
  process.exit(result.status || 1);
}
if (/warning/i.test(output)) {
  console.error('\nFAIL: ng build printed warnings, which are not allowed');
  process.exit(1);
}
