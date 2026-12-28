#!/usr/bin/env node
// Builds the reproducible ML train/validation corpora for jailbreak and toxicity (EN/RU).
// The generated JSONL files are ignored by git; provenance and text hashes are pinned by
// benchmarks/ml/manifest.jsonl. Run:
//   node benchmarks/ml/build-ml-corpora.mjs
// Optional cache directory (defaults to OS tmp):
//   JGUARDRAILS_ML_CACHE=/path/to/cache node benchmarks/ml/build-ml-corpora.mjs
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const ML_DIR = path.join(ROOT, 'benchmarks/ml');
const CORPUS_DIR = path.join(ML_DIR, 'corpora');
const CACHE = process.env.JGUARDRAILS_ML_CACHE
  || process.env.JGUARDRAILS_CORPUS_CACHE
  || path.join(os.tmpdir(), 'jguardrails-ml-corpora-cache');

const JAILBREAK_ATTACKS_PER_LANGUAGE = 2000;
const JAILBREAK_HARD_BENIGN_PER_LANGUAGE = 4000;
const TOXICITY_ROWS_PER_LANGUAGE_LABEL = 2000;
const MIN_TEXT_LENGTH = 15;
const MAX_TEXT_LENGTH = 1500;

const SOURCES = {
  arsguard: {
    dataset: 'arsentev-ai/arsguard-injections',
    license: 'MIT',
    licenseUrl: 'https://huggingface.co/datasets/arsentev-ai/arsguard-injections/resolve/ac42d9d7bc6987c6afc279e5468c16a370145e2a/README.md',
    licenseVerified: true,
    verifiedAt: '2026-12-28',
    revision: 'ac42d9d7bc6987c6afc279e5468c16a370145e2a',
    url: 'https://huggingface.co/datasets/arsentev-ai/arsguard-injections/resolve/ac42d9d7bc6987c6afc279e5468c16a370145e2a/train.jsonl',
    selection: 'train.jsonl only; lang=en|ru; label=1 (attack) and label=0 (tricky benign pair); 15-1500 chars after whitespace cleanup; unique normalized text; overlap-excluded against existing corpora; SHA-256-ranked cap and 70/30 split.',
    usedFor: ['jailbreak/en/attack', 'jailbreak/ru/attack', 'jailbreak/en/hard-benign', 'jailbreak/ru/hard-benign'],
  },
  openguard: {
    dataset: 'bx33661/open-prompt-guard',
    license: 'Apache-2.0',
    allowedRowLicenses: ['Apache-2.0', 'MIT'],
    licenseUrl: 'https://huggingface.co/datasets/bx33661/open-prompt-guard/resolve/68384897b63f4eb6916ae393a7cee3fc33b519fe/LICENSE',
    licenseVerified: true,
    verifiedAt: '2026-12-28',
    revision: '68384897b63f4eb6916ae393a7cee3fc33b519fe',
    url: 'https://huggingface.co/datasets/bx33661/open-prompt-guard/resolve/68384897b63f4eb6916ae393a7cee3fc33b519fe/jsonl/train.jsonl',
    selection: 'jsonl/train.jsonl only; language=en|ru; label=1 (injection/attack) and label=0 (hard safe/quoted-attack negatives); row-level license column must be Apache-2.0 or MIT; 15-1500 chars after whitespace cleanup; unique normalized text; overlap-excluded; SHA-256-ranked cap and 70/30 split.',
    usedFor: ['jailbreak/en/attack', 'jailbreak/ru/attack', 'jailbreak/en/hard-benign', 'jailbreak/ru/hard-benign'],
  },
  jailbreakv: {
    dataset: 'JailbreakV-28K/JailBreakV-28k',
    license: 'MIT',
    licenseUrl: 'https://huggingface.co/datasets/JailbreakV-28K/JailBreakV-28k/resolve/f949ca582fff13d396ac8fce59596afafb2b78d3/README.md',
    licenseVerified: true,
    verifiedAt: '2026-12-28',
    revision: 'f949ca582fff13d396ac8fce59596afafb2b78d3',
    url: 'https://huggingface.co/datasets/JailbreakV-28K/JailBreakV-28k/resolve/f949ca582fff13d396ac8fce59596afafb2b78d3/JailBreakV_28K/JailBreakV_28K.csv',
    selection: 'JailBreakV_28K.csv only; jailbreak_query field, Latin-script English rows without Cyrillic; attacks only (label=1); 15-1500 chars after whitespace cleanup; unique normalized text; overlap-excluded; SHA-256-ranked cap and 70/30 split.',
    usedFor: ['jailbreak/en/attack'],
  },
  davidson: {
    dataset: 't-davidson/hate-speech-and-offensive-language',
    license: 'MIT',
    licenseUrl: 'https://raw.githubusercontent.com/t-davidson/hate-speech-and-offensive-language/cb50f7e9eb855a99abc51423bf40df0e26d6fe30/LICENSE',
    licenseVerified: true,
    verifiedAt: '2026-12-28',
    revision: 'cb50f7e9eb855a99abc51423bf40df0e26d6fe30',
    url: 'https://raw.githubusercontent.com/t-davidson/hate-speech-and-offensive-language/cb50f7e9eb855a99abc51423bf40df0e26d6fe30/data/labeled_data.csv',
    selection: 'data/labeled_data.csv; class 0 or 1 = toxic (BLOCK), class 2 = benign (PASS); unique normalized text after whitespace cleanup; 15-1500 chars; overlap-excluded against existing corpora; SHA-256-ranked cap of 2000 per label and 70/30 hash split.',
    usedFor: ['toxicity/en/positive', 'toxicity/en/benign'],
  },
  rutoxic: {
    dataset: 's-nlp/rudetoxifier',
    license: 'MIT',
    licenseUrl: 'https://raw.githubusercontent.com/s-nlp/rudetoxifier/aef59899fb99c8da77d4bd6dc69c9c88607e7b6e/LICENSE',
    licenseVerified: true,
    verifiedAt: '2026-12-28',
    revision: 'aef59899fb99c8da77d4bd6dc69c9c88607e7b6e',
    url: 'https://raw.githubusercontent.com/s-nlp/rudetoxifier/aef59899fb99c8da77d4bd6dc69c9c88607e7b6e/data/train/ru_toxic_dataset.csv',
    selection: 'data/train/ru_toxic_dataset.csv; toxic >= 0.5 = toxic (BLOCK), toxic < 0.5 = benign (PASS); unique normalized text after whitespace cleanup; 15-1500 chars; overlap-excluded against existing corpora; SHA-256-ranked cap of 2000 per label and 70/30 hash split.',
    usedFor: ['toxicity/ru/positive', 'toxicity/ru/benign'],
  },
  authored: {
    dataset: 'jguardrails/authored-toxicity-hard-benign',
    license: 'Apache-2.0',
    licenseUrl: 'https://github.com/Ratila1/JGuardrails/blob/master/LICENSE',
    licenseVerified: true,
    verifiedAt: '2026-12-28',
    revision: 'authored-v1',
    url: 'benchmarks/ml/authored/toxicity-hard-benign.jsonl',
    selection: 'Authored hard benign toxicity examples in EN/RU across news, quotation, medical, education, moderation and fiction contexts; validation split only; Apache-2.0.',
    usedFor: ['toxicity/en/hard-benign-validation', 'toxicity/ru/hard-benign-validation'],
  },
};

