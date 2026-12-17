import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';

const root = resolve(fileURLToPath(new URL('..', import.meta.url)));
const python = process.env.SUNDAY_ROOM_PYTHON || (process.platform === 'win32' ? 'py' : 'python3');

const run = (args) => {
  const result = spawnSync(python, args, {
    cwd: root,
    stdio: 'inherit',
    windowsHide: true,
  });
  if (result.error) {
    console.error(`Unable to run ${args.join(' ')} with ${python}: ${result.error.message}`);
    return 1;
  }
  return result.status ?? 1;
};

const checkpointStatus = run(['prototype/RoadmapCheckpoint.py']);
if (checkpointStatus !== 0) process.exit(checkpointStatus);
process.exit(run(['prototype/RegressionRunner.py', '--json', ...process.argv.slice(2)]));
