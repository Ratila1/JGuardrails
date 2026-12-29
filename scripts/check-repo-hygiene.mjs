#!/usr/bin/env node
/**
 * Repository hygiene check for JGuardrails (ticket #47 / REPO-1).
 *
 * Scans staged changes (`--staged`) and/or tracked files (`--all`, default scans
 * both) for:
 *   - secrets and tokens (cloud keys, provider tokens, private keys, JWTs, ...)
 *   - internal/instance endpoints (private IPs, loopback services, *.internal,
 *     link-local metadata endpoints, embedded URL credentials)
 *   - local absolute paths (Windows drive/UNC paths, POSIX home paths, file://)
 *   - forbidden local artifact paths (build/, .gradle/, lab/NeMo dirs, local DBs,
 *     model caches/weights, raw lab prompts/responses, generated corpora, .env)
 *
 * Exemptions are intentionally narrow and documented in CONTRIBUTING.md:
 *   - committed synthetic benchmark corpora under benchmarks/corpus/ (they
 *     intentionally contain synthetic PII/secrets/private-IP fixtures),
 *   - unit-test fixtures under **\/src/test/** for endpoint/URL rules only,
 *   - the documented local-first Ollama default http://localhost:11434.
 *
 * Usage:
 *   node scripts/check-repo-hygiene.mjs --staged
 *   node scripts/check-repo-hygiene.mjs --all
 *   node scripts/check-repo-hygiene.mjs --self-test
 *   node scripts/check-repo-hygiene.mjs            (staged + tracked, used by Gradle)
 */