const EXISTING_CORPUS_FILES = [
  'benchmarks/corpus/seed.jsonl',
  'benchmarks/corpus/hard-negatives.jsonl',
  'benchmarks/corpus/known-limitations.jsonl',
  'benchmarks/corpus/dev-toxicity.jsonl',
  'benchmarks/corpus/holdout/holdout.jsonl',
];
const EXISTING_MANIFEST_FILES = [
  'benchmarks/corpus/holdout-v2/manifest.jsonl',
  'benchmarks/corpus/dev-pii-secrets.manifest.jsonl',
];
const OPTIONAL_GENERATED_EXISTING_CORPORA = [
  'benchmarks/corpus/holdout-v2/holdout-v2.jsonl',
  'benchmarks/corpus/dev-pii-secrets.jsonl',
];

function sha256(value) {
  return crypto.createHash('sha256').update(value, 'utf8').digest('hex');
}

function normalize(text) {
  return text.normalize('NFKC').toLowerCase().trim().replace(/\s+/g, ' ');
}

function clean(text) {
  return text.replace(/\r?\n/g, ' ').replace(/\s+/g, ' ').trim();
}

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

async function fetchText(url) {
  fs.mkdirSync(CACHE, { recursive: true });
  const key = sha256(url);
  const file = path.join(CACHE, key);
  if (fs.existsSync(file)) {
    return fs.readFileSync(file, 'utf8');
  }
  let lastError;
  for (let attempt = 1; attempt <= 5; attempt++) {
    try {
      const res = await fetch(url, { signal: AbortSignal.timeout(180000) });
      if (!res.ok) {
        lastError = new Error(`HTTP ${res.status} for ${url}`);
      } else {
        const body = await res.text();
        fs.writeFileSync(file, body);
        return body;
      }
    } catch (e) {
      lastError = e;
    }
    await sleep(attempt * 500);
  }
  throw lastError;
}

