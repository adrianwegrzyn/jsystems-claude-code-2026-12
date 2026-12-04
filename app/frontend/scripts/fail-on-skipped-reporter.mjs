// Vitest reporter: any skipped or todo test fails the run (ADR-008 section 8 "Skips").
// Vitest has no built-in fail-on-skip option.
export default class FailOnSkippedReporter {
  onTestRunEnd(testModules) {
    const skipped = [];
    let total = 0;
    for (const mod of testModules) {
      for (const test of mod.children.allTests()) {
        total++;
        const state = test.result().state;
        if (state === 'skipped' || test.options?.mode === 'todo') {
          skipped.push(`${mod.moduleId} > ${test.fullName}`);
        }
      }
    }
    if (skipped.length > 0) {
      console.error(`\nFAIL: ${skipped.length} skipped test(s) are not allowed:\n  ${skipped.join('\n  ')}`);
      process.exitCode = 1;
    } else {
      console.log(`\nNo skipped tests (${total} executed).`);
    }
  }
}
