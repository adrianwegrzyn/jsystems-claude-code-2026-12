import { defineConfig } from 'vitest/config';

// ADR-008 section 8 "Skips": a focused test (.only) is an error, never a silent subset.
export default defineConfig({
  test: {
    allowOnly: false,
  },
});