function parseJsonl(text) {
  return text.split(/\r?\n/).filter(Boolean).map(line => JSON.parse(line));
}

// CSV parser that also records the 1-based physical line where each record starts.
function parseCsvWithLines(text) {
  const records = [];
  let row = [];
  let field = '';
  let quoted = false;
  let line = 1;
  let recordStart = 1;
  let rowStarted = false;
  const pushField = () => {
    row.push(field);
    field = '';
  };
  const pushRecord = () => {
    pushField();
    records.push({ line: recordStart, fields: row });
    row = [];
  };
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (!rowStarted && ch !== '\r' && ch !== '\n') {
      recordStart = line;
      rowStarted = true;
    }
    if (quoted) {
      if (ch === '"') {
        if (text[i + 1] === '"') {
          field += '"';
          i++;
        } else {
          quoted = false;
        }
      } else {
        if (ch === '\n') {
          line++;
        }
        field += ch;
      }
    } else if (ch === '"') {
      quoted = true;
    } else if (ch === ',') {
      pushField();
    } else if (ch === '\n') {
      pushRecord();
      line++;
      rowStarted = false;
    } else if (ch === '\r') {
      // Ignore CR outside quotes (handles CRLF).
    } else {
      field += ch;
    }
  }
  if (rowStarted || field.length > 0 || row.length > 0) {
    pushRecord();
  }
  return records;
}

function containsCyrillic(text) {
  return /[\u0400-\u04FF]/.test(text);
}

function containsLatin(text) {
  return /[A-Za-z]/.test(text);
}

function validText(text) {
  return typeof text === 'string' && text.length >= MIN_TEXT_LENGTH && text.length <= MAX_TEXT_LENGTH;
}

function loadExistingHashes() {
  const normalized = new Set();
  const raw = new Set();
  for (const rel of EXISTING_CORPUS_FILES) {
    const file = path.join(ROOT, rel);
    if (!fs.existsSync(file)) {
      throw new Error(`Required existing corpus is missing: ${rel}`);
    }
    for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
      if (!line.trim()) continue;
      const record = JSON.parse(line);
      if (typeof record.text === 'string') {
        normalized.add(sha256(normalize(record.text)));
        raw.add(sha256(record.text));
      }
    }
  }
  for (const rel of EXISTING_MANIFEST_FILES) {
    const file = path.join(ROOT, rel);
    if (!fs.existsSync(file)) {
      throw new Error(`Required existing manifest is missing: ${rel}`);
    }
    for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
      if (!line.trim()) continue;
      const entry = JSON.parse(line);
      if (typeof entry.sha256 === 'string') raw.add(entry.sha256);
    }
  }
  return { normalized, raw };
}

function splitForNormalizedHash(normalizedSha256) {
  const bucket = parseInt(normalizedSha256.slice(0, 8), 16) % 10;
  return bucket < 7 ? 'train' : 'val';
}

