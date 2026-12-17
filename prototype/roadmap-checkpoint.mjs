import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';

const root = resolve(fileURLToPath(new URL('..', import.meta.url)));
const python = process.env.SUNDAY_ROOM_PYTHON || (process.platform === 'win32' ? 'py' : 'python3');
const result = spawnSync(python, ['prototype/RoadmapCheckpoint.py', ...process.argv.slice(2)], {
  cwd: root,
  stdio: 'inherit',
  windowsHide: true,
});

if (result.error) {
  console.error(`Unable to run the roadmap checkpoint with ${python}: ${result.error.message}`);
  process.exitCode = 1;
} else {
  process.exitCode = result.status ?? 1;
}
