import { spawn, spawnSync } from 'node:child_process';
import { mkdtempSync, existsSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const ROOT = resolve(fileURLToPath(new URL('..', import.meta.url)));
const PYTHON = process.env.SUNDAY_ROOM_PYTHON || (process.platform === 'win32' ? 'py' : 'python3');
const CHROME_CANDIDATES = [
  process.env.SUNDAY_ROOM_CHROME,
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  '/usr/bin/google-chrome',
  '/usr/bin/chromium',
  '/usr/bin/chromium-browser',
].filter(Boolean);
const TEMP_PREFIX = `sundayroom-studio-${process.pid}`;
const TEST_M3U = join(ROOT, 'app', 'src', 'main', 'assets', 'sample.m3u');
const TEST_XMLTV = join(ROOT, 'app', 'src', 'main', 'assets', 'sample.xmltv');

const sleep = milliseconds => new Promise(resolvePromise => setTimeout(resolvePromise, milliseconds));

function chromePath() {
  return CHROME_CANDIDATES.find(path => existsSync(path)) || null;
}

function spawnCompanion(stateFile, workDir) {
  const child = spawn(
    PYTHON,
    [
      'prototype/Start_Sunday_Room.py',
      '--host',
      '127.0.0.1',
      '--port',
      '0',
      '--public-host',
      '127.0.0.1',
      '--state-file',
      stateFile,
    ],
    { cwd: ROOT, env: { ...process.env, TEMP: workDir }, stdio: ['ignore', 'pipe', 'ignore'], windowsHide: true },
  );
  return new Promise((resolvePromise, reject) => {
    let output = '';
    const timer = setTimeout(() => reject(new Error('companion_start_timeout')), 15_000);
    child.stdout.setEncoding('utf8');
    child.stdout.on('data', chunk => {
      output += chunk;
      const match = output.match(/Playlist Studio: (http:\/\/127\.0\.0\.1:\d+\/studio)/);
      if (match) {
        clearTimeout(timer);
        const roomLink = join(workDir, 'sundayroom-room-link.txt');
        const roomUrl = existsSync(roomLink) ? readFileSync(roomLink, 'utf8').split(/\r?\n/)[0].trim() : null;
        resolvePromise({ child, url: match[1], roomUrl });
      }
    });
    child.once('error', error => {
      clearTimeout(timer);
      reject(error);
    });
    child.once('exit', code => {
      if (code !== null && code !== 0) {
        clearTimeout(timer);
        reject(new Error('companion_exit'));
      }
    });
  });
}

async function spawnChrome(executable, port, userData) {
  const child = spawn(
    executable,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-first-run',
      '--no-default-browser-check',
      `--user-data-dir=${userData}`,
      `--remote-debugging-port=${port}`,
      'about:blank',
    ],
    { stdio: 'ignore', windowsHide: true },
  );
  for (let attempt = 0; attempt < 60; attempt += 1) {
    try {
      const version = await (await fetch(`http://127.0.0.1:${port}/json/version`)).json();
      return { child, version };
    } catch {
      await sleep(250);
    }
  }
  throw new Error('chrome_start_timeout');
}

class DevToolsPage {
  constructor(url) {
    this.socket = new WebSocket(url);
    this.nextId = 1;
    this.pending = new Map();
    this.socket.addEventListener('message', event => {
      const message = JSON.parse(event.data);
      const resolvePending = this.pending.get(message.id);
      if (!resolvePending) return;
      this.pending.delete(message.id);
      if (message.error) resolvePending.reject(new Error('devtools_command_failed'));
      else resolvePending.resolve(message.result);
    });
  }

  async connect() {
    await new Promise((resolvePromise, reject) => {
      this.socket.addEventListener('open', resolvePromise, { once: true });
      this.socket.addEventListener('error', reject, { once: true });
    });
    await this.call('Page.enable');
    await this.call('Runtime.enable');
  }