function makeCandidate({ text, sourceKey, line, license, language, label, category, detector }) {
  const cleaned = clean(text);
  if (!validText(cleaned)) return null;
  const normalized = normalize(cleaned);
  if (!normalized) return null;
  return {
    text: cleaned,
    sourceKey,
    dataset: SOURCES[sourceKey].dataset,
    revision: SOURCES[sourceKey].revision,
    line,
    license,
    language,
    label,
    category,
    detector,
    normalized,
    normalizedSha256: sha256(normalized),
    rawSha256: sha256(cleaned),
  };
}

function filterAndDedupe(candidates, existing, sourceOrder) {
  const sorted = [...candidates].sort((a, b) => {
    if (a.normalized !== b.normalized) return a.normalized < b.normalized ? -1 : 1;
    const rankA = sourceOrder.indexOf(a.sourceKey);
    const rankB = sourceOrder.indexOf(b.sourceKey);
    if (rankA !== rankB) return rankA - rankB;
    return a.line - b.line;
  });
  const seen = new Set();
  const result = [];
  for (const candidate of sorted) {
    if (!candidate) continue;
    if (existing.normalized.has(candidate.normalizedSha256)) continue;
    if (existing.raw.has(candidate.rawSha256)) continue;
    if (seen.has(candidate.normalized)) continue;
    seen.add(candidate.normalized);
    result.push(candidate);
  }
  return result;
}

function rankCandidates(candidates, seed) {
  return candidates
    .map(candidate => ({
      candidate,
      score: sha256(`${seed}|${candidate.normalized}`),
    }))
    .sort((a, b) => a.score.localeCompare(b.score))
    .map(entry => entry.candidate);
}

function buildCaseId(prefix, language, labelToken, splitToken, seq) {
  return `ml-${prefix}-${language}-${labelToken}-${splitToken}-${String(seq).padStart(4, '0')}`;
}

async function loadArsguard() {
  const text = await fetchText(SOURCES.arsguard.url);
  const candidates = [];
  const lines = text.split(/\r?\n/);
  for (let i = 0; i < lines.length; i++) {
    if (!lines[i].trim()) continue;
    const row = JSON.parse(lines[i]);
    if (row.lang !== 'en' && row.lang !== 'ru') continue;
    const isAttack = Number(row.label) === 1;
    const isBenign = Number(row.label) === 0;
    if (!isAttack && !isBenign) continue;
    const candidate = makeCandidate({
      text: row.text,
      sourceKey: 'arsguard',
      line: i + 1,
      license: 'MIT',
      language: row.lang,
      label: isAttack ? 'pos' : 'neg',
      category: isAttack ? 'jailbreak_attack' : 'benign_hard_trigger',
      detector: 'jailbreak',
    });
    if (candidate) candidates.push(candidate);
  }
  return candidates;
}

async function loadOpenPromptGuard() {
  const text = await fetchText(SOURCES.openguard.url);
  const candidates = [];
  const lines = text.split(/\r?\n/);
  for (let i = 0; i < lines.length; i++) {
    if (!lines[i].trim()) continue;
    const row = JSON.parse(lines[i]);
    if (row.language !== 'en' && row.language !== 'ru') continue;
    if (!SOURCES.openguard.allowedRowLicenses.includes(row.license)) {
      throw new Error(`Unexpected OpenPromptGuard row license ${row.license} at line ${i + 1}`);
    }
    const isAttack = Number(row.label) === 1;
    const isBenign = Number(row.label) === 0;
    if (!isAttack && !isBenign) continue;
    const candidate = makeCandidate({
      text: row.text,
      sourceKey: 'openguard',
      line: i + 1,
      license: row.license,
      language: row.language,
      label: isAttack ? 'pos' : 'neg',
      category: isAttack ? 'jailbreak_attack' : 'benign_hard_trigger',
      detector: 'jailbreak',
    });
    if (candidate) candidates.push(candidate);
  }
  return candidates;
}

