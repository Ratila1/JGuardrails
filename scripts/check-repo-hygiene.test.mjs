import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';

const scriptDir = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(scriptDir, '..');
const script = path.join(scriptDir, 'check-repo-hygiene.mjs');

const join = (...parts) => parts.join('');
const fakeAwsKey = join('AKIA', 'IOSFODNN7EXAMPLE');
const fakeGithubToken = join('ghp_', '1234567890abcdefghijklmnopqrstuvwxyz');
const privateEndpoint = join('http://', '10.', '20.', '30.', '40', ':8000', '/v1');
const loopbackInstance = join('http://', 'localhost', ':8000', '/v1');
const windowsPath = join('C:', '\\', 'Users', '\\', 'alice', '\\', 'lab', '\\', 'run.jsonl');
const posixPath = ['', 'home', 'alice', 'lab', 'run.jsonl'].join('/');
const benignLocalOllamaUrl = join('http://', 'localhost', ':11434');

function git(cwd, ...args) {
  return execFileSync('git', args, {
    cwd,
    encoding: 'utf8',
    stdio: ['ignore', 'pipe', 'pipe'],
  });
}

function makeRepo(t) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'jgr-hygiene-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  git(dir, 'init', '-q');
  git(dir, 'config', 'user.email', 'hygiene-test@example.com');
  git(dir, 'config', 'user.name', 'Hygiene Test');
  git(dir, 'config', 'commit.gpgsign', 'false');
  return dir;
}

function write(dir, rel, content) {
  const target = path.join(dir, rel);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, content);
}

function run(cwd, ...args) {
  return spawnSync(process.execPath, [script, ...args], {
    cwd,
    encoding: 'utf8',
  });
}

function output(result) {
  return `${result.stdout ?? ''}\n${result.stderr ?? ''}`;
}

test('clean project with legitimate docs, URLs and test fixtures passes staged and full scans', (t) => {
  const dir = makeRepo(t);
  write(
    dir,
    'README.md',
    [
      '# Demo',
      'Repository: https://github.com/Ratila1/JGuardrails',
      'Docs: https://example.com/docs/getting-started',
      `Local judge default: ${benignLocalOllamaUrl}`,
      '',
    ].join('\n'),
  );
  const localTestUrl = join('http://', '127.', '0.0.1', ':8080/health');
  const fixtureTestUrl = join('http://', '192.', '168.', '1.', '10', '/status');
  const fixtureIp = join('192.', '168.', '1.', '10');
  write(
    dir,
    'src/test/java/ExampleTest.java',
    [
      'class ExampleTest {',
      `  String local = "${localTestUrl}";`,
      `  String fixture = "${fixtureTestUrl}";`,
      '  String syntheticKey = "sk-live-abc123-def456-ghi789";',
      '}',
      '',
    ].join('\n'),
  );
  write(
    dir,
    'benchmarks/corpus/example.jsonl',
    `{"text":"synthetic fixture ${fixtureIp}"}\n`,
  );
  git(dir, 'add', '.');

  const staged = run(dir, '--staged');
  assert.equal(staged.status, 0, output(staged));
  const all = run(dir, '--all');
  assert.equal(all.status, 0, output(all));
  const defaultMode = run(dir);
  assert.equal(defaultMode.status, 0, output(defaultMode));
});

test('catches a planted secret in staged changes with redacted diagnostics', (t) => {
  const dir = makeRepo(t);
  write(dir, 'notes.txt', `AWS key: ${fakeAwsKey}\nGitHub: ${fakeGithubToken}\n`);
  git(dir, 'add', 'notes.txt');

  const result = run(dir, '--staged');
  assert.notEqual(result.status, 0, output(result));
  const text = output(result);
  assert.match(text, /notes\.txt:1:\d+/);
  assert.match(text, /SECRET/);
  assert.match(text, /aws-access-key/);
  assert.match(text, /github-token/);
  assert.match(text, /redacted/);
  assert.ok(!text.includes(fakeAwsKey), 'full AWS key must not be echoed');
  assert.ok(!text.includes(fakeGithubToken), 'full GitHub token must not be echoed');
});

test('catches planted internal/instance endpoints but ignores public URLs and Ollama default', (t) => {
  const dir = makeRepo(t);
  write(
    dir,
    'config/endpoints.txt',
    [
      `private=${privateEndpoint}`,
      `local=${loopbackInstance}`,
      'public=https://github.com/Ratila1/JGuardrails',
      `ollama=${benignLocalOllamaUrl}`,
      '',
    ].join('\n'),
  );
  git(dir, 'add', 'config/endpoints.txt');

  const result = run(dir, '--staged');
  assert.notEqual(result.status, 0, output(result));
  const text = output(result);
  assert.match(text, /config\/endpoints\.txt:1:\d+/);
  assert.match(text, /ENDPOINT/);
  assert.match(text, /private-or-internal-url/);
  assert.match(text, /10\.20\.30\.40/);
  assert.match(text, /localhost:8000/);
  assert.ok(!text.includes('github.com/Ratila1/JGuardrails'), 'public URL is not reported');
  assert.ok(!text.includes('localhost:11434'), 'documented Ollama default is not reported');
});

test('catches planted local absolute paths', (t) => {
  const dir = makeRepo(t);
  write(dir, 'run-notes.md', `Windows path: ${windowsPath}\nPOSIX path: ${posixPath}\n`);
  git(dir, 'add', 'run-notes.md');

  const result = run(dir, '--staged');
  assert.notEqual(result.status, 0, output(result));
  const text = output(result);
  assert.match(text, /run-notes\.md:1:\d+/);
  assert.match(text, /LOCAL_PATH/);
  assert.match(text, /local-path/);
  assert.match(text, /run-notes\.md:2:\d+/);
});

test('catches forbidden local artifact paths even when content is harmless', (t) => {
  const dir = makeRepo(t);
  write(dir, 'jguardrails-lab/data/runs/pair/results.jsonl', '{"ok":true}\n');
  write(dir, 'nemo-bench/REPORT.md', 'local report\n');
  write(dir, 'local.db', 'sqlite-placeholder\n');
  write(dir, 'build/output.txt', 'generated\n');
  write(dir, '.gradle/cache.bin', 'cache\n');
  git(dir, 'add', '-f', '.');

  const result = run(dir, '--staged');
  assert.notEqual(result.status, 0, output(result));
  const text = output(result);
  assert.match(text, /ARTIFACT_PATH/);
  assert.match(text, /jguardrails-lab\//);
  assert.match(text, /nemo-bench\//);
  assert.match(text, /local\.db/);
  assert.match(text, /build\/output\.txt/);
  assert.match(text, /\.gradle\/cache\.bin/);
});

test('supports --self-test and the current repository passes a clean full scan', () => {
  const selfTest = spawnSync(process.execPath, [script, '--self-test'], {
    cwd: repoRoot,
    encoding: 'utf8',
  });
  assert.equal(selfTest.status, 0, output(selfTest));
  assert.match(output(selfTest), /self-test passed/i);

  const clean = spawnSync(process.execPath, [script, '--all'], {
    cwd: repoRoot,
    encoding: 'utf8',
  });
  assert.equal(clean.status, 0, output(clean));
});
