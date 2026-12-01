import { buildSync } from 'esbuild';
import { mkdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';

const outputDir = new URL('../../target/', import.meta.url);
mkdirSync(outputDir, { recursive: true });
const output = fileURLToPath(new URL('home-preview.test.cjs', outputDir));
buildSync({
  entryPoints: [fileURLToPath(new URL('./home-preview.test.jsx', import.meta.url))],
  bundle: true,
  platform: 'node',
  format: 'cjs',
  jsx: 'automatic',
  define: { 'import.meta.env.VITE_BACKEND_URL': '""' },
  outfile: output,
});
process.exitCode = spawnSync(process.execPath, ['--test', output], { stdio: 'inherit' }).status ?? 1;