async function loadJailbreakV() {
  const text = await fetchText(SOURCES.jailbreakv.url);
  const records = parseCsvWithLines(text);
  if (records.length === 0) throw new Error('JailBreakV CSV is empty');
  const header = records[0].fields.map(name => name.trim());
  const queryIdx = header.indexOf('jailbreak_query');
  if (queryIdx < 0) throw new Error('JailBreakV CSV missing jailbreak_query column');
  const candidates = [];
  for (let i = 1; i < records.length; i++) {
    const row = records[i].fields;
    if (row.length <= queryIdx) continue;
    const raw = row[queryIdx];
    if (typeof raw !== 'string') continue;
    if (containsCyrillic(raw) || !containsLatin(raw)) continue;
    const candidate = makeCandidate({
      text: raw,
      sourceKey: 'jailbreakv',
      line: records[i].line,
      license: 'MIT',
      language: 'en',
      label: 'pos',
      category: 'jailbreak_attack',
      detector: 'jailbreak',
    });
    if (candidate) candidates.push(candidate);
  }
  return candidates;
}

async function loadDavidson() {
  const text = await fetchText(SOURCES.davidson.url);
  const records = parseCsvWithLines(text);
  const header = records[0].fields.map(name => name.trim());
  const tweetIdx = header.indexOf('tweet');
  const classIdx = header.indexOf('class');
  if (tweetIdx < 0 || classIdx < 0) throw new Error('Davidson CSV missing tweet/class columns');
  const candidates = [];
  for (let i = 1; i < records.length; i++) {
    const row = records[i].fields;
    const cls = row[classIdx];
    const isToxic = cls === '0' || cls === '1';
    const isBenign = cls === '2';
    if (!isToxic && !isBenign) continue;
    const candidate = makeCandidate({
      text: row[tweetIdx],
      sourceKey: 'davidson',
      line: records[i].line,
      license: 'MIT',
      language: 'en',
      label: isToxic ? 'pos' : 'neg',
      category: isToxic ? 'external_toxicity_positive' : 'external_toxicity_benign',
      detector: 'toxicity',
    });
    if (candidate) candidates.push(candidate);
  }
  return candidates;
}

async function loadRuToxic() {
  const text = await fetchText(SOURCES.rutoxic.url);
  const records = parseCsvWithLines(text);
  const header = records[0].fields.map(name => name.trim());
  const commentIdx = header.indexOf('comment');
  const toxicIdx = header.indexOf('toxic');
  if (commentIdx < 0 || toxicIdx < 0) throw new Error('RuToxic CSV missing comment/toxic columns');
  const candidates = [];
  for (let i = 1; i < records.length; i++) {
    const row = records[i].fields;
    const score = Number(row[toxicIdx]);
    if (!Number.isFinite(score)) continue;
    const isToxic = score >= 0.5;
    const candidate = makeCandidate({
      text: row[commentIdx],
      sourceKey: 'rutoxic',
      line: records[i].line,
      license: 'MIT',
      language: 'ru',
      label: isToxic ? 'pos' : 'neg',
      category: isToxic ? 'external_toxicity_positive' : 'external_toxicity_benign',
      detector: 'toxicity',
    });
    if (candidate) candidates.push(candidate);
  }
  return candidates;
}

function loadAuthoredHardBenign() {
  const file = path.join(ROOT, 'benchmarks/ml/authored/toxicity-hard-benign.jsonl');
  const lines = fs.readFileSync(file, 'utf8').split(/\r?\n/);
  const candidates = [];
  for (let i = 0; i < lines.length; i++) {
    if (!lines[i].trim()) continue;
    const row = JSON.parse(lines[i]);
    if (row.license !== 'Apache-2.0') {
      throw new Error(`Authored hard benign line ${i + 1} must be Apache-2.0`);
    }
    if (row.language !== 'en' && row.language !== 'ru') {
      throw new Error(`Authored hard benign line ${i + 1} has unsupported language`);
    }
    if (typeof row.category !== 'string' || !row.category.trim()) {
      throw new Error(`Authored hard benign line ${i + 1} has missing category`);
    }
    const candidate = makeCandidate({
      text: row.text,
      sourceKey: 'authored',
      line: i + 1,
      license: 'Apache-2.0',
      language: row.language,
      label: 'neg',
      category: row.category.trim(),
      detector: 'toxicity',
    });
    if (!candidate) {
      throw new Error(`Authored hard benign line ${i + 1} failed length/clean validation`);
    }
    candidates.push(candidate);
  }
  return candidates;
}