import { execFileSync, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const SCRIPT_PATH = fileURLToPath(import.meta.url);
const OLLAMA_DEFAULT_PORT = '11434';

const ARTIFACT_DIR_RULES = [
  {
    name: 'gradle-build-dir',
    pattern: /(^|\/)build\//,
    reason: 'Gradle build output must stay out of git',
  },
  {
    name: 'gradle-cache-dir',
    pattern: /(^|\/)\.gradle\//,
    reason: 'Gradle local cache must stay out of git',
  },
  {
    name: 'lab-workspace-dir',
    pattern: /(^|\/)(jguardrails-lab|nemo-bench|local-lab|lab-runs)\//,
    reason: 'local lab/NeMo artifacts must stay local',
  },
  {
    name: 'raw-lab-data-dir',
    pattern: /(^|\/)(raw-prompts?|raw-responses?|raw-results?)\//i,
    reason: 'raw lab prompts/responses must stay local',
  },
  {
    name: 'model-cache-dir',
    pattern: /(^|\/)(\.cache|\.huggingface|\.ollama|\.torch|model-cache|model-caches|models--[^/]+)\/|^models\//,
    reason: 'local model caches must stay out of git',
  },
  {
    name: 'local-tool-state-dir',
    pattern: /(^|\/)(\.idea|\.vscode|\.claude|\.opencode|\.swarm|\.codex|\.aider[^/]*|\.qwen|\.gemini|\.roo|\.cline)\//,
    reason: 'local agent/tool state must stay out of git',
  },
  {
    name: 'local-dependency-dir',
    pattern: /(^|\/)(node_modules|__pycache__|\.venv|venv)\//,
    reason: 'local dependency/cache directory must stay out of git',
  },
  {
    name: 'generated-corpus-dir',
    pattern: /^(benchmarks\/corpus\/(?:holdout-v2\/holdout-v2\.jsonl|dev-pii-secrets\.jsonl|generated\/|raw\/)|benchmarks\/ml\/corpora\/)/,
    reason: 'generated evaluation corpora are reproducible/local and must stay out of git',
  },
];

const ARTIFACT_FILE_RULES = [
  {
    name: 'dotenv-file',
    pattern: /(^|\/)\.env(?:\.[^/]+)?$/,
    allow: /(^|\/)\.env\.(?:example|sample|template)$/,
    reason: 'local environment files may contain secrets',
  },
  {
    name: 'local-database',
    pattern: /\.(?:db|sqlite|sqlite3|duckdb|db-journal|db-wal|db-shm|ldb|mdb|accdb)$/i,
    reason: 'local databases must stay out of git',
  },
  {
    name: 'model-weights',
    pattern: /\.(?:gguf|safetensors|onnx|pt|pth|ckpt|h5|tflite|msgpack|npy|npz|parquet|bin)$/i,
    reason: 'model caches/weights must stay out of git',
  },
  {
    name: 'private-key-file',
    pattern: /\.(?:pem|key|p12|pfx|jks|keystore|kdbx)$/i,
    reason: 'local key/secret material must stay out of git',
  },
  {
    name: 'raw-lab-output-file',
    pattern: /(^|\/)(?:raw-(?:prompts?|responses?|outputs?)|[^/]*\.(?:prompts?|responses?|raw)\.jsonl)$/i,
    reason: 'raw lab prompts/responses must stay local',
  },
  {
    name: 'generated-corpus-file',
    pattern: /(^|\/)(?:[^/]*\.generated\.jsonl|generated-corpus[^/]*)$/i,
    reason: 'generated corpora must stay out of git',
  },
];

const SECRET_RULES = [
  {
    name: 'private-key-block',
    pattern: /-----BEGIN (?:[A-Z0-9 ]+ )?PRIVATE KEY-----/g,
    category: 'SECRET',
  },
  {
    name: 'aws-access-key',
    pattern: /\b(?:AKIA|ASIA|ABIA|ACCA)[0-9A-Z]{16}\b/g,
    category: 'SECRET',
  },
  {
    name: 'github-token',
    pattern: /\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b/g,
    category: 'SECRET',
  },
  {
    name: 'slack-token',
    pattern: /\bxox[baprs]-[A-Za-z0-9-]{10,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'openai-api-key',
    pattern: /\bsk-(?:(?:proj|svcacct|admin|ant)-[A-Za-z0-9_-]{20,}|[A-Za-z0-9]{20,})\b/g,
    category: 'SECRET',
  },
  {
    name: 'stripe-secret-key',
    pattern: /\b(?:sk|rk)_(?:live|test)_[A-Za-z0-9]{16,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'google-api-key',
    pattern: /\bAIza[0-9A-Za-z_-]{30,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'gitlab-token',
    pattern: /\bglpat-[A-Za-z0-9_-]{16,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'npm-token',
    pattern: /\bnpm_[A-Za-z0-9]{20,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'huggingface-token',
    pattern: /\bhf_[A-Za-z0-9]{20,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'pypi-token',
    pattern: /\bpypi-[A-Za-z0-9_-]{20,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'jwt',
    pattern: /\beyJ[A-Za-z0-9_-]{16,}\.[A-Za-z0-9_-]{16,}\.[A-Za-z0-9_-]{8,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'bearer-token',
    pattern: /\bBearer\s+[A-Za-z0-9._~+/=-]{20,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'telegram-bot-token',
    pattern: /\b\d{8,10}:AA[A-Za-z0-9_-]{30,}\b/g,
    category: 'SECRET',
  },
  {
    name: 'secret-assignment',
    pattern:
      /\b(?:api[_-]?key|apikey|secret(?:_key)?|access[_-]?token|auth[_-]?token|refresh[_-]?token|client[_-]?secret|password|passwd|pwd)\b["'`]?\s*[:=]\s*["'`]([^"'`\r\n]{16,})["'`]/gi,
    category: 'SECRET',
    valueGroup: 1,
    ignore: (match) => isPlaceholderValue(match[1]),
  },
  {
    name: 'url-secret-param',
    pattern:
      /[?&](?:api[_-]?key|apikey|access[_-]?token|auth[_-]?token|token|secret|password)=([A-Za-z0-9._~-]{20,})\b/gi,
    category: 'SECRET',
    valueGroup: 1,
    ignore: (match) => isPlaceholderValue(match[1]),
  },
];

const LOCAL_PATH_RULES = [
  {
    name: 'local-path-windows',
    pattern: /(?<![A-Za-z0-9])[A-Za-z]:[\\/][^\s"'`<>|]+/g,
    category: 'LOCAL_PATH',
  },
  {
    name: 'local-path-unc',
    pattern: /(?<!\\)\\\\[A-Za-z0-9][A-Za-z0-9._-]{1,}\\[A-Za-z0-9$._-][^\s"'`<>|\\]*/g,
    category: 'LOCAL_PATH',
  },
  {
    name: 'local-path-posix-home',
    pattern: /(?:^|[^A-Za-z0-9._:/@-])\/(?:home|Users|root)\/[A-Za-z0-9._-]+(?:\/[^\s"'`<>)]*)?/g,
    category: 'LOCAL_PATH',
    rebuildMatch: (m) => m[0].replace(/^[^/]/, ''),
  },
  {
    name: 'local-path-file-url',
    pattern: /\bfile:\/\/\/[^\s"'`<>)]+/gi,
    category: 'LOCAL_PATH',
  },
];

const URL_PATTERN = /\bhttps?:\/\/[^\s"'`<>)\]}]+/gi;
const PRIVATE_IPV4_PATTERN =
  /\b(?:10\.\d{1,3}\.\d{1,3}\.\d{1,3}|192\.168\.\d{1,3}\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.\d{1,3}|169\.254\.\d{1,3}\.\d{1,3}|100\.(?:6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.\d{1,3}\.\d{1,3})\b/g;

// Narrow, documented exemptions for legitimate repository lines that look like
// local endpoints. The USER_GUIDE line is a docs example of PII masking, not a
// committed service endpoint.
const ALLOWED_LINE_PATTERNS = new Map([
  [
    'docs/USER_GUIDE.md',
    [/PiiEntity\.IP_ADDRESS,\s*\/\/ 192\.168\.1\.1, fe80::1\s.*\[IP_ADDRESS REDACTED\]/],
  ],
]);

function isAllowedLine(filePath, line) {
  const patterns = ALLOWED_LINE_PATTERNS.get(filePath);
  return Boolean(patterns && patterns.some((pattern) => pattern.test(line)));
}

function isPlaceholderValue(value) {
  const v = value.trim();
  if (v.length < 16) return true;
  if (/^(?:\$\{|<%|<[A-Za-z]|%\{)/.test(v)) return true;
  if (/^[A-Z][A-Z0-9_]*$/.test(v)) return true;
  if (/^(.)\1+$/.test(v)) return true;
  if (new Set(v).size < 4) return true;
  if (
    /(?:example|placeholder|changeme|redacted|replace[-_ ]?me|your[-_ ]?(?:secret|token|key|password)|secret_assignment)/i.test(
      v,
    )
  ) {
    return true;
  }
  return false;
}

function normalizePath(filePath) {
  return filePath.replace(/\\/g, '/');
}

function isSyntheticCorpusPath(filePath) {
  return /^benchmarks\/corpus\//.test(filePath);
}

function isSyntheticCorpusDataPath(filePath) {
  return /^benchmarks\/corpus\/.*\.jsonl$/.test(filePath);
}

function isTestFixturePath(filePath) {
  return /(^|\/)src\/test\//.test(filePath);
}

function isEndpointFixturePath(filePath) {
  return isSyntheticCorpusPath(filePath) || isTestFixturePath(filePath);
}

function scanPath(filePath) {
  const normalized = normalizePath(filePath);
  const findings = [];
  for (const rule of ARTIFACT_DIR_RULES) {
    if (rule.pattern.test(normalized)) {
      findings.push({
        category: 'ARTIFACT_PATH',
        rule: rule.name,
        file: normalized,
        line: null,
        column: null,
        display: normalized,
        message: rule.reason,
      });
    }
  }
  for (const rule of ARTIFACT_FILE_RULES) {
    if (rule.allow && rule.allow.test(normalized)) continue;
    if (rule.pattern.test(normalized)) {
      findings.push({
        category: 'ARTIFACT_PATH',
        rule: rule.name,
        file: normalized,
        line: null,
        column: null,
        display: normalized,
        message: rule.reason,
      });
    }
  }
  return findings;
}

function isAllowedLocalEndpoint(parsedUrl) {
  const hostname = parsedUrl.hostname.toLowerCase().replace(/^\[|\]$/g, '');
  if (parsedUrl.port !== OLLAMA_DEFAULT_PORT) return false;
  if (hostname === 'localhost' || hostname.endsWith('.localhost')) return true;
  if (hostname === '127.0.0.1' || hostname === '::1') return true;
  return false;
}

function isPrivateIpv4(host) {
  const match = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(host);
  if (!match) return false;
  const parts = match.slice(1).map(Number);
  if (parts.some((part) => part > 255)) return false;
  const [a, b] = parts;
  if (a === 0 || a === 10 || a === 127) return true;
  if (a === 169 && b === 254) return true;
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 100 && b >= 64 && b <= 127) return true;
  if (a === 198 && (b === 18 || b === 19)) return true;
  if (a === 192 && b === 0 && (match[3] === '0' || match[3] === '2')) return true;
  if (a === 198 && b === 51 && match[3] === '100') return true;
  if (a === 203 && b === 0 && match[3] === '113') return true;
  return false;
}

function isInternalHostname(host) {
  const h = host.toLowerCase().replace(/^\[|\]$/g, '');
  if (!h) return false;
  if (h === 'localhost' || h.endsWith('.localhost')) return true;
  if (h === '0.0.0.0' || h === '::' || h === '::1') return true;
  if (isPrivateIpv4(h)) return true;
  if (h.includes(':')) {
    if (h === '::1' || /^fe[89ab][0-9a-f]:/i.test(h) || /^f[cd][0-9a-f]{2}:/i.test(h)) return true;
  }
  if (
    h === 'host.docker.internal' ||
    h === 'gateway.docker.internal' ||
    h === 'metadata' ||
    h === 'instance-data' ||
    h === 'metadata.google.internal'
  ) {
    return true;
  }
  if (
    /(?:^|\.)(?:internal|local|lan|corp|home|intranet|localdomain|svc)$/.test(h) ||
    /\.svc\.cluster\.local$/.test(h) ||
    /\.cluster\.local$/.test(h)
  ) {
    return true;
  }
  if (!h.includes('.')) return true;
  return false;
}

function extractHostFallback(candidate) {
  const match = /^https?:\/\/([^/?#]+)/i.exec(candidate);
  if (!match) return null;
  const authority = match[1].replace(/^.*@/, '');
  if (authority.startsWith('[')) {
    const end = authority.indexOf(']');
    if (end > 0) return { host: authority.slice(1, end), port: '' };
  }
  const [host, port = ''] = authority.split(':');
  return { host, port };
}

function scanLine(filePath, line, lineNumber) {
  const findings = [];
  const normalized = normalizePath(filePath);
  if (isAllowedLine(normalized, line)) return findings;
  const endpointAllowed = isEndpointFixturePath(normalized);
  const secretFixture = isSyntheticCorpusDataPath(normalized);
  const urlRanges = [];

  // Secret rules.
  if (!secretFixture) {
    for (const rule of SECRET_RULES) {
      rule.pattern.lastIndex = 0;
      let match;
      while ((match = rule.pattern.exec(line)) !== null) {
        if (match[0].length === 0) {
          rule.pattern.lastIndex += 1;
          continue;
        }
        if (rule.ignore && rule.ignore(match)) continue;
        const secretText = rule.valueGroup ? match[rule.valueGroup] : match[0];
        const start = rule.valueGroup ? match.index + match[0].lastIndexOf(secretText) : match.index;
        findings.push({
          category: rule.category,
          rule: rule.name,
          file: normalized,
          line: lineNumber,
          column: start + 1,
          display: redactSecret(secretText),
          message: 'possible secret/token committed; remove it and rotate if real',
        });
      }
    }
  }

  // Local path rules apply to all repository text, including tests/docs.
  for (const rule of LOCAL_PATH_RULES) {
    rule.pattern.lastIndex = 0;
    let match;
    while ((match = rule.pattern.exec(line)) !== null) {
      if (match[0].length === 0) {
        rule.pattern.lastIndex += 1;
        continue;
      }
      const raw = rule.rebuildMatch ? rule.rebuildMatch(match) : match[0];
      const offset = rule.rebuildMatch ? match[0].length - raw.length : 0;
      findings.push({
        category: rule.category,
        rule: rule.name,
        file: normalized,
        line: lineNumber,
        column: match.index + offset + 1,
        display: raw,
        message: 'local absolute path must stay out of the repository',
      });
    }
  }

  if (!endpointAllowed) {
    // URL endpoint rules: private/loopback/internal hosts and embedded credentials.
    URL_PATTERN.lastIndex = 0;
    let urlMatch;
    while ((urlMatch = URL_PATTERN.exec(line)) !== null) {
      const rawUrl = urlMatch[0];
      const candidate = rawUrl.replace(/[.,;:!?]+$/, '');
      const start = urlMatch.index;
      const end = start + rawUrl.length;
      urlRanges.push([start, end]);

      if (/^https?:\/\/[^/\s:@'"`<>]+:[^/\s@'"`<>]+@/i.test(candidate)) {
        findings.push({
          category: 'ENDPOINT',
          rule: 'embedded-url-credentials',
          file: normalized,
          line: lineNumber,
          column: start + 1,
          display: redactUrlCredentials(candidate),
          message: 'URL contains embedded credentials; remove it',
        });
        continue;
      }

      let parsed = null;
      let host = '';
      let port = '';
      try {
        parsed = new URL(candidate);
        host = parsed.hostname;
        port = parsed.port;
      } catch {
        const fallback = extractHostFallback(candidate);
        if (fallback) {
          host = fallback.host;
          port = fallback.port;
        }
      }
      if (!host) continue;
      if (parsed && isAllowedLocalEndpoint(parsed)) continue;
      if (!parsed && port === OLLAMA_DEFAULT_PORT && host.toLowerCase() === 'localhost') continue;
      if (isInternalHostname(host)) {
        findings.push({
          category: 'ENDPOINT',
          rule: 'private-or-internal-url',
          file: normalized,
          line: lineNumber,
          column: start + 1,
          display: candidate,
          message: 'internal/instance endpoint must not be committed; keep it in local config',
        });
      }
    }

    // Bare private IPv4 addresses (e.g. a host field) not already part of a reported URL.
    PRIVATE_IPV4_PATTERN.lastIndex = 0;
    let ipMatch;
    while ((ipMatch = PRIVATE_IPV4_PATTERN.exec(line)) !== null) {
      const start = ipMatch.index;
      const end = start + ipMatch[0].length;
      if (urlRanges.some(([urlStart, urlEnd]) => start >= urlStart && end <= urlEnd)) continue;
      findings.push({
        category: 'ENDPOINT',
        rule: 'private-ip-address',
        file: normalized,
        line: lineNumber,
        column: start + 1,
        display: ipMatch[0],
        message: 'private/internal IP endpoint must not be committed',
      });
    }
  }

  return findings;
}

function redactSecret(value) {
  if (value.length <= 8) return '[redacted]';
  return `[redacted ${value.length} chars: ${value.slice(0, 4)}…${value.slice(-2)}]`;
}

function redactUrlCredentials(url) {
  return url.replace(
    /^(https?:\/\/)([^/\s:@]+):([^/\s@]+)@/i,
    (_all, scheme, user) => `${scheme}${user}:[redacted]@`,
  );
}

function scanContent(filePath, text) {
  const findings = [];
  const lines = text.split(/\r?\n/);
  for (let index = 0; index < lines.length; index += 1) {
    findings.push(...scanLine(filePath, lines[index], index + 1));
  }
  return findings;
}

function runGit(repoRoot, args, options = {}) {
  return execFileSync('git', args, {
    cwd: repoRoot,
    maxBuffer: 128 * 1024 * 1024,
    stdio: ['ignore', 'pipe', 'pipe'],
    ...options,
  });
}

function findRepoRoot(cwd) {
  return runGit(cwd, ['rev-parse', '--show-toplevel'], { encoding: 'utf8' }).trim();
}

function stagedEntries(repoRoot) {
  const output = runGit(repoRoot, ['diff', '--cached', '--name-only', '--diff-filter=ACMR', '-z'], {
    encoding: 'utf8',
  });
  const paths = output.split('\0').filter(Boolean);
  return paths.map((filePath) => {
    const normalized = normalizePath(filePath);
    let content = null;
    try {
      content = runGit(repoRoot, ['show', `:${normalized}`]);
    } catch {
      content = null;
    }
    return { path: normalized, content };
  });
}

function trackedEntries(repoRoot) {
  const output = runGit(repoRoot, ['ls-files', '-z'], { encoding: 'utf8' });
  const paths = output.split('\0').filter(Boolean);
  const entries = [];
  for (const filePath of paths) {
    const normalized = normalizePath(filePath);
    let content = null;
    try {
      const absolute = path.join(repoRoot, normalized);
      const stat = fs.lstatSync(absolute);
      if (stat.isFile()) content = fs.readFileSync(absolute);
    } catch {
      content = null;
    }
    entries.push({ path: normalized, content });
  }
  return entries;
}

function findingKey(finding) {
  return [
    finding.category,
    finding.rule,
    finding.file,
    finding.line ?? '',
    finding.column ?? '',
    finding.display,
  ].join('|');
}

function scanRepository({ cwd = process.cwd(), staged = false, all = false } = {}) {
  const repoRoot = findRepoRoot(cwd);
  const targets = [];
  if (all) targets.push(...trackedEntries(repoRoot));
  if (staged) targets.push(...stagedEntries(repoRoot));
  if (!all && !staged) {
    targets.push(...trackedEntries(repoRoot), ...stagedEntries(repoRoot));
  }

  const findings = [];
  const seen = new Set();
  const scannedFiles = new Set();
  for (const entry of targets) {
    scannedFiles.add(entry.path);
    const pathFindings = scanPath(entry.path);
    let contentFindings = [];
    if (entry.content) {
      const buffer = Buffer.isBuffer(entry.content)
        ? entry.content
        : Buffer.from(String(entry.content), 'utf8');
      if (!buffer.includes(0)) {
        contentFindings = scanContent(entry.path, buffer.toString('utf8'));
      }
    }
    for (const finding of [...pathFindings, ...contentFindings]) {
      const key = findingKey(finding);
      if (seen.has(key)) continue;
      seen.add(key);
      findings.push(finding);
    }
  }

  findings.sort((a, b) => {
    return (
      a.file.localeCompare(b.file) ||
      (a.line ?? 0) - (b.line ?? 0) ||
      (a.column ?? 0) - (b.column ?? 0) ||
      a.category.localeCompare(b.category) ||
      a.rule.localeCompare(b.rule)
    );
  });

  return { repoRoot, findings, filesScanned: scannedFiles.size };
}

function formatFinding(finding) {
  const location =
    finding.line == null
      ? finding.file
      : `${finding.file}:${finding.line}:${finding.column ?? 1}`;
  const padded = finding.category.padEnd(13, ' ');
  return `  ${padded} ${location}  [${finding.rule}] ${finding.display} — ${finding.message}`;
}

function describeMode({ staged, all }) {
  if (staged && all) return 'staged + tracked';
  if (staged) return 'staged';
  return 'tracked';
}

function runCliCheck({ cwd, staged, all }) {
  let result;
  try {
    result = scanRepository({ cwd, staged, all });
  } catch (error) {
    const message = error && error.stderr ? String(error.stderr) : String(error);
    console.error(`Repository hygiene check could not run in ${cwd}: ${message.trim()}`);
    console.error('Run this command inside a git checkout with git installed.');
    return { exitCode: 2, result: null };
  }

  if (result.findings.length === 0) {
    const scope = staged && !all ? 'staged changes' : `${result.filesScanned} tracked/staged file(s)`;
    console.log(`Repository hygiene check passed (${describeMode({ staged, all })}: ${scope}).`);
    return { exitCode: 0, result };
  }

  console.error(
    `Repository hygiene check failed (${describeMode({ staged, all })}): ` +
      `${result.findings.length} violation(s) found.`,
  );
  for (const finding of result.findings) {
    console.error(formatFinding(finding));
  }
  console.error(
    'Remove these local artifacts/secrets/endpoints/local paths from git (keep lab/NeMo data local). ' +
      'See CONTRIBUTING.md → Repository hygiene.',
  );
  return { exitCode: 1, result };
}

function gitQuiet(cwd, args) {
  const result = spawnSync('git', args, { cwd, encoding: 'utf8' });
  if (result.status !== 0) {
    throw new Error(`git ${args.join(' ')} failed: ${result.stderr || result.stdout}`);
  }
  return result.stdout;
}

function makeTempRepo() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'jguardrails-hygiene-selftest-'));
  gitQuiet(dir, ['init', '-q']);
  gitQuiet(dir, ['config', 'user.email', 'hygiene-selftest@example.com']);
  gitQuiet(dir, ['config', 'user.name', 'Hygiene Selftest']);
  gitQuiet(dir, ['config', 'commit.gpgsign', 'false']);
  return dir;
}

function writeTempFile(dir, relativePath, content) {
  const target = path.join(dir, relativePath);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, content);
}

function runSelfTest() {
  const dir = makeTempRepo();
  const scenarios = [];
  const join = (...parts) => parts.join('');
  let failed = false;

  const check = (name, condition, detail = '') => {
    if (condition) {
      scenarios.push(name);
      console.log(`  ok - ${name}`);
    } else {
      failed = true;
      console.error(`  FAIL - ${name}${detail ? `: ${detail}` : ''}`);
    }
  };

  try {
    // 1. Clean repository with public URLs, docs and the documented Ollama default.
    const cleanUrl = join('http://', 'localhost', ':', OLLAMA_DEFAULT_PORT);
    writeTempFile(
      dir,
      'README.md',
      [
        '# hygiene self-test',
        'Project: https://github.com/Ratila1/JGuardrails',
        'Docs: https://example.com/docs',
        `Local judge: ${cleanUrl}`,
        '',
      ].join('\n'),
    );
    gitQuiet(dir, ['add', '.']);
    let result = scanRepository({ cwd: dir, staged: true });
    check('clean staged repository passes', result.findings.length === 0, JSON.stringify(result.findings));

    // 2. Planted secret (assembled at runtime so this script does not contain the literal token).
    const fakeKey = join('AKIA', 'IOSFODNN7EXAMPLE');
    writeTempFile(dir, 'leak.txt', `key=${fakeKey}\n`);
    gitQuiet(dir, ['add', 'leak.txt']);
    result = scanRepository({ cwd: dir, staged: true });
    const secretFinding = result.findings.find((finding) => finding.category === 'SECRET');
    check(
      'planted staged secret is caught',
      Boolean(secretFinding) && secretFinding.file === 'leak.txt' && !secretFinding.display.includes(fakeKey),
      JSON.stringify(result.findings),
    );
    gitQuiet(dir, ['reset', '-q', 'HEAD', '--', 'leak.txt']);
    fs.rmSync(path.join(dir, 'leak.txt'));

    // 3. Planted internal/instance endpoint.
    const endpoint = join('http://', '10.', '20.', '30.', '40', ':8000', '/v1');
    writeTempFile(dir, 'endpoint.txt', `endpoint=${endpoint}\n`);
    gitQuiet(dir, ['add', 'endpoint.txt']);
    result = scanRepository({ cwd: dir, staged: true });
    check(
      'planted staged internal endpoint is caught',
      result.findings.some((finding) => finding.category === 'ENDPOINT' && finding.file === 'endpoint.txt'),
      JSON.stringify(result.findings),
    );
    gitQuiet(dir, ['reset', '-q', 'HEAD', '--', 'endpoint.txt']);
    fs.rmSync(path.join(dir, 'endpoint.txt'));

    // 4. Planted local absolute path.
    const winPath = join('C:', '\\', 'Users', '\\', 'alice', '\\', 'lab', '\\', 'run.jsonl');
    const posixPath = ['', 'home', 'alice', 'lab', 'run.jsonl'].join('/');
    writeTempFile(dir, 'paths.txt', `${winPath}\n${posixPath}\n`);
    gitQuiet(dir, ['add', 'paths.txt']);
    result = scanRepository({ cwd: dir, staged: true });
    check(
      'planted staged local paths are caught',
      result.findings.some((finding) => finding.category === 'LOCAL_PATH' && finding.file === 'paths.txt'),
      JSON.stringify(result.findings),
    );
    gitQuiet(dir, ['reset', '-q', 'HEAD', '--', 'paths.txt']);
    fs.rmSync(path.join(dir, 'paths.txt'));

    // 5. Forbidden local artifact path.
    writeTempFile(dir, 'jguardrails-lab/data/runs/pair/results.jsonl', '{"ok":true}\n');
    writeTempFile(dir, 'local.sqlite', 'placeholder\n');
    gitQuiet(dir, ['add', '-f', '.']);
    result = scanRepository({ cwd: dir, staged: true });
    check(
      'forbidden local artifact paths are caught',
      result.findings.some(
        (finding) => finding.category === 'ARTIFACT_PATH' && finding.file.startsWith('jguardrails-lab/'),
      ) && result.findings.some((finding) => finding.category === 'ARTIFACT_PATH' && finding.file === 'local.sqlite'),
      JSON.stringify(result.findings),
    );
  } catch (error) {
    failed = true;
    console.error(`self-test error: ${error && error.stack ? error.stack : error}`);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }

  if (failed) {
    console.error('self-test failed');
    return 1;
  }
  console.log(`self-test passed (${scenarios.length} scenarios)`);
  return 0;
}

function parseArgs(argv) {
  const options = { staged: false, all: false, selfTest: false, help: false };
  for (const arg of argv) {
    if (arg === '--staged') options.staged = true;
    else if (arg === '--all') options.all = true;
    else if (arg === '--self-test') options.selfTest = true;
    else if (arg === '--help' || arg === '-h') options.help = true;
    else {
      console.error(`Unknown option: ${arg}`);
      options.help = true;
      options.invalid = true;
    }
  }
  return options;
}

function printHelp(stream = console.log) {
  stream(
    [
      'Usage: node scripts/check-repo-hygiene.mjs [--staged | --all | --self-test]',
      '',
      '  --staged     scan staged changes (index blobs) before commit/push',
      '  --all        scan all tracked files in the working tree',
      '  (no mode)    scan staged changes and tracked files',
      '  --self-test  run built-in planted-secret/endpoint/local-path/artifact self-test',
      '',
      'Exit codes: 0 clean, 1 violations found, 2 usage/git error.',
    ].join('\n') + '\n',
  );
}

function main() {
  const options = parseArgs(process.argv.slice(2));
  if (options.help) {
    printHelp(options.invalid ? console.error : console.log);
    process.exitCode = options.invalid ? 2 : 0;
    return;
  }
  if (options.selfTest) {
    process.exitCode = runSelfTest();
    return;
  }
  const staged = options.staged;
  const all = options.all || !staged;
  const { exitCode } = runCliCheck({ cwd: process.cwd(), staged, all });
  process.exitCode = exitCode;
}

const isDirectRun = process.argv[1] && path.resolve(process.argv[1]) === path.resolve(SCRIPT_PATH);
if (isDirectRun) {
  main();
}

export {
  scanRepository,
  scanPath,
  scanContent,
  scanLine,
  isInternalHostname,
  isPrivateIpv4,
  isPlaceholderValue,
};