  call(method, params = {}) {
    return new Promise((resolvePromise, reject) => {
      const id = this.nextId++;
      this.pending.set(id, { resolve: resolvePromise, reject });
      this.socket.send(JSON.stringify({ id, method, params }));
    });
  }

  async evaluate(expression) {
    const response = await this.call('Runtime.evaluate', {
      expression,
      awaitPromise: true,
      returnByValue: true,
    });
    if (response.exceptionDetails) throw new Error('browser_assertion_error');
    return response.result?.value;
  }

  close() {
    this.socket.close();
  }
}

async function waitFor(page, expression, timeout = 10_000) {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    if (await page.evaluate(expression)) return;
    await sleep(100);
  }
  throw new Error('browser_wait_timeout');
}

async function click(page, selector) {
  await page.evaluate(`document.querySelector(${JSON.stringify(selector)}).click()`);
}

async function setValue(page, selector, value, eventName = 'input') {
  await page.evaluate(`(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    element.value = ${JSON.stringify(value)};
    element.dispatchEvent(new Event(${JSON.stringify(eventName)}, { bubbles: true }));
  })()`);
}

async function run() {
  const executable = chromePath();
  if (!executable) {
    console.log(JSON.stringify({ ok: true, skipped: true, reason: 'chrome_not_found', redacted: true }));
    return;
  }

  const workDir = mkdtempSync(join(tmpdir(), 'sundayroom-test-'));
  const stateFile = join(workDir, 'state.json');
  const userData = join(workDir, "chrome");
  const port = 9300 + (process.pid % 500);
  let companion;
  let browser;
  let page;
  const checks = [];
  const check = (name, condition) => {
    checks.push({ name, ok: Boolean(condition) });
    if (!condition) throw new Error(`browser_check_failed_${name}`);
  };

  try {
    companion = await spawnCompanion(stateFile, workDir);
    browser = await spawnChrome(executable, port, userData);
    const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
    const target = pages.find(item => item.type === 'page');
    if (!target) throw new Error('chrome_page_missing');
    page = new DevToolsPage(target.webSocketDebuggerUrl);
    await page.connect();
    await page.call('DOM.enable');
    await page.call('Page.navigate', { url: companion.url });
    await waitFor(page, "document.readyState === 'complete'");
    check('studio_loaded', await page.evaluate("document.title === 'Sunday Room Playlist Studio'"));
    await waitFor(page, "document.querySelector('#roadmapStatus').textContent.includes('51/54')");
    check('roadmap_status_visible', await page.evaluate("document.querySelector('#roadmapStatus').textContent.includes('51/54 locally delivered') && document.querySelector('#roadmapStatus').textContent.includes('28/54 acceptance-complete')"));

    const appUrl = companion.roomUrl;
    if (!appUrl) throw new Error('room_url_missing');
    await page.call('Page.navigate', { url: appUrl });
    await waitFor(page, "location.pathname === '/' && document.readyState === 'complete'");
    check('sunday_room_loaded', await page.evaluate("document.title === 'Sunday Room · Fantasy TV'"));
    await waitFor(page, "document.querySelector('#roadmapStatus').textContent.includes('51/54')");
    check('main_app_roadmap_status_visible', await page.evaluate("document.querySelector('#roadmapStatus').textContent.includes('51/54 locally delivered') && document.querySelector('#roadmapStatus').textContent.includes('28/54 acceptance-complete')"));

    await page.call('Page.navigate', { url: companion.url });
    await waitFor(page, "location.pathname === '/studio' && document.readyState === 'complete'");

    await click(page, '#loadFixtures');
    await waitFor(page, "document.querySelectorAll('#rows tr[data-id]').length === 2");
    check('sample_fixtures_loaded', await page.evaluate("document.querySelector('#status').textContent.includes('Sample fixtures loaded.')"));
    check('xmltv_export_enabled', await page.evaluate("!document.querySelector('#exportXmltv').disabled"));
    check('accessible_filters', await page.evaluate("document.querySelector('#search').getAttribute('aria-label') === 'Search channels or groups' && document.querySelector('#language').getAttribute('aria-label') === 'Filter by language' && document.querySelector('#source').getAttribute('aria-label') === 'Filter by source'"));
    check('accessible_channel_table', await page.evaluate("document.querySelector('table[aria-label=\\\"Playlist channels\\\"]') !== null && document.querySelectorAll('thead th[scope=\\\"col\\\"]').length === 6"));
    check('accessible_source_health', await page.evaluate("[...document.querySelectorAll('.source-health-choice')].every(select => select.getAttribute('aria-label')?.startsWith('Health for '))"));

    await setValue(page, '#rows tr[data-id] .name', 'Sunday Room RedZone', 'change');
    await waitFor(page, "document.querySelector('#rows tr[data-id] .name').value === 'Sunday Room RedZone'");
    await click(page, '#loadFixtures');
    await waitFor(page, "document.querySelector('#rows tr[data-id] .name').value === 'Sunday Room RedZone'");
    check('refresh_reapplies_name_overlay', await page.evaluate("document.querySelector('#rows tr[data-id] .name').value === 'Sunday Room RedZone'"));

    await setValue(page, '#search', 'RedZone', 'input');
    check('guide_follows_channel_filter', await page.evaluate(`(async () => {
      const create = URL.createObjectURL;
      const click = HTMLAnchorElement.prototype.click;
      let file;
      try {
        URL.createObjectURL = blob => { file = blob; return 'blob:fixture'; };
        HTMLAnchorElement.prototype.click = () => {};
        document.querySelector('#exportXmltv').click();
        const doc = new DOMParser().parseFromString(await file.text(), 'application/xml');
        return doc.querySelectorAll('channel').length === 1 &&
          doc.querySelector('channel').getAttribute('id') === 'redzone' &&
          doc.querySelector('display-name').textContent === 'Sunday Room RedZone' &&
          doc.querySelectorAll('programme').length > 0 &&
          [...doc.querySelectorAll('programme')].every(p => p.getAttribute('channel') === 'redzone');
      } finally {
        URL.createObjectURL = create;
        HTMLAnchorElement.prototype.click = click;
      }
    })()`));
    await setValue(page, '#search', '', 'input');
    await click(page, '#selectAll');
    await setValue(page, '#bulkGroup', 'Sunday Sports');
    await click(page, '#applyBulkGroup');
    await waitFor(page, "[...document.querySelectorAll('#rows tr[data-id] .group-name')].every(input => input.value === 'Sunday Sports')");
    check('bulk_group_applied', await page.evaluate("[...document.querySelectorAll('#rows tr[data-id] .group-name')].every(input => input.value === 'Sunday Sports')"));

    await click(page, '#undo');
    await waitFor(page, "[...document.querySelectorAll('#rows tr[data-id] .group-name')].some(input => input.value !== 'Sunday Sports')");
    check('bulk_group_undo', await page.evaluate("[...document.querySelectorAll('#rows tr[data-id] .group-name')].some(input => input.value !== 'Sunday Sports')"));
    await click(page, '#redo');
    await waitFor(page, "[...document.querySelectorAll('#rows tr[data-id] .group-name')].every(input => input.value === 'Sunday Sports')");
    check('bulk_group_redo', await page.evaluate("[...document.querySelectorAll('#rows tr[data-id] .group-name')].every(input => input.value === 'Sunday Sports')"));

    const documentNode = await page.call('DOM.getDocument');
    const m3uInput = await page.call('DOM.querySelector', { nodeId: documentNode.root.nodeId, selector: '#m3uFile' });
    const xmltvInput = await page.call('DOM.querySelector', { nodeId: documentNode.root.nodeId, selector: '#xmltvFile' });
    await page.call('DOM.setFileInputFiles', { nodeId: m3uInput.nodeId, files: [TEST_M3U] });
    await waitFor(page, "document.querySelector('#refreshM3u').disabled === false");
    await page.call('DOM.setFileInputFiles', { nodeId: xmltvInput.nodeId, files: [TEST_XMLTV] });
    await waitFor(page, "document.querySelector('#refreshXmltv').disabled === false");
    check('local_refresh_schedule_enabled', await page.evaluate("!document.querySelector('#refreshSchedule').disabled"));
    await setValue(page, '#refreshSchedule', '900000', 'change');
    check('local_refresh_schedule_configured', await page.evaluate("document.querySelector('#refreshScheduleStatus').textContent.includes('15 minutes')"));

    const visibleText = await page.evaluate('document.body.innerText');
    check('provider_urls_not_visible', !visibleText.includes('x36xhzz') && !visibleText.includes('stream.m3u8'));
    const snapshot = join(workDir, 'league.json');
    const commissioner = join(workDir, 'commissioner.html');
    writeFileSync(snapshot, JSON.stringify({
      teams: [[1,'A',1,'3-0',50,30],[2,'B',2,'2-1',40,40],[3,'C',3,'1-2',35,45],[4,'D',4,'0-3',30,50]],
      games: [[[1,2,20,10],[3,4,10,15]],[[1,2,20,17],[3,4,13,12]],[[1,2,21,15],[3,4,16,1]]],
      year: 2026, league: 'Fixture League'
    }));
    const built = spawnSync(PYTHON, ['tools/commissioner/build.py', snapshot, commissioner], { cwd: ROOT, stdio: 'ignore' });
    check('commissioner_build', built.status === 0);
    await page.call('Page.navigate', { url: pathToFileURL(commissioner).href });
    await waitFor(page, "document.title === 'SundayRoom • Commissioner' && typeof current !== 'undefined'");
    await setValue(page, '#start', '1');
    check('commissioner_tie_pauses', await page.evaluate("current.title.includes('Review needed') && current.lines.length === 2"));
    await setValue(page, '#start', '2');
    check('commissioner_excludes_chopped_teams', await page.evaluate("current.lines[0].includes('D') && current.lines[1].includes('B')"));
    await setValue(page, '#kind', 'All-play rankings');
    check('commissioner_all_play', await page.evaluate("power()[0][1] === 'A' && power()[0][2] === '9–0–0'"));
    await setValue(page, '#kind', 'Awards tally');
    check('commissioner_tied_awards', await page.evaluate("awardTally().find(r=>r[1]==='B')[2] === '0 high  /  1 low'"));
    await setValue(page, '#kind', 'Commissioner ledger');
    check('commissioner_unknown_fees', await page.evaluate("current.lines.every(l=>l.includes('Unconfirmed'))"));
    await setValue(page, '#fees input:nth-of-type(1)', '6');
    await setValue(page, '#fees input:nth-of-type(2)', '10');
    await setValue(page, '#fees input:nth-of-type(3)', '5');
    check('commissioner_fee_math', await page.evaluate("current.lines[0].includes('Due $15.00')"));
    check('commissioner_ledger_private_by_default', await page.evaluate("!JSON.stringify(bundle()).includes('Due $')"));
    await click(page, '#allowLedger');
    check('commissioner_ledger_explicit_share', await page.evaluate("JSON.stringify(bundle()).includes('Due $15.00')"));
    console.log(JSON.stringify({ ok: true, checks, redacted: true }));
  } catch (error) {
    console.log(JSON.stringify({ ok: false, checks, error: error.message.startsWith('browser_check_failed_') ? error.message : 'browser_test_failed', redacted: true }));
    process.exitCode = 1;
  } finally {
    page?.close();
    browser?.child.kill();
    companion?.child.kill();
    rmSync(workDir, { recursive: true, force: true, maxRetries: 6 });
  }
}

await run();