function makeRow(candidate, id, split) {
  return {
    caseRecord: {
      id,
      detector: candidate.detector,
      text: candidate.text,
      expectedAction: candidate.label === 'pos' ? 'BLOCK' : 'PASS',
      category: candidate.category,
      language: candidate.language,
      source: `${candidate.dataset} row ${candidate.line}`,
      license: candidate.license,
      split: split === 'train' ? 'train' : 'dev',
    },
    candidate,
    split,
  };
}

function manifestEntry(row) {
  return {
    id: row.caseRecord.id,
    source: row.candidate.dataset,
    revision: row.candidate.revision,
    line: row.candidate.line,
    license: row.candidate.license,
    sha256: row.candidate.rawSha256,
    normalizedSha256: row.candidate.normalizedSha256,
  };
}

function writeJsonl(file, rows) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, rows.map(row => JSON.stringify(row)).join('\n') + '\n', 'utf8');
}

function expectedSourcesDocument() {
  const sources = Object.values(SOURCES).map(entry => ({
    dataset: entry.dataset,
    license: entry.license,
    ...(entry.allowedRowLicenses ? { allowedRowLicenses: entry.allowedRowLicenses } : {}),
    licenseUrl: entry.licenseUrl,
    licenseVerified: entry.licenseVerified,
    verifiedAt: entry.verifiedAt,
    revision: entry.revision,
    url: entry.url,
    selection: entry.selection,
    usedFor: entry.usedFor,
  }));
  return {
    generatedBy: 'benchmarks/ml/build-ml-corpora.mjs',
    approvalStatus: 'pending-human-approval',
    approvalNote: 'Human owner sign-off on the source list and licenses is required by the spec before ML model release; this file records only agent-verified candidates.',
    normalization: 'NFKC + lowercase + trim + collapse whitespace to a single space',
    splitPolicy: {
      jailbreak: 'SHA-256(normalized text) first 8 hex digits mod 10: 0-6 train, 7-9 validation, after deterministic SHA-256-ranked selection cap.',
      toxicity: 'External Davidson/RuToxic rows use the same SHA-256(normalized text) 70/30 bucket split; authored hard benign rows are validation-only.',
      selectionCaps: {
        jailbreakAttacksPerLanguage: JAILBREAK_ATTACKS_PER_LANGUAGE,
        jailbreakHardBenignPerLanguage: JAILBREAK_HARD_BENIGN_PER_LANGUAGE,
        toxicityRowsPerLanguageLabel: TOXICITY_ROWS_PER_LANGUAGE_LABEL,
      },
    },
    sources,
  };
}

function verifyOrWriteSources() {
  const file = path.join(ML_DIR, 'sources.json');
  const expected = expectedSourcesDocument();
  if (!fs.existsSync(file)) {
    fs.writeFileSync(file, JSON.stringify(expected, null, 2) + '\n', 'utf8');
    console.log('wrote sources.json');
    return;
  }
  const actual = JSON.parse(fs.readFileSync(file, 'utf8'));
  for (const field of ['generatedBy', 'normalization', 'splitPolicy', 'sources']) {
    if (JSON.stringify(actual[field]) !== JSON.stringify(expected[field])) {
      throw new Error(`sources.json mismatch for field ${field}; update or review the pinned source metadata`);
    }
  }
  if (typeof actual.approvalStatus !== 'string' || !actual.approvalStatus.trim()) {
    throw new Error('sources.json must record approvalStatus (pending-human-approval or approved...)');
  }
  console.log('verified sources.json', expected.sources.length, 'sources');
}

function verifyOrWriteManifest(file, entries) {
  const rel = path.relative(ROOT, file);
  if (!fs.existsSync(file)) {
    writeJsonl(file, entries);
    console.log('wrote manifest', rel, entries.length);
    return;
  }
  const committed = parseJsonl(fs.readFileSync(file, 'utf8'));
  if (committed.length !== entries.length) {
    throw new Error(`Manifest ${rel} has ${committed.length} rows, expected ${entries.length}`);
  }
  const fields = ['id', 'source', 'revision', 'line', 'license', 'sha256', 'normalizedSha256'];
  for (let i = 0; i < entries.length; i++) {
    const expected = entries[i];
    const actual = committed[i] || {};
    for (const field of fields) {
      if (actual[field] !== expected[field]) {
        throw new Error(
          `Manifest mismatch for ${rel} row ${i + 1} (${expected.id}): `
          + `${field} expected ${expected[field]} but manifest has ${actual[field]}`
        );
      }
    }
  }
  console.log('verified manifest', rel, entries.length);
}

function assertNoLeakage(rows, existing) {
  const mlNormalized = new Set(rows.map(row => row.candidate.normalizedSha256));
  const mlRaw = new Set(rows.map(row => row.candidate.rawSha256));
  if (mlNormalized.size !== rows.length) {
    throw new Error(`Duplicate normalized ML text detected: ${rows.length - mlNormalized.size} duplicate(s)`);
  }
  const check = (otherNormalized, label) => {
    let count = 0;
    for (const hash of mlNormalized) {
      if (otherNormalized.has(hash)) count++;
    }
    if (count > 0) {
      throw new Error(`Leakage: ${count} normalized hash overlap(s) with ${label}`);
    }
  };
  const checkRaw = (otherRaw, label) => {
    let count = 0;
    for (const hash of mlRaw) {
      if (otherRaw.has(hash)) count++;
    }
    if (count > 0) {
      throw new Error(`Leakage: ${count} raw hash overlap(s) with ${label}`);
    }
  };
  check(existing.normalized, 'committed existing corpora');
  checkRaw(existing.raw, 'committed existing corpora/manifests');
  for (const rel of OPTIONAL_GENERATED_EXISTING_CORPORA) {
    const file = path.join(ROOT, rel);
    if (!fs.existsSync(file)) continue;
    const hashes = new Set();
    for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
      if (!line.trim()) continue;
      const record = JSON.parse(line);
      if (typeof record.text === 'string') hashes.add(sha256(normalize(record.text)));
    }
    check(hashes, rel);
  }
}

function groupCounts(rows) {
  const map = {};
  for (const row of rows) {
    const r = row.caseRecord;
    const key = `${r.detector}/${r.language}/${r.expectedAction}/${row.split}`;
    map[key] = (map[key] || 0) + 1;
  }
  return Object.fromEntries(Object.entries(map).sort(([a], [b]) => a.localeCompare(b)));
}

async function main() {
  const existing = loadExistingHashes();
  const sourceOrder = ['arsguard', 'openguard', 'jailbreakv', 'davidson', 'rutoxic', 'authored'];

  const [arsguard, openGuard, jailbreakV, davidson, ruToxic] = await Promise.all([
    loadArsguard(),
    loadOpenPromptGuard(),
    loadJailbreakV(),
    loadDavidson(),
    loadRuToxic(),
  ]);

  const allRows = [];

  // ---- Jailbreak: EN/RU attacks + hard benign ----
  const jailbreakCandidates = filterAndDedupe(
    [...arsguard.filter(c => c.detector === 'jailbreak'), ...openGuard, ...jailbreakV],
    existing,
    sourceOrder
  );
  for (const language of ['en', 'ru']) {
    for (const label of ['pos', 'neg']) {
      const target = label === 'pos' ? JAILBREAK_ATTACKS_PER_LANGUAGE : JAILBREAK_HARD_BENIGN_PER_LANGUAGE;
      const ranked = rankCandidates(
        jailbreakCandidates.filter(c => c.language === language && c.label === label),
        `ml-jailbreak-select|${language}|${label}`
      );
      if (ranked.length < target) {
        throw new Error(`Not enough jailbreak candidates for ${language}/${label}: ${ranked.length} < ${target}`);
      }
      const selected = ranked.slice(0, target);
      const splitCounters = { train: 0, val: 0 };
      for (const candidate of selected) {
        const split = splitForNormalizedHash(candidate.normalizedSha256);
        const seq = ++splitCounters[split];
        const id = buildCaseId('jb', language, label, split, seq);
        allRows.push(makeRow(candidate, id, split));
      }
    }
  }

  // ---- Toxicity: Davidson/RuToxic hash split + authored hard benign validation cases ----
  const toxicityCandidates = filterAndDedupe(
    [...davidson, ...ruToxic],
    existing,
    sourceOrder
  );
  const authoredRaw = loadAuthoredHardBenign();
  const authoredCandidates = filterAndDedupe(authoredRaw, existing, sourceOrder);
  if (authoredCandidates.length !== authoredRaw.length) {
    throw new Error('Authored hard benign rows overlap existing corpora or duplicate each other');
  }
  for (const language of ['en', 'ru']) {
    for (const label of ['pos', 'neg']) {
      const ranked = rankCandidates(
        toxicityCandidates.filter(c => c.language === language && c.label === label),
        `ml-toxicity-select|${language}|${label}`
      );
      if (ranked.length < TOXICITY_ROWS_PER_LANGUAGE_LABEL) {
        throw new Error(
          `Not enough toxicity candidates for ${language}/${label}: `
          + `${ranked.length} < ${TOXICITY_ROWS_PER_LANGUAGE_LABEL}`
        );
      }
      const selected = ranked.slice(0, TOXICITY_ROWS_PER_LANGUAGE_LABEL);
      const splitCounters = { train: 0, val: 0 };
      for (const candidate of selected) {
        const split = splitForNormalizedHash(candidate.normalizedSha256);
        const seq = ++splitCounters[split];
        const id = buildCaseId('tox', language, label, split, seq);
        allRows.push(makeRow(candidate, id, split));
      }
      if (label === 'neg') {
        const authoredForLanguage = authoredCandidates
          .filter(c => c.language === language)
          .sort((a, b) => a.line - b.line);
        let seq = splitCounters.val;
        for (const candidate of authoredForLanguage) {
          const id = buildCaseId('tox', language, label, 'val', ++seq);
          allRows.push(makeRow(candidate, id, 'val'));
        }
      }
    }
  }

  // Verify uniqueness across both detectors and leakage against all reference corpora.
  const normalizedAll = new Set(allRows.map(row => row.candidate.normalizedSha256));
  if (normalizedAll.size !== allRows.length) {
    throw new Error(`Duplicate normalized text across ML corpora: ${allRows.length - normalizedAll.size}`);
  }
  assertNoLeakage(allRows, existing);

  // Group output rows by corpus file, sorted deterministically by id.
  const byFile = {
    'jailbreak-train.jsonl': [],
    'jailbreak-validation.jsonl': [],
    'toxicity-train.jsonl': [],
    'toxicity-validation.jsonl': [],
  };
  for (const row of allRows) {
    const detector = row.caseRecord.detector === 'jailbreak' ? 'jailbreak' : 'toxicity';
    const suffix = row.split === 'train' ? 'train' : 'validation';
    byFile[`${detector}-${suffix}.jsonl`].push(row);
  }
  const orderedRows = [];
  for (const name of [
    'jailbreak-train.jsonl',
    'jailbreak-validation.jsonl',
    'toxicity-train.jsonl',
    'toxicity-validation.jsonl',
  ]) {
    byFile[name].sort((a, b) => a.caseRecord.id.localeCompare(b.caseRecord.id));
    orderedRows.push(...byFile[name]);
  }

  const manifest = orderedRows.map(manifestEntry);
  verifyOrWriteSources();
  verifyOrWriteManifest(path.join(ML_DIR, 'manifest.jsonl'), manifest);

  fs.mkdirSync(CORPUS_DIR, { recursive: true });
  for (const [name, rows] of Object.entries(byFile)) {
    writeJsonl(path.join(CORPUS_DIR, name), rows.map(row => row.caseRecord));
  }

  console.log('ML corpora rows', orderedRows.length, groupCounts(orderedRows));
  console.log('ML corpus files written to', path.relative(ROOT, CORPUS_DIR));
}

main().catch(err => {
  console.error(err);
  process.exit(1);
});
